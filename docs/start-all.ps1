# Khoi dong toan bo he thong travel-manager tu dau: Redis, 3 service backend
# (user-service, trip-service, gateway-service), Cloudflare Tunnel, va redeploy
# frontend len Vercel neu URL tunnel doi. An toan de chay lai nhieu lan (idempotent) -
# thanh phan nao da chay/dang song thi duoc bo qua, khong khoi dong trung.
# Xem docs/DEPLOYMENT.md muc "Script tu dong kiem tra & khoi dong lai".

$Root = "D:\Projects\Learn\ClaudeVibeCode\travel-manager"
$ScriptDir = $PSScriptRoot
$TunnelStateFile = Join-Path $ScriptDir "tunnel-url.txt"
$RedisExe = "C:\Users\dzung\tools\redis\redis-server.exe"
$RedisConf = "C:\Users\dzung\tools\redis-instances\travel-manager\redis-travel-manager.conf"
$Cloudflared = "C:\Program Files (x86)\cloudflared\cloudflared.exe"
$VercelProdUrl = "https://web-app-zeta-lime-19.vercel.app"

function Test-HealthUrl($url, $timeoutSec = 8) {
    try {
        $resp = Invoke-WebRequest -Uri $url -UseBasicParsing -TimeoutSec $timeoutSec -Method Get
        return $resp.StatusCode -eq 200
    } catch {
        return $false
    }
}

function Wait-Health($name, $url, $maxTries = 45, $delaySec = 2) {
    for ($i = 1; $i -le $maxTries; $i++) {
        if (Test-HealthUrl $url 5) {
            Write-Host "      $name`: OK"
            return $true
        }
        Start-Sleep -Seconds $delaySec
    }
    Write-Host "      $name`: KHONG len duoc sau $($maxTries * $delaySec) giay"
    return $false
}

function Start-BackendService($name, $port) {
    if (Test-HealthUrl "http://localhost:$port/actuator/health" 3) {
        Write-Host "      $name da chay san, bo qua."
        return
    }
    $dir = Join-Path $Root $name
    $launcher = Join-Path $ScriptDir "run-service.ps1"
    # run-service.ps1 tu doc .env cua $dir roi goi mvn - tranh nhoi cac gia tri .env (vd JWT
    # key dai ~1600 ky tu) qua -ArgumentList, vi Start-Process co the dung lai command-line sai
    # khi ghep 1 chuoi -Command qua dai/qua nhieu dau nhay don long nhau.
    Start-Process powershell -ArgumentList "-NoExit", "-ExecutionPolicy", "Bypass", "-File", $launcher, "-ServiceDir", $dir -WindowStyle Normal
    Write-Host "      Da mo cua so khoi dong $name (log ghi vao $name\run.log)."
}

Write-Host "============================================"
Write-Host "  Khoi dong toan bo he thong travel-manager"
Write-Host "============================================"
Write-Host ""

# --- 1. Redis ---
Write-Host "[1/5] Redis..."
if (Get-Process redis-server -ErrorAction SilentlyContinue) {
    Write-Host "      Da chay san."
} else {
    Start-Process -FilePath $RedisExe -ArgumentList $RedisConf
    Start-Sleep -Seconds 3
    Write-Host "      Da khoi dong."
}

# --- 2. Backend services ---
# Single source of truth for the service list: adding a service means adding one line here, not
# editing three separate places.
$Services = @(
    @{ Name = "user-service"; Port = 8281 }
    @{ Name = "trip-service"; Port = 8282 }
    @{ Name = "finance-service"; Port = 8283 }
    @{ Name = "gateway-service"; Port = 8280 }
)

Write-Host "[2/5] Backend services..."
foreach ($service in $Services) {
    Start-BackendService $service.Name $service.Port
}

Write-Host "      Dang cho san sang (toi da 90 giay moi service)..."
foreach ($service in $Services) {
    Wait-Health $service.Name "http://localhost:$($service.Port)/actuator/health" | Out-Null
}

# --- 3. Cloudflare Tunnel ---
Write-Host "[3/5] Cloudflare Tunnel..."
$needNewTunnel = $true
$tunnelUrl = $null

if (Get-Process cloudflared -ErrorAction SilentlyContinue) {
    if (Test-Path $TunnelStateFile) {
        $oldUrl = (Get-Content $TunnelStateFile -Raw).Trim()
        if ($oldUrl -and (Test-HealthUrl "$oldUrl/actuator/health")) {
            Write-Host "      Tunnel hien tai van con song: $oldUrl"
            $needNewTunnel = $false
            $tunnelUrl = $oldUrl
        }
    }
}

if ($needNewTunnel) {
    Write-Host "      Dang tao tunnel moi..."
    Get-Process cloudflared -ErrorAction SilentlyContinue | Stop-Process -Force
    $tunnelLogOut = Join-Path $Root "gateway-service\tunnel-out.log"
    $tunnelLogErr = Join-Path $Root "gateway-service\tunnel-err.log"
    Remove-Item $tunnelLogOut, $tunnelLogErr -Force -ErrorAction SilentlyContinue
    Start-Process -FilePath $Cloudflared -ArgumentList "tunnel", "--url", "http://localhost:8280" `
        -RedirectStandardOutput $tunnelLogOut -RedirectStandardError $tunnelLogErr -WindowStyle Hidden

    for ($i = 1; $i -le 20; $i++) {
        Start-Sleep -Seconds 2
        $match = Select-String -Path $tunnelLogOut, $tunnelLogErr -Pattern 'https://[a-z0-9-]+\.trycloudflare\.com' -ErrorAction SilentlyContinue | Select-Object -First 1
        if ($match) {
            $tunnelUrl = $match.Matches[0].Value
            break
        }
    }

    if (-not $tunnelUrl) {
        Write-Host "      [LOI] Khong lay duoc URL tunnel trong 40 giay. Kiem tra thu cong file:"
        Write-Host "            $tunnelLogOut"
        Write-Host "            $tunnelLogErr"
        exit 1
    }
    Write-Host "      URL tunnel moi: $tunnelUrl"
    Set-Content -Path $TunnelStateFile -Value $tunnelUrl -NoNewline
}

# --- 4. Redeploy frontend chi khi tunnel doi ---
if ($needNewTunnel) {
    Write-Host "[4/5] Cap nhat Vercel va redeploy frontend..."
    Push-Location (Join-Path $Root "web-app")
    npx vercel env rm VITE_GATEWAY_BASE_URL production --yes 2>$null | Out-Null
    npx vercel env add VITE_GATEWAY_BASE_URL production --no-sensitive --value $tunnelUrl --yes
    npx vercel --prod --yes
    Pop-Location
} else {
    Write-Host "[4/5] Tunnel khong doi - khong can redeploy frontend."
}

# --- 5. Kiem tra lai lan cuoi ---
Write-Host "[5/5] Kiem tra lai lan cuoi..."
Wait-Health "Backend qua Tunnel" "$tunnelUrl/actuator/health" 5 2 | Out-Null
if (Test-HealthUrl $VercelProdUrl) {
    Write-Host "      Frontend Vercel: OK"
} else {
    Write-Host "      Frontend Vercel: KHONG phan hoi"
}

Write-Host ""
Write-Host "============================================"
Write-Host "  Hoan tat."
Write-Host "============================================"
