@echo off
setlocal EnableExtensions
cd /d "%~dp0"

where javac >nul 2>&1
if errorlevel 1 (
    echo Java JDK 11+ is required. Install from https://adoptium.net/
    pause
    exit /b 1
)

if not exist "out" mkdir out
javac -encoding UTF-8 -d out src\com\tak1\ownertool\*.java
if errorlevel 1 (
    echo Compile error.
    pause
    exit /b 1
)

if not exist "keys\owner-key-v1.enc" (
    echo Key file keys\owner-key-v1.enc does not exist yet!
    echo Please run TAK1-Owner-Tool.bat first and create your key.
    pause
    exit /b 2
)

java -cp out com.tak1.ownertool.Tak1OwnerCli sync-android keys\owner-key-v1.enc ..\..
if errorlevel 1 (
    echo Public key sync FAILED!
    pause
    exit /b 3
)

echo.
echo Public key has been synced and verified in Android project!
pause
endlocal
