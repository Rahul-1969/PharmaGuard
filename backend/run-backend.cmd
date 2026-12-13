@echo off
setlocal

REM Temporarily override JAVA_HOME for this script to force Java 21 per project requirements
set "JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-21.0.12.101-hotspot"

REM Load environment variables from .env
if exist "..\.env" (
    for /F "usebackq eol=# tokens=1,* delims==" %%A IN ("..\.env") DO (
        set "%%A=%%B"
    )
)

REM Default to local profile during developer runs if no profile is explicitly set
if not defined SPRING_PROFILES_ACTIVE (
    set "SPRING_PROFILES_ACTIVE=local"
)

REM Pass all arguments to the Maven wrapper
.\mvnw.cmd %*
