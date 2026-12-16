#requires -Version 5.1
<#
.SYNOPSIS
    把本地仓库推到刚建好的 GitHub/Gitee 仓库（一条命令）
.DESCRIPTION
    本机 git 是免安装的 MinGit，路径 D:\arenaops-rt\git\cmd\git.exe（已加入用户 PATH）。
    仓库已 git init 并提交，只差一个 remote。
.PARAMETER RepoUrl
    远端地址，例如 https://github.com/你的账号/arena-ops.git
    或 git@github.com:你的账号/arena-ops.git（用 SSH 需先配 key）
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File tools\push-github.ps1 -RepoUrl https://github.com/xxx/arena-ops.git
#>
param(
    [Parameter(Mandatory = $true)][string]$RepoUrl,
    [string]$Branch = 'main'
)

$ErrorActionPreference = 'Stop'
$GitCandidates = @('git', 'D:\arenaops-rt\git\cmd\git.exe')
$Git = $null
foreach ($c in $GitCandidates) {
    try { & $c --version > $null 2>&1; $Git = $c; break } catch { }
}
if (-not $Git) { throw '未找到 git，请先确认 D:\arenaops-rt\git\cmd\git.exe 存在' }

$ProjectRoot = Split-Path -Parent $PSScriptRoot
Set-Location $ProjectRoot

if (-not (Test-Path (Join-Path $ProjectRoot '.git'))) { throw '当前目录不是 git 仓库' }

Write-Host "== 检查工作区 ==" -ForegroundColor Cyan
$dirty = & $Git status --porcelain
if ($dirty) {
    Write-Host '有未提交改动，将先提交：' -ForegroundColor Yellow
    $dirty | ForEach-Object { Write-Host "  $_" }
    & $Git add -A
    & $Git -c core.safecrlf=false commit -m 'chore: 推送前自动提交' | Out-Null
}

Write-Host "== 配置 remote ==" -ForegroundColor Cyan
$existing = & $Git remote
if ($existing -contains 'origin') {
    & $Git remote set-url origin $RepoUrl
} else {
    & $Git remote add origin $RepoUrl
}
Write-Host "  origin -> $RepoUrl"

Write-Host "== 推送 $Branch ==" -ForegroundColor Cyan
& $Git push -u origin $Branch
if ($LASTEXITCODE -ne 0) {
    Write-Host @"

推送失败。常见原因与处理：

1) 需要认证（HTTPS）：
   - GitHub 从 2021 起不再支持账号密码，请用 Personal Access Token 当密码。
   - 生成：GitHub → Settings → Developer settings → Personal access tokens → Fine-grained tokens
     权限勾选 Contents: Read and write（仓库权限）。
   - 推送时 Username 填账号，Password 贴 token。

2) 用 SSH：
   - 先有 key：ssh-keygen -t ed25519 -C "你的邮箱"
   - 把 ~/.ssh/id_ed25519.pub 内容贴到 GitHub → Settings → SSH and GPG keys
   - remote 改成：git@github.com:账号/arena-ops.git

3) 远端已有内容导致 non-fast-forward：
   - 建仓库时不要勾选 README/.gitignore/License（保持空仓库），或执行：
     git pull --rebase origin $Branch  然后再推。

4) 分支名不一致：
   - 若远端默认分支是 master：git push -u origin main:master

"@ -ForegroundColor Yellow
    exit 1
}

Write-Host "== 完成 ==" -ForegroundColor Green
& $Git log --oneline | Select-Object -First 5
& $Git remote -v
