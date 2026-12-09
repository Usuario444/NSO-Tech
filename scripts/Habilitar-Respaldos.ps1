param(
    [string]$PostgresBin = 'C:/Program Files/PostgreSQL/18/bin'
)

$ErrorActionPreference = 'Stop'
$raiz = Split-Path -Parent $PSScriptRoot
$archivo = Join-Path $raiz '.env.maintenance'
$psql = Join-Path $PostgresBin 'psql.exe'
$config = [ordered]@{}
if (Test-Path -LiteralPath $archivo) {
    foreach ($linea in Get-Content -Encoding UTF8 -LiteralPath $archivo) {
        if ($linea -match '^([A-Z0-9_]+)=(.*)$') { $config[$Matches[1]] = $Matches[2] }
    }
}

function Guardar-Configuracion {
    $lineas = @($config.GetEnumerator() | ForEach-Object { "$($_.Key)=$($_.Value)" })
    [IO.File]::WriteAllLines($archivo, [string[]]$lineas, [Text.UTF8Encoding]::new($false))
}

function Habilitar-Origen {
    & (Join-Path $PSScriptRoot 'Importar-Entorno.ps1') (Join-Path $raiz '.env.cloud')
    $url = $env:PG_ADMIN_URL -replace '^jdbc:', ''
    if ($url -notmatch '[?&]sslmode=verify-full(?:&|$)') {
        throw 'Configura la verificacion TLS de PostgreSQL antes de habilitar el respaldo en la nube.'
    }
    $llave = "BACKUP_SOURCE_CLOUD_PASSWORD"
    $env:PGPASSWORD = $env:PG_ADMIN_PASSWORD
    try {
        if (!$config[$llave]) {
            $existe = & $psql -X -w "--dbname=$url" "-U$env:PG_ADMIN_USER" -tA -v ON_ERROR_STOP=1 -c "SELECT 1 FROM pg_roles WHERE rolname = 'ecommerce_backup'"
            if ($LASTEXITCODE -ne 0) { throw 'No se pudo comprobar el rol de respaldo.' }
            if ($existe -eq '1') { throw 'El rol ecommerce_backup existe. Configura su credencial en .env.maintenance.' }
            $config[$llave] = [Guid]::NewGuid().ToString('N') + [Guid]::NewGuid().ToString('N')
            Guardar-Configuracion
        }
        $env:NSO_PG_BACKUP_PASSWORD = $config[$llave]
        & $psql -X -w "--dbname=$url" "-U$env:PG_ADMIN_USER" -v ON_ERROR_STOP=1 -f (Join-Path $PSScriptRoot 'permisos_respaldo_postgresql.sql')
        if ($LASTEXITCODE -ne 0) { throw 'No se pudieron otorgar permisos de respaldo.' }
    } finally {
        Remove-Item -Path Env:PGPASSWORD, Env:NSO_PG_BACKUP_PASSWORD -ErrorAction SilentlyContinue
    }
    $usuario = 'ecommerce_backup'
    if ($env:PG_ADMIN_USER -match '^postgres\.(.+)$') { $usuario += '.' + $Matches[1] }
    $config['BACKUP_SOURCE_CLOUD_USER'] = $usuario
    Guardar-Configuracion
}

$config['BACKUP_PG_BIN'] = $PostgresBin.Replace('\', '/')
if (!$config['BACKUP_SIGNING_KEY']) {
    $bytes = [byte[]]::new(32)
    $aleatorio = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $aleatorio.GetBytes($bytes) } finally { $aleatorio.Dispose() }
    $config['BACKUP_SIGNING_KEY'] = [Convert]::ToBase64String($bytes)
}

foreach ($llave in @('BACKUP_SOURCE_LOCAL_USER', 'BACKUP_SOURCE_LOCAL_PASSWORD', 'BACKUP_RESTORE_PG_PORT',
        'BACKUP_RESTORE_PG_USER', 'BACKUP_RESTORE_PG_PASSWORD', 'BACKUP_RESTORE_MONGO_URI')) {
    $config.Remove($llave)
}

Habilitar-Origen
$config['BACKUP_RESTORE_CLOUD_PG_USER'] = $env:PG_ADMIN_USER
$config['BACKUP_RESTORE_CLOUD_PG_PASSWORD'] = $env:PG_ADMIN_PASSWORD
if ($env:MONGODB_RESTORE_URI) {
    $config['BACKUP_RESTORE_CLOUD_MONGO_URI'] = $env:MONGODB_RESTORE_URI
}
Guardar-Configuracion
$runtime = Join-Path $raiz '.env.runtime.cloud'
$lineas = @(Get-Content -Encoding UTF8 -LiteralPath $runtime | Where-Object { $_ -notmatch '^APP_JPA_DDL_MODE=' })
[IO.File]::WriteAllLines($runtime, [string[]]($lineas + 'APP_JPA_DDL_MODE=none'), [Text.UTF8Encoding]::new($false))
Write-Host 'Respaldos habilitados. Reinicia NSO-Tech para cargar la configuracion.'
