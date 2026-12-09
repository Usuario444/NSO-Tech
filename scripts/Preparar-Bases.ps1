param(
    [string]$Entorno = '.env.cloud',
    [string]$Salida = '.env.runtime.cloud',
    [string]$PostgresBin = 'C:/Program Files/PostgreSQL/18/bin',
    [switch]$HttpLocal
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$psql = Join-Path $PostgresBin 'psql.exe'
& (Join-Path $PSScriptRoot 'Importar-Entorno.ps1') $Entorno
foreach ($nombre in @('PG_ADMIN_URL', 'PG_ADMIN_USER', 'PG_ADMIN_PASSWORD', 'MONGODB_URI')) {
    if ([string]::IsNullOrWhiteSpace([Environment]::GetEnvironmentVariable($nombre, 'Process'))) {
        throw "Completa $nombre en $Entorno."
    }
}
$mongoPreparacion = $env:MONGODB_ADMIN_URI
if ($env:PG_ADMIN_URL -notmatch '^jdbc:postgresql://127\.0\.0\.1:' -and
    $env:PG_ADMIN_URL -notmatch '[?&]sslmode=verify-full(?:&|$)') {
    throw 'Configura sslmode=verify-full y el certificado CA en PG_ADMIN_URL para una base remota.'
}
if ([string]::IsNullOrWhiteSpace($mongoPreparacion) -and $env:MONGODB_URI -match '^mongodb://127\.0\.0\.1:') {
    $mongoPreparacion = $env:MONGODB_URI
}
if ([string]::IsNullOrWhiteSpace($mongoPreparacion)) {
    throw 'Completa MONGODB_ADMIN_URI con una cuenta separada para preparar Atlas.'
}
$administrador = $env:PG_ADMIN_URL -replace '^jdbc:', ''
$runtimeUser = 'ecommerce_app'
$runtimePass = [Guid]::NewGuid().ToString('N')
$appPass = [Guid]::NewGuid().ToString('N')
$archivoSalida = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Salida)
$pendiente = $archivoSalida + '.pending'
$previo = if (Test-Path -LiteralPath $archivoSalida) { $archivoSalida } else { $pendiente }
if (Test-Path -LiteralPath $previo) {
    & (Join-Path $PSScriptRoot 'Importar-Entorno.ps1') $previo
    $runtimePass = $env:PG_PASSWORD
    $appPass = $env:APP_PASSWORD
    if ([string]::IsNullOrWhiteSpace($runtimePass) -or [string]::IsNullOrWhiteSpace($appPass)) {
        throw 'La configuracion previa no contiene las credenciales necesarias para reanudar.'
    }
    & (Join-Path $PSScriptRoot 'Importar-Entorno.ps1') $Entorno
}
$pooler = $env:PG_ADMIN_USER -match '^postgres\.(.+)$'
if ($pooler) { $runtimeUser += '.' + $Matches[1] }
$union = '?'
if ($env:PG_ADMIN_URL.Contains('?')) { $union = '&' }
$runtimeUrl = $env:PG_ADMIN_URL + $union + 'currentSchema=ecommerce&connectTimeout=5&socketTimeout=12'
$mongoUri = $env:MONGODB_URI
foreach ($opcion in @('serverSelectionTimeoutMS=4000', 'connectTimeoutMS=4000', 'timeoutMS=10000')) {
    $llave = $opcion.Split('=')[0]
    if ($mongoUri -notmatch "[?&]$llave=") {
        $mongoUri += $(if ($mongoUri.Contains('?')) { '&' } else { '?' }) + $opcion
    }
}
$env:PGPASSWORD = $env:PG_ADMIN_PASSWORD
$env:PGCLIENTENCODING = 'UTF8'
$env:PG_RUNTIME_PASSWORD = $runtimePass

