@echo off
title MySQL 3307 - Classroom Demo
chcp 65001 >nul

set "MYSQL_BIN=C:\Program Files\MySQL\MySQL Server 8.0\bin\mysqld.exe"
set "MYSQL_INI=C:\classroom-demo\mysql\my.ini"

echo Starting MySQL on port 3307...
echo Keep this window open while the classroom app is running.
echo Close this window to stop the database.
echo.

"%MYSQL_BIN%" --defaults-file="%MYSQL_INI%" --console

echo.
echo MySQL has stopped. Press any key to close this window.
pause >nul