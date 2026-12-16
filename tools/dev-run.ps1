#requires -Version 5.1
<#
.SYNOPSIS
    ArenaOps 本地开发环境一键脚本（Windows）
.DESCRIPTION
    为什么要这么写（踩过的坑，别改）：
      1) mysqld 在 Windows 上按 ANSI 代码页解析 --basedir/--datadir，遇到中文路径会截断，
         报 `Failed to set datadir to 'D:\data\'`。而工作区路径含"通用工作区\杂项"。
         解法：在磁盘根目录建 ASCII 目录联接（junction），mysqld 只看到 D:\arenaops-rt。
         不要用 %TEMP% 做联接：会话的 TEMP 目录名会变，第二天联接就悬空了。
      2) 进程被强杀后重启 mysqld 会报 InnoDB `Operating system error number 995`（AIO 句柄失效），
         必须加 --innodb-use-native-aio=0。
      3) 不要用 --skip-name-resolve，否则 root@localhost 无法用 127.0.0.1 登录（ERROR 1130）。
      4) 不要写 my.ini：配置文件编码（UTF-8/GBK）会让中文路径再次出错，全部用命令行参数 + --no-defaults。
.PARAMETER Init
    初始化数据库：建库建表 + seed_core + 数据集(import_data.sql，若存在) + 应用账号
.PARAMETER Stop
    停止 mysqld 与 java 进程
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File tools\dev-run.ps1 -Init
#>
param(
    [switch]$Init,
    [switch]$Stop,
    [switch]$NoApp
)

$ErrorActionPreference = 'Stop'

# ---------- 路径（ASCII 别名，勿改） ----------
# 解析真实项目路径：本脚本可能通过别名 D:\arenaops-app 被调用，
# 此时 $PSScriptRoot 是别名路径，若直接当联接目标会建出"指向自己"的坏联接。
$RealProject = $null
if (Test-Path 'D:\arenaops-app') {
    $it = Get-Item 'D:\arenaops-app' -Force
    if ($it.LinkType -eq 'Junction') { $RealProject = ($it.Target -replace '^Global\\', '') }
}
$ProjectRoot = if ($RealProject) { $RealProject } else { Split-Path -Parent $PSScriptRoot }
$RuntimeDir  = Join-Path $ProjectRoot '.runtime'
$LinkRt      = 'D:\arenaops-rt'                          # -> $RuntimeDir
$LinkApp     = 'D:\arenaops-app'                         # -> $ProjectRoot
$MysqlHome   = Join-Path $LinkRt 'mysql-8.0.28-winx64'
$MysqlData   = Join-Path $LinkRt 'mysql-data'
$MysqldExe   = Join-Path $MysqlHome 'bin\mysqld.exe'
$MysqlExe    = Join-Path $MysqlHome 'bin\mysql.exe'
$Jar         = Join-Path $LinkApp 'target\arena-ops-1.0.0.jar'
$JavaExe     = 'D:\Environment\jdk-11.0.2\bin\java.exe'
$MvnCmd      = 'D:\Environment\apache-maven-3.8.8\bin\mvn.cmd'

$DbUser, $DbName = 'root', 'arena_ops'
$AppDbUser, $AppDbPass = 'arena', 'Arena@123456'

function Write-Step($msg) { Write-Host "`n=== $msg ===" -ForegroundColor Cyan }

# ---------- 停止 ----------
if ($Stop) {
    Write-Step '停止 java / mysqld'
    Get-Process java   -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue
    Get-Process mysqld -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue
    Start-Sleep -Seconds 2
    Write-Host '已停止。' -ForegroundColor Green
    return
}

