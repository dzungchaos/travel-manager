@echo off
REM Kiem tra he thong travel-manager (Postgres, Redis, 3 service backend, tunnel, frontend).
REM Neu OK het thi bao OK. Neu khong, tu dong chay start-all.bat de khoi dong lai + redeploy.
REM Xem docs/DEPLOYMENT.md.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0check-system.ps1"
echo.
pause
