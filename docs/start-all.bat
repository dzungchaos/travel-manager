@echo off
REM Khoi dong toan bo he thong travel-manager tu dau: Redis, 3 service backend,
REM Cloudflare Tunnel, va redeploy frontend Vercel neu URL tunnel doi.
REM An toan de chay lai nhieu lan - thanh phan da chay se duoc bo qua.
REM Xem docs/DEPLOYMENT.md.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0start-all.ps1"
echo.
pause
