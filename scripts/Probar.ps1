param([string]$Entorno = '.env.runtime.local')

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
& (Join-Path $PSScriptRoot 'Importar-Entorno.ps1') $Entorno
$env:BD2_INTEGRATION_TESTS = 'true'
Push-Location -LiteralPath $root
try {
    & .\mvnw.cmd -B -ntp package
    if ($LASTEXITCODE -ne 0) { throw 'Fallaron las pruebas o el empaquetado.' }
} finally {
    Pop-Location
    Remove-Item Env:BD2_INTEGRATION_TESTS -ErrorAction SilentlyContinue
}
