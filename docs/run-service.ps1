# Script con: chay 1 service Spring Boot, tu doc .env cua chinh no roi goi mvn spring-boot:run.
# Duoc goi tu start-all.ps1 qua Start-Process (moi service 1 cua so rieng) - tach thanh file
# rieng thay vi nhoi ca cau lenh + gia tri .env vao -ArgumentList, vi cac gia tri nhu JWT key
# dai ~1600 ky tu de bi Start-Process dung lai command-line sai khi ghep thanh 1 chuoi.
param(
    [Parameter(Mandatory = $true)]
    [string]$ServiceDir
)

Set-Location $ServiceDir

$envPath = Join-Path $ServiceDir ".env"
if (Test-Path $envPath) {
    Get-Content $envPath | ForEach-Object {
        $line = $_.Trim()
        if ($line -and -not $line.StartsWith('#') -and $line.Contains('=')) {
            $idx = $line.IndexOf('=')
            $key = $line.Substring(0, $idx).Trim()
            $value = $line.Substring($idx + 1).Trim()
            Set-Item -Path "env:$key" -Value $value
        }
    }
}

mvn spring-boot:run 2>&1 | Tee-Object -FilePath (Join-Path $ServiceDir "run.log")
