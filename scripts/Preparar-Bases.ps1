param(
    [string]$Entorno = '.env.cloud',
    [string]$Salida = '.env.runtime.cloud',
    [string]$PostgresBin = 'C:/Program Files/PostgreSQL/18/bin'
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
$administrador = $env:PG_ADMIN_URL -replace '^jdbc:', ''
$runtimeUser = 'ecommerce_app'
$runtimePass = [Guid]::NewGuid().ToString('N')
$appPass = [Guid]::NewGuid().ToString('N')
if (Test-Path -LiteralPath $Salida) {
    & (Join-Path $PSScriptRoot 'Importar-Entorno.ps1') $Salida
    $runtimePass = $env:PG_PASSWORD
    $appPass = $env:APP_PASSWORD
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
$env:MONGODB_URI = $mongoUri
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
    if ($rol -and !(Test-Path -LiteralPath $Salida)) {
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
    )
    $archivoSalida = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Salida)
    [IO.File]::WriteAllLines($archivoSalida, [string[]]$configuracion, [Text.UTF8Encoding]::new($false))
    Invoke-Postgres -f (Join-Path $PSScriptRoot '03_acceso_clientes.sql') -f (Join-Path $PSScriptRoot 'permisos_postgresql.sql') -c 'SET search_path TO ecommerce' -f (Join-Path $PSScriptRoot 'demo_seed.sql')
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
    & java -cp $classpath 'scripts/PrepararMongo.java'
    if ($LASTEXITCODE -ne 0) { throw 'Fallo la preparacion de MongoDB.' }
} finally {
    Pop-Location
}
Write-Host "Datos de demostracion preparados. Configuracion de la aplicacion en $Salida."
