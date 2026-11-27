param([string]$Entorno = '.env.runtime.local')

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
& (Join-Path $PSScriptRoot 'Importar-Entorno.ps1') $Entorno
$local = Join-Path $root '.local'
$null = New-Item -ItemType Directory -Force -Path $local
$jar = Join-Path $local ('ecommerce-app-' + [Guid]::NewGuid().ToString('N') + '.jar')
Copy-Item -LiteralPath (Join-Path $root 'target/ecommerce-hibrido-1.0.0.jar') -Destination $jar
try {
    & java -jar $jar
    exit $LASTEXITCODE
} finally {
    Remove-Item -LiteralPath $jar -ErrorAction SilentlyContinue
}
