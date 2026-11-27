@echo off
setlocal
pushd "%~dp0" || exit /b 1
powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -Command "$ErrorActionPreference = 'Stop'; & '.\scripts\Importar-Entorno.ps1' '.env.runtime.cloud'; $env:APP_PORT = '8081'; & '.\mvnw.cmd' spring-boot:run; exit $LASTEXITCODE"
set "resultado=%ERRORLEVEL%"
popd
exit /b %resultado%
