@echo off
chcp 65001 >nul
title Start Classroom Demo Environment (MySQL + Redis + Backend + Web)
set "ROOT=%~dp0"
echo [1/4] Ensure Redis service...
net start Redis >nul 2>&1
echo [2/4] Ensure MySQL 3307...
powershell -NoProfile -Command "if (-not (Test-NetConnection 127.0.0.1 -Port 3307 -InformationLevel Quiet)) { Start-Process -FilePath 'C:\Program Files\MySQL\MySQL Server 8.0\bin\mysqld.exe' -ArgumentList '--defaults-file=C:\classroom-demo\mysql\my.ini','--console' -WindowStyle Minimized }"
echo [3/4] Start backend 8081 (new window)...
if not exist "%ROOT%ruoyi-admin\target\ruoyi-admin.jar" (
  echo Backend jar missing. Run: mvn -DskipTests package
  pause
  exit /b 1
)
start "Classroom Backend 8081" cmd /c "cd /d ""%ROOT%"" && java -jar ruoyi-admin\target\ruoyi-admin.jar --server.port=8081"
echo [4/4] Start web frontend 8090 (new window)...
start "Classroom Web 8090" cmd /c "cd /d ""%ROOT%ruoyi-ui"" && npm run dev"
echo.
echo Web:      http://localhost:8090   (teacher / 123456)
echo Backend:  http://localhost:8081
echo Student:  WeChat DevTools -^> import miniprogram folder (stu01 / 123456)
echo Wait ~20s for backend startup. Press any key to close this launcher.
pause >nul
