# Kiem tra toan bo he thong travel-manager (Postgres, Redis, 3 service backend,
# Cloudflare Tunnel, frontend Vercel). Neu co thanh phan nao chua chay dung, tu dong
# goi start-all.ps1 de khoi dong lai + redeploy frontend neu can.
# Xem docs/DEPLOYMENT.md muc "Script tu dong kiem tra & khoi dong lai".

$ScriptDir = $PSScriptRoot
$TunnelStateFile = Join-Path $ScriptDir "tunnel-url.txt"
$VercelProdUrl = "https://web-app-zeta-lime-19.vercel.app"

function Test-Port($port) {
    try {
        return (Test-NetConnection -ComputerName localhost -Port $port -InformationLevel Quiet -WarningAction SilentlyContinue)
    } catch {
        return $false
    }
}

function Test-HealthUrl($url, $timeoutSec = 8) {
    try {
        $resp = Invoke-WebRequest -Uri $url -UseBasicParsing -TimeoutSec $timeoutSec -Method Get
        return $resp.StatusCode -eq 200
    } catch {
        return $false
    }
}

Write-Host "============================================"
Write-Host "  Kiem tra he thong travel-manager"
Write-Host "============================================"
Write-Host ""

$allOk = $true

if (Test-Port 5433) {
    Write-Host "[OK]   PostgreSQL (5433)"
} else {
    Write-Host "[LOI]  PostgreSQL (5433) khong chay - script nay khong tu khoi dong duoc Postgres, kiem tra thu cong"
    $allOk = $false
}

if (Test-Port 6380) {
    Write-Host "[OK]   Redis (6380)"
} else {
    Write-Host "[LOI]  Redis (6380) khong chay"
    $allOk = $false
}

$services = @(
    @{ Name = "user-service (8281)"; Url = "http://localhost:8281/actuator/health" }
    @{ Name = "trip-service (8282)"; Url = "http://localhost:8282/actuator/health" }
    @{ Name = "finance-service (8283)"; Url = "http://localhost:8283/actuator/health" }
    @{ Name = "gateway-service (8280)"; Url = "http://localhost:8280/actuator/health" }
)
foreach ($s in $services) {
    if (Test-HealthUrl $s.Url) {
        Write-Host "[OK]   $($s.Name)"
    } else {
        Write-Host "[LOI]  $($s.Name) khong phan hoi"
        $allOk = $false
    }
}

if (-not (Get-Process cloudflared -ErrorAction SilentlyContinue)) {
    Write-Host "[LOI]  Cloudflare Tunnel khong chay (khong thay tien trinh cloudflared)"
    $allOk = $false
} elseif (Test-Path $TunnelStateFile) {
    $tunnelUrl = (Get-Content $TunnelStateFile -Raw).Trim()
    if ($tunnelUrl -and (Test-HealthUrl "$tunnelUrl/actuator/health")) {
        Write-Host "[OK]   Cloudflare Tunnel ($tunnelUrl)"
    } else {
        Write-Host "[LOI]  Cloudflare Tunnel dang chay nhung URL da luu khong phan hoi ($tunnelUrl)"
        $allOk = $false
    }
} else {
    Write-Host "[CANH BAO] cloudflared dang chay nhung khong tim thay file luu URL"
    $allOk = $false
}

if (Test-HealthUrl $VercelProdUrl) {
    Write-Host "[OK]   Frontend Vercel ($VercelProdUrl)"
} else {
    Write-Host "[LOI]  Frontend Vercel khong phan hoi"
    $allOk = $false
}

Write-Host ""
if ($allOk) {
    Write-Host "============================================"
    Write-Host "  He thong dang chay binh thuong. Khong can lam gi them."
    Write-Host "============================================"
} else {
    Write-Host "============================================"
    Write-Host "  Phat hien thanh phan chua chay dung."
    Write-Host "  Dang chay start-all.ps1 de khoi dong lai..."
    Write-Host "============================================"
    Write-Host ""
    & (Join-Path $ScriptDir "start-all.ps1")
}
