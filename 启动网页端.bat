@echo off
chcp 65001 >nul
title RuoYi Frontend - Classroom 8090
cd /d "%~dp0ruoyi-ui"
echo Starting RuoYi Vue3 frontend on port 8090...
echo Browser: http://localhost:8090   (teacher / 123456)
echo Make sure the backend (8081) is running first.
call npm run dev
echo.
echo Frontend stopped. Press any key to close.
pause >nul
