@echo off
setlocal EnableExtensions
cd /d "%~dp0"

where javac >nul 2>&1
if errorlevel 1 (
    echo.
    echo ========================================================
    echo  Java JDK 11 or newer was NOT found on this Windows PC.
    echo  Please install Temurin JDK from: https://adoptium.net/
    echo ========================================================
    echo.
    pause
    exit /b 1
)

if not exist "out" mkdir out
javac -encoding UTF-8 -d out src\com\tak1\ownertool\*.java
if errorlevel 1 (
    echo.
    echo Compilation failed. Please check Java version (JDK 11+ required).
    pause
    exit /b 1
)

where javaw >nul 2>&1
if errorlevel 1 (
    java -cp out com.tak1.ownertool.Tak1OwnerGui
) else (
    start "" javaw -cp out com.tak1.ownertool.Tak1OwnerGui
)
endlocal
