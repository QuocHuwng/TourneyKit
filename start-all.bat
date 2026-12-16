@echo off
chcp 65001 >nul
setlocal

set "ROOT_DIR=%~dp0"
set "BACKEND_DIR=%ROOT_DIR%backend"
set "FRONTEND_DIR=%ROOT_DIR%frontend"

rem Mac dinh chay profile local (H2 MySQL-mode + Flyway + Gmail SMTP that) de chay on dinh ngay.
rem Neu da tao DB tourneykit_db tren MySQL, chay: start-all.bat dev
set "SPRING_PROFILE=local"
if /I "%~1"=="dev" set "SPRING_PROFILE=dev"

echo ============================================================
echo   TOURNEYKIT - KHOI DONG DU AN (BACKEND + FRONTEND)
echo ============================================================
echo.

where java >nul 2>&1
if errorlevel 1 (
    echo [LOI] Khong tim thay Java 21 tren may. Vui long cai JDK 21.
    pause
    exit /b 1
)

where npm >nul 2>&1
if errorlevel 1 (
    echo [LOI] Khong tim thay Node.js / npm tren may. Vui long cai Node.js.
    pause
    exit /b 1
)

if not exist "%FRONTEND_DIR%\node_modules" (
    echo [FE] Chua co node_modules, dang cai dat thu vien Frontend...
    pushd "%FRONTEND_DIR%"
    call npm install
    popd
)

echo [CONFIG] Backend Profile: %SPRING_PROFILE%
echo [1/2] Dang mo cua so Backend (Spring Boot :8080)...
start "TourneyKit - Backend" /D "%BACKEND_DIR%" cmd /k "set SPRING_PROFILES_ACTIVE=%SPRING_PROFILE%&& gradlew.bat bootRun --no-daemon"

echo [2/2] Dang mo cua so Frontend (React Vite :5173)...
start "TourneyKit - Frontend" /D "%FRONTEND_DIR%" cmd /k "npm run dev"

echo.
echo Dang cho Backend & Frontend khoi dong (10 giay)...
timeout /t 10 /nobreak >nul
start "" "http://localhost:5173"

echo.
echo ============================================================
echo   DA KHOI DONG XONG!
echo   - Frontend : http://localhost:5173
echo   - Backend  : http://localhost:8080/api/health
echo   - Swagger  : http://localhost:8080/swagger-ui.html
echo   De tat nhanh ca 2 dich vu, dup click file: stop-all.bat
echo ============================================================
echo.
pause
endlocal