function Invoke-Postgres {
    & $psql -X -w "--dbname=$administrador" "-U$env:PG_ADMIN_USER" -v ON_ERROR_STOP=1 @args
    if ($LASTEXITCODE -ne 0) { throw 'Fallo un paso de PostgreSQL.' }
}

try {
    $tablas = Invoke-Postgres -tA -c "SELECT count(*) FROM information_schema.tables WHERE table_schema = 'ecommerce' AND table_name IN ('clientes', 'productos', 'pedidos', 'detalle_pedido')"
    if ($tablas -eq '0') {
        Invoke-Postgres -c 'CREATE SCHEMA IF NOT EXISTS ecommerce' -c 'SET search_path TO ecommerce' -f (Join-Path $PSScriptRoot '01_postgresql_schema.sql')
    } elseif ($tablas -ne '4') {
        throw 'El esquema ecommerce esta incompleto. Revisalo antes de continuar.'
    }
    $rol = Invoke-Postgres -tA -c "SELECT rolname FROM pg_roles WHERE rolname = 'ecommerce_app'"
    if ($rol -and !(Test-Path -LiteralPath $previo)) {
        throw 'El rol ecommerce_app ya existe y falta su archivo local de configuracion.'
    }
    $configuracion = @(
        "PG_URL=$runtimeUrl"
        "PG_USER=$runtimeUser"
        "PG_PASSWORD=$runtimePass"
        "MONGODB_URI=$mongoUri"
        'APP_USER=admin'
        "APP_PASSWORD=$appPass"
        ('APP_PORT=' + $(if ($env:APP_PORT) { $env:APP_PORT } else { '8080' }))
        ('APP_SECURE_COOKIE=' + $(if ($HttpLocal) { 'false' } else { 'true' }))
    )
    if ($env:PG_ADMIN_URL -notmatch '^jdbc:postgresql://127[.]0[.]0[.]1:') {
        $configuracion += 'APP_JPA_DDL_MODE=none'
    }
    $temporal = $pendiente + '.' + [Guid]::NewGuid().ToString('N') + '.tmp'
    try {
        [IO.File]::WriteAllLines($temporal, [string[]]$configuracion, [Text.UTF8Encoding]::new($false))
        if (Test-Path -LiteralPath $pendiente) { [IO.File]::Replace($temporal, $pendiente, $null) }
        else { [IO.File]::Move($temporal, $pendiente) }
    } finally {
        if (Test-Path -LiteralPath $temporal) { Remove-Item -LiteralPath $temporal }
    }
    Invoke-Postgres -f (Join-Path $PSScriptRoot 'permisos_postgresql.sql') -c 'SET search_path TO ecommerce' -f (Join-Path $PSScriptRoot 'demo_seed.sql')
} finally {
    Remove-Item Env:PGPASSWORD,Env:PG_RUNTIME_PASSWORD -ErrorAction SilentlyContinue
}

Push-Location -LiteralPath $root
try {
    if (!(Test-Path -LiteralPath 'target/runtime-classpath.txt')) {
        & .\mvnw.cmd -B -ntp dependency:build-classpath '-Dmdep.includeScope=runtime' '-Dmdep.outputFile=target/runtime-classpath.txt'
        if ($LASTEXITCODE -ne 0) { throw 'No se pudo preparar el controlador MongoDB.' }
    }
    $classpath = (Get-Content -Raw -LiteralPath 'target/runtime-classpath.txt').Trim()
    $env:MONGODB_URI = $mongoPreparacion
    & java -cp $classpath 'scripts/PrepararMongo.java'
    if ($LASTEXITCODE -ne 0) { throw 'Fallo la preparacion de MongoDB.' }
} finally {
    $env:MONGODB_URI = $mongoUri
    Pop-Location
}
if (Test-Path -LiteralPath $archivoSalida) { [IO.File]::Replace($pendiente, $archivoSalida, $null) }
else { [IO.File]::Move($pendiente, $archivoSalida) }
Write-Host "Datos de demostracion preparados. Configuracion de la aplicacion en $Salida."
