@echo off
chcp 65001 >nul
setlocal
cd /d "%~dp0"

set "EDGE=%ProgramFiles(x86)%\Microsoft\Edge\Application\msedge.exe"
if not exist "%EDGE%" set "EDGE=%ProgramFiles%\Microsoft\Edge\Application\msedge.exe"
set "PROFILE=%LOCALAPPDATA%\ShangyinMusic\EdgeAppProfile"

:: 检查是否已在运行
curl -sf http://127.0.0.1:45721/api/health >nul 2>nul
if %ERRORLEVEL% NEQ 0 (
  start "ShangyinMusic-Backend" /min node "%~dp0server.mjs"
  for /l %%i in (1,1,20) do (
    curl -sf http://127.0.0.1:45721/api/health >nul 2>nul && goto READY
    timeout /t 1 /nobreak >nul
  )
)

:READY
if exist "%EDGE%" (
  start "" "%EDGE%" --app=http://127.0.0.1:45721/ --window-size=1360,860 --user-data-dir="%PROFILE%" --no-first-run --disable-features=msEdgeSidebarV2
) else (
  start "" "http://127.0.0.1:45721/"
)
exit /b 0
