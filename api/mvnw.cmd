@echo off
setlocal
set "MAVEN_VERSION=3.9.9"
set "WRAPPER_DIR=%USERPROFILE%\.m2\wrapper\dists\apache-maven-%MAVEN_VERSION%"
set "MAVEN_HOME=%WRAPPER_DIR%\apache-maven-%MAVEN_VERSION%"

if exist "%MAVEN_HOME%\bin\mvn.cmd" goto run_maven

if not exist "%WRAPPER_DIR%" mkdir "%WRAPPER_DIR%"
if errorlevel 1 goto failed
set "MAVEN_ARCHIVE=%WRAPPER_DIR%\apache-maven-%MAVEN_VERSION%-bin.zip"
echo Downloading Apache Maven %MAVEN_VERSION% for this user. This is a one-time setup.
powershell.exe -NoProfile -ExecutionPolicy Bypass -Command "$ProgressPreference='SilentlyContinue'; Invoke-WebRequest -UseBasicParsing -Uri 'https://archive.apache.org/dist/maven/maven-3/%MAVEN_VERSION%/binaries/apache-maven-%MAVEN_VERSION%-bin.zip' -OutFile '%MAVEN_ARCHIVE%'; Expand-Archive -LiteralPath '%MAVEN_ARCHIVE%' -DestinationPath '%WRAPPER_DIR%' -Force"
if errorlevel 1 goto failed
if exist "%MAVEN_ARCHIVE%" del "%MAVEN_ARCHIVE%"

:run_maven
call "%MAVEN_HOME%\bin\mvn.cmd" %*
exit /b %ERRORLEVEL%

:failed
echo Failed to bootstrap Maven. Check network access to archive.apache.org and retry.
exit /b 1
