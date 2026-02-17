@echo off
setlocal

set "SCRIPT_DIR=%~dp0"
for %%I in ("%SCRIPT_DIR%..") do set "PROJECT_ROOT=%%~fI"

set "STUDIO_JBR=C:\Program Files\Android\Android Studio\jbr"
if not exist "%STUDIO_JBR%\bin\java.exe" (
  echo [WatchYou] Android Studio JBR not found: "%STUDIO_JBR%\bin\java.exe"
  exit /b 1
)

if not exist "%PROJECT_ROOT%\gradle\wrapper\gradle-wrapper.jar" (
  echo [WatchYou] Missing gradle-wrapper.jar at "%PROJECT_ROOT%\gradle\wrapper\gradle-wrapper.jar"
  exit /b 1
)

set "JAVA_HOME=%STUDIO_JBR%"
set "PATH=%JAVA_HOME%\bin;%PATH%"

pushd "%PROJECT_ROOT%"
echo [WatchYou] Syncing Gradle project...
call ".\gradlew.bat" :app:help
set "RC=%ERRORLEVEL%"
popd

if not "%RC%"=="0" (
  echo [WatchYou] Sync failed with exit code %RC%.
  exit /b %RC%
)

echo [WatchYou] Sync completed.
exit /b 0
