@echo off
setlocal

set "SCRIPT_DIR=%~dp0"
call "%SCRIPT_DIR%android-sync.cmd"
if not "%ERRORLEVEL%"=="0" (
  exit /b %ERRORLEVEL%
)

call "%SCRIPT_DIR%android-open.cmd"
exit /b %ERRORLEVEL%
