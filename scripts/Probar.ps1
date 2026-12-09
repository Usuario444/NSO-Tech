param([string]$Entorno, [switch]$IntegracionAislada)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Remove-Item Env:BD2_INTEGRATION_TESTS -ErrorAction SilentlyContinue
if ($IntegracionAislada) {
    if ([string]::IsNullOrWhiteSpace($Entorno) -or
        [IO.Path]::GetFileName($Entorno) -match '^\.env\.(cloud|local|maintenance|runtime\.)') {
        throw 'Indica un archivo de fixtures aislados explicito; no se aceptan entornos de aplicacion.'
    }
    & (Join-Path $PSScriptRoot 'Importar-Entorno.ps1') $Entorno
    if ($env:BD2_TEST_TARGET -ne 'aislado' -or
        $env:PG_URL -notmatch '^jdbc:postgresql://127\.0\.0\.1:[0-9]+/ecommerce_test_[a-z0-9_]+(?:\?|$)' -or
        $env:MONGODB_URI -notmatch '^mongodb://127\.0\.0\.1:[0-9]+/ecommerce_test_[a-z0-9_]+(?:\?|$)') {
        throw 'Las pruebas de escritura requieren dos bases ecommerce_test_* locales y BD2_TEST_TARGET=aislado.'
    }
    $env:BD2_INTEGRATION_TESTS = 'true'
} elseif ($Entorno) {
    throw 'Para usar un entorno debes indicar -IntegracionAislada; sin parametros solo se ejecutan pruebas offline.'
}
Push-Location -LiteralPath $root
try {
    & .\mvnw.cmd -B -ntp package
    if ($LASTEXITCODE -ne 0) { throw 'Fallaron las pruebas o el empaquetado.' }
} finally {
    Pop-Location
    Remove-Item Env:BD2_INTEGRATION_TESTS -ErrorAction SilentlyContinue
}
