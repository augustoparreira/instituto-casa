@echo off
where pwsh.exe >nul 2>&1
if errorlevel 1 (
    echo PowerShell 7 indisponivel. Procure o responsavel tecnico.
    pause
    exit /b 1
)
pwsh.exe -NoLogo -NoProfile -File "%~dp0backup-manual.ps1" %*
exit /b %errorlevel%
