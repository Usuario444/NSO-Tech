param(
    [string]$PostgresBin = 'C:/Program Files/PostgreSQL/18/bin',
    [string]$MongoBin = 'C:/Program Files/MongoDB/Server/9.0/bin'
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$local = Join-Path $root '.local'
$datosPg = Join-Path $local 'postgres'
$datosMongo = Join-Path $local 'mongo'
$entorno = Join-Path $root '.env.local'
$postgres = Join-Path $PostgresBin 'pg_ctl.exe'
$psql = Join-Path $PostgresBin 'psql.exe'
$null = New-Item -ItemType Directory -Force -Path $local, $datosMongo

if (!(Test-Path -LiteralPath $entorno)) {
    Set-Content -Encoding UTF8 -LiteralPath $entorno -Value @(
        'PG_ADMIN_URL=jdbc:postgresql://127.0.0.1:55432/ecommerce_db?sslmode=disable'
        'PG_ADMIN_USER=ecommerce_admin'
        "PG_ADMIN_PASSWORD=$([Guid]::NewGuid().ToString('N'))"
        'MONGODB_URI=mongodb://127.0.0.1:57017/ecommerce_db?serverSelectionTimeoutMS=4000&connectTimeoutMS=4000&retryWrites=false'
        'APP_PORT=18080'
    )
}
& (Join-Path $PSScriptRoot 'Importar-Entorno.ps1') $entorno

if (!(Test-Path -LiteralPath (Join-Path $datosPg 'PG_VERSION'))) {
    $archivoPw = Join-Path $local 'initdb-password'
    try {
        Set-Content -Encoding ASCII -LiteralPath $archivoPw -Value $env:PG_ADMIN_PASSWORD
        & (Join-Path $PostgresBin 'initdb.exe') -D $datosPg -U ecommerce_admin --auth=scram-sha-256 --encoding=UTF8 --locale=C "--pwfile=$archivoPw"
        if ($LASTEXITCODE -ne 0) { throw 'Fallo la inicializacion de PostgreSQL.' }
    } finally {
        if (Test-Path -LiteralPath $archivoPw) { Remove-Item -LiteralPath $archivoPw }
    }
}

& $postgres status -D $datosPg | Out-Null
if ($LASTEXITCODE -ne 0) {
    & $postgres start -w -D $datosPg -l (Join-Path $local 'postgres.log') -o '-p 55432 -h 127.0.0.1'
    if ($LASTEXITCODE -ne 0) { throw 'Fallo el inicio de PostgreSQL local.' }
}

$env:PGPASSWORD = $env:PG_ADMIN_PASSWORD
try {
    $db = & $psql -X -w -h 127.0.0.1 -p 55432 -U ecommerce_admin -d postgres -tA -c "SELECT datname FROM pg_database WHERE datname = 'ecommerce_db'"
    if ($LASTEXITCODE -ne 0) { throw 'Fallo la conexion a PostgreSQL local.' }
    if ($db -ne 'ecommerce_db') {
        & $psql -X -w -h 127.0.0.1 -p 55432 -U ecommerce_admin -d postgres -v ON_ERROR_STOP=1 -c 'CREATE DATABASE ecommerce_db'
        if ($LASTEXITCODE -ne 0) { throw 'Fallo la creacion de la base local.' }
    }
} finally {
    Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue
}

$archivoProceso = Join-Path $local 'mongo-process.json'
$proceso = $null
if (Test-Path -LiteralPath $archivoProceso) {
    $estado = Get-Content -Raw -LiteralPath $archivoProceso | ConvertFrom-Json
    $proceso = Get-Process -Id $estado.id -ErrorAction SilentlyContinue
    if ($proceso -and $proceso.StartTime.ToUniversalTime().Ticks -ne [long]$estado.inicio) { $proceso = $null }
}
if (!$proceso) {
    $mongoArgs = '--dbpath "' + $datosMongo + '" --bind_ip 127.0.0.1 --port 57017 --logpath "' + (Join-Path $local 'mongo.log') + '" --logappend'
    $proceso = Start-Process -FilePath (Join-Path $MongoBin 'mongod.exe') -ArgumentList $mongoArgs -WindowStyle Hidden -PassThru
    @{ id = $proceso.Id; inicio = $proceso.StartTime.ToUniversalTime().Ticks.ToString() } |
        ConvertTo-Json | Set-Content -LiteralPath $archivoProceso
}

& (Join-Path $PSScriptRoot 'Preparar-Bases.ps1') -Entorno $entorno -Salida (Join-Path $root '.env.runtime.local') -PostgresBin $PostgresBin -HttpLocal
