@echo off
rem VinyllaTV adb remote-control wrapper.
rem Runs tv-remote.ps1 in this process only, so no system execution-policy change is needed.
rem Usage: tv-remote.cmd [-Serial <serial>] [-List] [-Trace] [-Keys d5,k,b] [-Line]
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0tv-remote.ps1" %*
exit /b %ERRORLEVEL%
