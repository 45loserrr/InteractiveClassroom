@echo off
title Reset Demo Data - Classroom
chcp 65001 >nul
set "MYSQL=C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe"
set "ROOT=%~dp0"
echo Resetting demo data (V9 + V10)...
"%MYSQL%" --host=127.0.0.1 --port=3307 --user=root --password=123456 --default-character-set=utf8mb4 < "%ROOT%src\main\resources\sql\V9__demo_data.sql" 2>nul
"%MYSQL%" --host=127.0.0.1 --port=3307 --user=root --password=123456 --default-character-set=utf8mb4 < "%ROOT%src\main\resources\sql\V10__demo_files.sql" 2>nul
"%MYSQL%" --host=127.0.0.1 --port=3307 --user=root --password=123456 --default-character-set=utf8mb4 -e "USE classroom; DELETE FROM login_log; DELETE FROM user WHERE username IN ('demo01','demo02');" 2>nul
"%MYSQL%" --host=127.0.0.1 --port=3307 --user=root --password=123456 --default-character-set=utf8mb4 < "%ROOT%demo_menu.sql" 2>nul
echo.
echo Done: 3 classrooms, 6 students, 10 exercises, 38 answers, 2 homework, 2 teams, 1 mood batch.
echo Menus ready: teacher menu = batch page; student menus are in the WeChat mini-program.
echo Login logs cleared; demo01/demo02 removed.
echo Press any key to close.
pause >nul
