param([Parameter(Mandatory = $true)][string]$Archivo)

foreach ($linea in Get-Content -Encoding UTF8 -LiteralPath $Archivo) {
    if ([string]::IsNullOrWhiteSpace($linea) -or $linea.TrimStart().StartsWith('#')) {
        continue
    }
    if ($linea -notmatch '^([A-Z][A-Z0-9_]*?)=(.*)$') {
        throw "Hay una línea inválida en el archivo de configuración $Archivo."
    }
    [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2], 'Process')
}
