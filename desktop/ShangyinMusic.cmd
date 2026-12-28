@echo off
chcp 65001 >nul
setlocal
cd /d "%~dp0"

set "EDGE=%ProgramFiles(x86)%\Microsoft\Edge\Application\msedge.exe"
if not exist "%EDGE%" set "EDGE=%ProgramFiles%\Microsoft\Edge\Application\msedge.exe"
set "PROFILE=%LOCALAPPDATA%\ShangyinMusic-Preview\EdgeAppProfile"

set "PORT=45722"
set "SHANGYIN_DATA_DIR=%LOCALAPPDATA%\ShangyinMusic-Preview"
where node >nul 2>nul || (
  echo 请先安装 Node.js 20 或更高版本。
  pause
  exit /b 1
)
:: 检查是否已在运行
curl -sf http://127.0.0.1:45722/api/health >nul 2>nul
if %ERRORLEVEL% NEQ 0 (
  start "ShangyinMusic-Backend" /min node "%~dp0server.mjs"
  for /l %%i in (1,1,20) do (
    curl -sf http://127.0.0.1:45722/api/health >nul 2>nul && goto READY
    timeout /t 1 /nobreak >nul
  )
  echo 启动超时，请检查 Node.js 版本和本机端口 45722。
  pause
  exit /b 1
)

:READY
if exist "%EDGE%" (
  start "" "%EDGE%" --app=http://127.0.0.1:45722/ --window-size=1360,860 --user-data-dir="%PROFILE%" --no-first-run --disable-features=msEdgeSidebarV2
) else (
  start "" "http://127.0.0.1:45722/"
)
exit /b 0
