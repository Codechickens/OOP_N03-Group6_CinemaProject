@echo off
setlocal
cd /d "%~dp0"

where java >nul 2>nul
if errorlevel 1 (
    echo Java 17 or newer is required. Install a JDK and add it to PATH.
    exit /b 1
)

call mvnw.cmd compile exec:java
endlocal
