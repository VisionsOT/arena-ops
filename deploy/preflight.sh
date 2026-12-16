#!/usr/bin/env bash
# =====================================================================
# ArenaOps 服务器部署前置检查（在服务器上执行，不改任何东西）
# 用法： bash deploy/preflight.sh
# 退出码：0 = 全部通过；1 = 有 FAIL 项
# =====================================================================
set -uo pipefail

PASS=0; WARN=0; FAIL=0
ok()   { printf "  \033[32m[PASS]\033[0m %s\n" "$*"; PASS=$((PASS+1)); }
warn() { printf "  \033[33m[WARN]\033[0m %s\n" "$*"; WARN=$((WARN+1)); }
bad()  { printf "  \033[31m[FAIL]\033[0m %s\n" "$*"; FAIL=$((FAIL+1)); }
head_() { printf "\n\033[36m== %s ==\033[0m\n" "$*"; }

head_ "1. 操作系统"
if [ -f /etc/os-release ]; then
    . /etc/os-release; ok "系统：$PRETTY_NAME"
else
    warn "无法识别系统版本（建议 Ubuntu 22.04/24.04 或 Debian 12）"
fi

head_ "2. CPU / 内存 / 磁盘"
CORES=$(nproc 2>/dev/null || echo 1)
MEM_MB=$(awk '/MemTotal/{printf "%d", $2/1024}' /proc/meminfo 2>/dev/null || echo 0)
DISK_GB=$(df -BG /opt 2>/dev/null | awk 'NR==2{gsub("G","",$4); print $4}' || echo 0)
[ "$CORES" -ge 2 ] && ok "CPU 核数：$CORES" || warn "CPU 核数 $CORES（建议 ≥2）"
[ "$MEM_MB" -ge 1800 ] && ok "内存：${MEM_MB}MB" || warn "内存 ${MEM_MB}MB（2C2G 建议加 swap，见 deploy/README §6）"
[ "${DISK_GB:-0}" -ge 10 ] && ok "可用磁盘：${DISK_GB}GB" || bad "可用磁盘 ${DISK_GB}GB（建议 ≥10GB）"

head_ "3. JDK"
if command -v java >/dev/null 2>&1; then
    JAVA_V=$(java -version 2>&1 | head -n1)
    if java -version 2>&1 | grep -q '"11'; then ok "JDK 11：$JAVA_V"; else bad "JDK 版本不是 11：$JAVA_V"; fi
else
    bad "未安装 JDK（sudo apt install -y openjdk-11-jdk）"
fi

head_ "4. MySQL"
if command -v mysql >/dev/null 2>&1; then
    ok "mysql 客户端：$(mysql --version | cut -d, -f1)"
else
    bad "未安装 mysql 客户端（sudo apt install -y mysql-server）"
fi
if command -v systemctl >/dev/null 2>&1; then
    if systemctl is-active --quiet mysql 2>/dev/null; then ok "mysql 服务运行中"; else bad "mysql 服务未运行（systemctl start mysql）"; fi
elif ss -lnt 2>/dev/null | grep -q ':3306'; then
    ok "3306 端口在监听（非 systemd 启动）"
else
    warn "无法确认 MySQL 运行状态"
fi

head_ "5. 端口占用"
for p in 8080 80 443; do
    if ss -lnt 2>/dev/null | awk '{print $4}' | grep -q ":$p\$"; then
        warn "端口 $p 已被占用（如果是要用 Nginx，80/443 被占用属正常）"
    else
        ok "端口 $p 空闲"
    fi
done

head_ "6. 反向代理与工具"
command -v curl >/dev/null 2>&1 && ok "curl 可用" || bad "缺少 curl"
command -v nginx >/dev/null 2>&1 && ok "nginx 已安装" || warn "未安装 nginx（可选，直接访问 8080 也能演示）"
command -v systemctl >/dev/null 2>&1 && ok "systemd 可用" || bad "无 systemd，deploy.sh 不可用"

head_ "7. 时区与时间"
TZ_NAME=$(timedatectl show -p Timezone --value 2>/dev/null || echo unknown)
[ "$TZ_NAME" = "Asia/Shanghai" ] && ok "时区：Asia/Shanghai" || warn "时区为 $TZ_NAME（建议：timedatectl set-timezone Asia/Shanghai）"

head_ "8. 目录与用户"
[ -d /opt ] && ok "/opt 存在" || warn "/opt 不存在（deploy.sh 会创建）"
id arena >/dev/null 2>&1 && ok "系统用户 arena 已存在" || warn "系统用户 arena 不存在（deploy.sh init 会创建）"

printf "\n\033[36m== 汇总 ==\033[0m\n  PASS=%d  WARN=%d  FAIL=%d\n" "$PASS" "$WARN" "$FAIL"
if [ "$FAIL" -gt 0 ]; then
    printf "\033[31m有 %d 项失败，请先处理再执行 deploy.sh init\033[0m\n" "$FAIL"
    exit 1
fi
printf "\033[32m检查通过，可以执行：sudo DB_PASS='<口令>' bash deploy/deploy.sh init\033[0m\n"
