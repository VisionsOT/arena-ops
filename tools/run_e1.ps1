#requires -Version 5.1
<#
.SYNOPSIS
    跑 E1 匹配实验并打印对照表（Windows PowerShell 版）
.DESCRIPTION
    为什么不用 curl：PowerShell 5.1 把带引号的 JSON 传给 curl.exe 时会吞掉引号，
    服务端收到 {algorithm":...} 直接 400/500。用 Invoke-RestMethod + WebSession 最稳。
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File tools\run_e1.ps1 -Matches 20000 -Seeds 20260101,20260102,20260103
#>
param(
    [string]$Base = 'http://127.0.0.1:8080',
    [int]$Matches = 20000,
    [string]$TeamSplit = 'ENUM_OPT',
    [double]$Epsilon = 0.1,
    [string]$Seeds = '20260101',
    [string]$User = 'admin',
    [string]$Pass = 'Admin@123',
    [string]$OutFile = ''
)

$ErrorActionPreference = 'Stop'

Write-Host "登录 $Base ..." -ForegroundColor Cyan
$session = New-Object Microsoft.PowerShell.Commands.WebRequestSession
$loginBody = @{ username = $User; password = $Pass } | ConvertTo-Json
$login = Invoke-RestMethod -Uri "$Base/api/auth/login" -Method Post `
    -WebSession $session -ContentType 'application/json' -Body $loginBody
if ($login.code -ne 200) { throw "登录失败：$($login.message)" }

$rows = @()
$seedList = $Seeds -split '[,;\s]+' | Where-Object { $_ -ne '' } | ForEach-Object { [long]$_ }
foreach ($seed in $seedList) {
    Write-Host "跑批 seed=$seed matches=$Matches split=$TeamSplit ..." -ForegroundColor Cyan
    $body = @{
        algorithm = 'ALL'
        teamSplit = $TeamSplit
        matches   = $Matches
        seed      = $seed
        epsilon   = $Epsilon
    } | ConvertTo-Json
    $resp = Invoke-RestMethod -Uri "$Base/api/experiments/match/run" -Method Post `
        -WebSession $session -ContentType 'application/json' -Body $body -TimeoutSec 900
    if ($resp.code -ne 200) { throw "实验失败：$($resp.message)" }

    foreach ($e in $resp.data) {
        $m = $e.metrics
        $rows += [pscustomobject]@{
            seed      = $seed
            id        = $e.id
            algorithm = $e.algorithm
            split     = $e.teamSplit
            quality   = [math]::Round($m.quality_mean, 4)
            pool_gap  = [math]::Round($m.pool_gap, 1)
            pool_sd   = [math]::Round($m.pool_sd, 1)
            true_gap  = [math]::Round($m.true_gap, 1)
            stomp_pct = [math]::Round($m.stomp_pct, 2)
            mae       = [math]::Round($m.mae, 1)
            rmse      = [math]::Round($m.rmse, 1)
            ms        = $m.duration_ms
        }
    }
}

Write-Host "`n=== 明细 ===" -ForegroundColor Green
$rows | Format-Table -AutoSize | Out-String -Width 200 | Write-Host

Write-Host "=== 多 seed 平均 ===" -ForegroundColor Green
$summary = $rows | Group-Object algorithm | ForEach-Object {
    [pscustomobject]@{
        algorithm = $_.Name
        runs      = $_.Count
        quality   = [math]::Round(($_.Group | Measure-Object quality -Average).Average, 4)
        pool_gap  = [math]::Round(($_.Group | Measure-Object pool_gap -Average).Average, 1)
        true_gap  = [math]::Round(($_.Group | Measure-Object true_gap -Average).Average, 1)
        stomp_pct = [math]::Round(($_.Group | Measure-Object stomp_pct -Average).Average, 2)
        mae       = [math]::Round(($_.Group | Measure-Object mae -Average).Average, 1)
        rmse      = [math]::Round(($_.Group | Measure-Object rmse -Average).Average, 1)
    }
} | Sort-Object algorithm

$summary | Format-Table -AutoSize | Out-String -Width 200 | Write-Host

if ($OutFile) {
    $rows | Export-Csv -Path $OutFile -NoTypeInformation -Encoding UTF8
    Write-Host "明细已写入 $OutFile" -ForegroundColor Yellow
}
