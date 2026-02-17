@echo off
setlocal

set "SCRIPT_DIR=%~dp0"
for %%I in ("%SCRIPT_DIR%..") do set "PROJECT_ROOT=%%~fI"
set "SERVER_DIR=%PROJECT_ROOT%\apps\server"

if not exist "%SERVER_DIR%\package.json" (
  echo [WatchYou] Server folder not found: "%SERVER_DIR%"
  exit /b 1
)

pushd "%SERVER_DIR%"
if not exist ".\node_modules" (
  echo [WatchYou] Installing server dependencies...
  call npm.cmd install
  if not "%ERRORLEVEL%"=="0" (
    popd
    exit /b %ERRORLEVEL%
  )
)

echo [WatchYou] Starting signaling server...
call npm.cmd run dev
set "RC=%ERRORLEVEL%"
popd
exit /b %RC%
