@echo off
chcp 65001 >nul
title Reset Demo Data - RuoYi Classroom
set "MYSQL=C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe"
set "ROOT=%~dp0"
echo ============================================================
echo  Resetting RuoYi Classroom demo (MySQL 3307 / database classroom)
echo ============================================================
echo [1/5] RuoYi system tables (ry_20261117.sql)...
"%MYSQL%" --host=127.0.0.1 --port=3307 --user=root --password=123456 --default-character-set=utf8mb4 classroom < "%ROOT%sql\ry_20261117.sql" 2>nul
echo [2/5] Business tables + baseline demo data (ruoyi-biz.sql)...
"%MYSQL%" --host=127.0.0.1 --port=3307 --user=root --password=123456 --default-character-set=utf8mb4 classroom < "%ROOT%sql\ruoyi-biz.sql" 2>nul
echo [3/5] Accounts / roles / web menus (ruoyi-classroom-seed.sql)...
"%MYSQL%" --host=127.0.0.1 --port=3307 --user=root --password=123456 --default-character-set=utf8mb4 classroom < "%ROOT%sql\ruoyi-classroom-seed.sql" 2>nul
echo [4/5] Web / mini-program split permissions (ruoyi-mobile-split.sql)...
"%MYSQL%" --host=127.0.0.1 --port=3307 --user=root --password=123456 --default-character-set=utf8mb4 classroom < "%ROOT%sql\ruoyi-mobile-split.sql" 2>nul
echo [5/5] Open attendance batch for mini-program check-in (ruoyi-demo-extra.sql)...
"%MYSQL%" --host=127.0.0.1 --port=3307 --user=root --password=123456 --default-character-set=utf8mb4 classroom < "%ROOT%sql\ruoyi-demo-extra.sql" 2>nul
echo.
echo Done.
echo   teacher / 123456  (web admin + teacher)
echo   stu01 ~ stu06 / 123456  (WeChat mini-program students)
echo   3 classrooms, 6 students, 10 exercises, 38 answers, 2 homework, 2 teams, 1 mood batch.
echo   Web: http://localhost:8090   Backend: http://localhost:8081
echo   Redis service must be running (net start Redis).
echo.
pause >nul
