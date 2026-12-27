@echo off
setlocal EnableDelayedExpansion

if "%JAVA_HOME%"=="" (
    if exist "C:\Program Files\Java\jdk-17.0.20.1\bin\javac.exe" (
        set "JAVA_HOME=C:\Program Files\Java\jdk-17.0.20.1"
    )
)

set "MAVEN_VERSION=3.9.9"
set "MAVEN_URL=https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/%MAVEN_VERSION%/apache-maven-%MAVEN_VERSION%-bin.zip"
set "WRAPPER_DIST_DIR=%USERPROFILE%\.m2\wrapper\dists\apache-maven-%MAVEN_VERSION%"
set "MAVEN_HOME=%WRAPPER_DIST_DIR%\apache-maven-%MAVEN_VERSION%"
set "MVN_CMD=%MAVEN_HOME%\bin\mvn.cmd"

if not exist "%MVN_CMD%" (
    echo Downloading Apache Maven %MAVEN_VERSION%...
    if not exist "%WRAPPER_DIST_DIR%" mkdir "%WRAPPER_DIST_DIR%"
    set "ZIP_FILE=%WRAPPER_DIST_DIR%\apache-maven-%MAVEN_VERSION%-bin.zip"
    powershell -NoProfile -ExecutionPolicy Bypass -Command "$ErrorActionPreference = 'Stop'; [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12; Invoke-WebRequest -Uri '%MAVEN_URL%' -OutFile '!ZIP_FILE!'; Expand-Archive -Path '!ZIP_FILE!' -DestinationPath '%WRAPPER_DIST_DIR%' -Force; Remove-Item '!ZIP_FILE!' -Force"
    if errorlevel 1 (
        echo Failed to download Maven. Ensure internet access is available.
        exit /b 1
    )
)

call "%MVN_CMD%" %*
exit /b %ERRORLEVEL%
