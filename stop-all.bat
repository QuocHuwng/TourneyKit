@echo off
chcp 65001 >nul
echo Dang dung TourneyKit Backend (:8080) va Frontend (:5173)...
powershell -NoProfile -Command "foreach ($p in @(8080, 5173)) { Get-NetTCPConnection -LocalPort $p -State Listen -ErrorAction SilentlyContinue | ForEach-Object { Stop-Process -Id $_.OwningProcess -Force -ErrorAction SilentlyContinue } }" >nul 2>&1
taskkill /FI "WINDOWTITLE eq TourneyKit - Backend*" /T /F >nul 2>&1
taskkill /FI "WINDOWTITLE eq TourneyKit - Frontend*" /T /F >nul 2>&1
echo Da dung sach TourneyKit Backend va Frontend.
timeout /t 2 /nobreak >nul
