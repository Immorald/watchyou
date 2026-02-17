@echo off
setlocal

set "SCRIPT_DIR=%~dp0"
for %%I in ("%SCRIPT_DIR%..") do set "PROJECT_ROOT=%%~fI"

set "STUDIO_EXE=C:\Program Files\Android\Android Studio\bin\studio64.exe"

if not exist "%STUDIO_EXE%" (
  echo [WatchYou] Android Studio not found at "%STUDIO_EXE%"
  exit /b 1
)

echo [WatchYou] Opening Android Studio at "%PROJECT_ROOT%"
start "" "%STUDIO_EXE%" "%PROJECT_ROOT%"
exit /b 0
