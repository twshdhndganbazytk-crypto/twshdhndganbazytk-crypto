@echo off
setlocal EnableExtensions
cd /d "%~dp0"

where powershell >nul 2>&1
if errorlevel 1 (
    echo.
    echo ========================================================
    echo  Windows PowerShell was not found on this PC.
    echo ========================================================
    echo.
    pause
    exit /b 1
)

powershell.exe -NoProfile -ExecutionPolicy Bypass -STA -File "%~dp0tools\tak1-owner-tool\tak1-owner-tool.ps1" %*
if errorlevel 1 (
    echo.
    pause
    exit /b 1
)
endlocal
