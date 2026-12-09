@echo off
REM AURA Player (Member 1) launcher for Windows 11. Requires JDK 17+ and Maven on PATH.
cd /d "%~dp0"
where mvn >nul 2>&1
if errorlevel 1 (
  echo Maven not found on PATH. Install JDK 17+ and Maven, or run:  mvn javafx:run
  echo See README.md - Installation.
  pause
  exit /b 1
)
call mvn javafx:run %*
