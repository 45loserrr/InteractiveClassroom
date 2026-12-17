@echo off
chcp 65001 >nul
title RuoYi Backend - Classroom 8081
cd /d "%~dp0"
echo Starting RuoYi backend on port 8081...
echo Make sure MySQL (3307) and Redis (6379) are running first.
java -jar "ruoyi-admin\target\ruoyi-admin.jar" --server.port=8081
echo.
echo Backend stopped. Press any key to close.
pause >nul