# ---------- ASCII 目录联接 ----------
Write-Step '准备 ASCII 目录联接'
if (-not (Test-Path $RuntimeDir)) { throw "缺少运行时目录：$RuntimeDir（需先放好 mysql-8.0.28-winx64 与 mysql-data）" }
foreach ($pair in @(@($LinkRt, $RuntimeDir), @($LinkApp, $ProjectRoot))) {
    $link, $target = $pair

    # 关键防护：链接路径与真实路径相同（说明脚本正跑在别名下）时，绝不能 rmdir 后重建，
    # 否则会把别名删掉、甚至建出"指向自己"的坏联接。
    $same = ($link.TrimEnd('\') -ieq $target.TrimEnd('\'))
    if ($same) { Write-Host "  $link 已是当前路径，跳过"; continue }

    if (Test-Path $link) {
        $item = Get-Item $link -Force
        if ($item.LinkType -eq 'Junction') {
            $cur = ($item.Target -replace '^Global\\', '')
            if ($cur -ieq $target) { Write-Host "  $link -> $target（已存在，跳过）"; continue }
            cmd /c rmdir "$link" 2>$null | Out-Null
        } else {
            throw "$link 已存在且不是联接，请先手动移走"
        }
    }
    cmd /c mklink /J "$link" "$target" | Out-Null
    Write-Host "  $link -> $target"
}

# mysqld 需要一个可写的临时目录（%TEMP% 可能不可写，会导致 errno 13）
New-Item -ItemType Directory -Force -Path (Join-Path $LinkRt 'tmp') | Out-Null
$env:TEMP = (Join-Path $LinkRt 'tmp')
$env:TMP  = $env:TEMP
$env:TMPDIR = $env:TEMP

$mysqldArgs = @(
    '--no-defaults',
    "--basedir=$MysqlHome", "--datadir=$MysqlData",
    '--port=3306', '--bind-address=127.0.0.1',
    '--character-set-server=utf8mb4', '--collation-server=utf8mb4_0900_ai_ci',
    '--innodb-use-native-aio=0'      # 强杀后重启必须，否则 InnoDB error 995
)

function Test-MysqlUp {
    try {
        & $MysqlExe --host=127.0.0.1 --user=$DbUser --connect-timeout=3 -e "SELECT 1" 2>$null | Out-Null
        return ($LASTEXITCODE -eq 0)
    } catch { return $false }
}

# ---------- 初始化 ----------
if ($Init) {
    Write-Step '初始化 MySQL 数据目录'
    if (-not (Test-Path $MysqlData)) { New-Item -ItemType Directory -Force -Path $MysqlData | Out-Null }
    if (-not (Test-Path (Join-Path $MysqlData 'mysql'))) {
        & $MysqldExe @mysqldArgs --initialize-insecure --console
        Write-Host '  已初始化（root 空密码，仅本机开发）'
    } else { Write-Host '  数据目录已存在，跳过初始化' }

    Write-Step '启动 MySQL（导入用）'
    Start-Process -FilePath $MysqldExe -ArgumentList $mysqldArgs -WindowStyle Hidden | Out-Null
    for ($i = 0; $i -lt 30 -and -not (Test-MysqlUp); $i++) { Start-Sleep -Seconds 1 }
    if (-not (Test-MysqlUp)) { throw 'MySQL 启动失败，请查看 D:\arenaops-rt\mysql-data 与端口占用' }

    Write-Step '导入 schema / seed_core / 数据集'
    & $MysqlExe --host=127.0.0.1 --user=$DbUser --default-character-set=utf8mb4 `
        --execute="source $(Join-Path $LinkApp 'sql\schema.sql')"
    & $MysqlExe --host=127.0.0.1 --user=$DbUser --default-character-set=utf8mb4 `
        --execute="source $(Join-Path $LinkApp 'sql\seed_core.sql')"
    $importSql = Join-Path $LinkApp 'sql\data\import_data.sql'
    if (Test-Path $importSql) {
        & $MysqlExe --host=127.0.0.1 --user=$DbUser --default-character-set=utf8mb4 --execute="source $importSql"
        Write-Host '  数据集已导入'
    } else {
        Write-Host '  未找到 sql/data/import_data.sql，跳过（可执行 python tools\gen_dataset.py --emit-sql 生成）' -ForegroundColor Yellow
    }

    Write-Step '创建应用账号'
    & $MysqlExe --host=127.0.0.1 --user=$DbUser --execute="
        CREATE USER IF NOT EXISTS '$AppDbUser'@'localhost' IDENTIFIED BY '$AppDbPass';
        CREATE USER IF NOT EXISTS '$AppDbUser'@'127.0.0.1' IDENTIFIED BY '$AppDbPass';
        GRANT ALL PRIVILEGES ON $DbName.* TO '$AppDbUser'@'localhost';
        GRANT ALL PRIVILEGES ON $DbName.* TO '$AppDbUser'@'127.0.0.1';
        FLUSH PRIVILEGES;"
    Write-Host '  初始化完成' -ForegroundColor Green

    Get-Process mysqld -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue
    Start-Sleep -Seconds 2
}

# ---------- 启动 MySQL ----------
Write-Step '启动 MySQL'
if (Test-MysqlUp) {
    Write-Host '  3306 已可用，跳过启动'
} else {
    Start-Process -FilePath $MysqldExe -ArgumentList $mysqldArgs -WindowStyle Hidden | Out-Null
    for ($i = 0; $i -lt 30 -and -not (Test-MysqlUp); $i++) { Start-Sleep -Seconds 1 }
    if (-not (Test-MysqlUp)) { throw 'MySQL 启动失败' }
    Write-Host '  MySQL 已启动 (127.0.0.1:3306)' -ForegroundColor Green
}

if ($NoApp) { Write-Host '按要求只启动数据库。' -ForegroundColor Yellow; return }

# ---------- 构建 ----------
if (-not (Test-Path $Jar)) {
    Write-Step '构建项目'
    $env:JAVA_HOME = 'D:\Environment\jdk-11.0.2'
    Push-Location $LinkApp
    & $MvnCmd -B -DskipTests package
    Pop-Location
    if (-not (Test-Path $Jar)) { throw '构建失败，未生成 jar' }
}

# ---------- 启动应用 ----------
Write-Step '启动应用'
$env:DB_HOST = '127.0.0.1'
$env:DB_PORT = '3306'
$env:DB_NAME = $DbName
$env:DB_USERNAME = $AppDbUser
$env:DB_PASSWORD = $AppDbPass
$env:SERVER_PORT = '8080'
Write-Host '  地址: http://localhost:8080'
Write-Host '  账号: admin/Admin@123  analyst01/An@123456  gm01/Gm@123456  player01/Pl@123456'
Write-Host '  按 Ctrl+C 结束' -ForegroundColor Yellow
& $JavaExe -jar $Jar
