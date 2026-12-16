#!/usr/bin/env bash
# =====================================================================
# ArenaOps 一键部署脚本（在服务器上执行）
#
# 前置：已安装 JDK 11、MySQL 8，已创建应用账号 arena 并可登录
# 用法：
#   sudo bash deploy.sh init      # 首次：建库 + 导表 + 导数据 + 装服务
#   sudo bash deploy.sh upgrade   # 升级：替换 jar 并重启（不动数据库）
#   sudo bash deploy.sh status    # 查看状态与健康检查
#   sudo bash deploy.sh logs      # 跟踪日志
#   sudo bash deploy.sh stop      # 停止服务
# =====================================================================
set -euo pipefail

APP_DIR="/opt/arena-ops"
LOG_DIR="/var/log/arena-ops"
SERVICE="arena-ops"
JAR_NAME="arena-ops-1.0.0.jar"
RUN_USER="arena"

# 可在执行前用环境变量覆盖
DB_NAME="${DB_NAME:-arena_ops}"
DB_USER="${DB_USER:-arena}"
DB_PASS="${DB_PASS:-}"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PKG_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"     # 含 sql/ 与 target/ 的目录

c_cyan='\033[36m'; c_green='\033[32m'; c_red='\033[31m'; c_yellow='\033[33m'; c_off='\033[0m'
step() { echo -e "\n${c_cyan}=== $* ===${c_off}"; }
ok()   { echo -e "${c_green}$*${c_off}"; }
warn() { echo -e "${c_yellow}$*${c_off}"; }
die()  { echo -e "${c_red}$*${c_off}" >&2; exit 1; }

need_root() { [ "$(id -u)" -eq 0 ] || die "请用 sudo 执行"; }

check_env() {
    step "环境检查"
    java -version 2>&1 | head -n1 || die "未找到 java"
    java -version 2>&1 | grep -q '"11' || warn "检测到的不是 JDK 11，请注意兼容性"
    command -v mysql >/dev/null || die "未找到 mysql 客户端"
    if [ -z "$DB_PASS" ]; then
        read -rsp "请输入数据库账号 $DB_USER 的密码: " DB_PASS; echo
    fi
    mysql -h127.0.0.1 -u"$DB_USER" -p"$DB_PASS" -e "SELECT 1" >/dev/null 2>&1 \
        || die "数据库连接失败，请检查 DB_USER/DB_PASS 与 mysql 账号权限"
    ok "环境检查通过"
}

do_import() {
    step "初始化数据库（$DB_NAME）"
    local schema="$PKG_DIR/sql/schema.sql"
    local seed="$PKG_DIR/sql/seed_core.sql"
    local data="$PKG_DIR/sql/data/import_data.sql"
    [ -f "$schema" ] || die "缺少 $schema"
    mysql -h127.0.0.1 -u"$DB_USER" -p"$DB_PASS" --default-character-set=utf8mb4 < "$schema"
    ok "表结构已导入"
    if [ -f "$seed" ]; then
        mysql -h127.0.0.1 -u"$DB_USER" -p"$DB_PASS" --default-character-set=utf8mb4 "$DB_NAME" < "$seed"
        ok "基础数据已导入"
    fi
    if [ -f "$data" ]; then
        step "导入数据集（约 8MB，可能需要十几秒）"
        mysql -h127.0.0.1 -u"$DB_USER" -p"$DB_PASS" --default-character-set=utf8mb4 "$DB_NAME" < "$data"
        ok "数据集已导入"
    else
        warn "未找到 $data，跳过（页面将没有玩家/对局数据）"
    fi
    local cnt
    cnt=$(mysql -h127.0.0.1 -u"$DB_USER" -p"$DB_PASS" -N -e "SELECT COUNT(*) FROM $DB_NAME.player")
    ok "player 行数：$cnt"
}

install_files() {
    step "安装文件到 $APP_DIR"
    local jar="$PKG_DIR/target/$JAR_NAME"
    [ -f "$jar" ] || die "未找到 $jar，请先在本机构建：mvn clean package -DskipTests"
    mkdir -p "$APP_DIR" "$LOG_DIR"
    if [ -f "$APP_DIR/app.jar" ]; then
        cp "$APP_DIR/app.jar" "$APP_DIR/app.jar.bak.$(date +%s)"
        warn "已备份旧 jar"
    fi
    install -m 644 "$jar" "$APP_DIR/app.jar"
    mkdir -p "$APP_DIR/sql/data"
    cp -r "$PKG_DIR/sql/"* "$APP_DIR/sql/" 2>/dev/null || true
    if [ ! -f "$APP_DIR/app.env" ]; then
        cp "$SCRIPT_DIR/app.env.example" "$APP_DIR/app.env"
        sed -i "s/^DB_NAME=.*/DB_NAME=$DB_NAME/; s/^DB_USERNAME=.*/DB_USERNAME=$DB_USER/; s/^DB_PASSWORD=.*/DB_PASSWORD=$DB_PASS/" "$APP_DIR/app.env"
        chmod 600 "$APP_DIR/app.env"
        ok "已生成 app.env（请核对后使用）"
    else
        warn "app.env 已存在，保留原配置"
    fi
    if ! id "$RUN_USER" >/dev/null 2>&1; then
        useradd --system --no-create-home --shell /usr/sbin/nologin "$RUN_USER"
        ok "已创建系统用户 $RUN_USER"
    fi
    chown -R "$RUN_USER":"$RUN_USER" "$APP_DIR" "$LOG_DIR"
    ok "文件安装完成"
}

install_service() {
    step "安装 systemd 服务"
    install -m 644 "$SCRIPT_DIR/arena-ops.service" "/etc/systemd/system/$SERVICE.service"
    systemctl daemon-reload
    systemctl enable "$SERVICE" >/dev/null
    systemctl restart "$SERVICE"
    ok "服务已启动"
}

wait_health() {
    step "健康检查"
    for i in $(seq 1 30); do
        if curl -fsS --max-time 3 http://127.0.0.1:8080/api/health >/dev/null 2>&1; then
            ok "服务健康：$(curl -fsS http://127.0.0.1:8080/api/health)"
            return 0
        fi
        sleep 1
    done
    warn "健康检查未通过，最近日志："
    tail -n 40 "$LOG_DIR/app.log" || true
    return 1
}

case "${1:-}" in
    init)
        need_root
        check_env
        do_import
        install_files
        install_service
        wait_health
        echo
        ok "部署完成。浏览器访问： http://<服务器IP>/ （默认账号 admin / Admin@123，请立即改密）"
        ;;
    upgrade)
        need_root
        install_files
        systemctl restart "$SERVICE"
        wait_health
        ok "升级完成"
        ;;
    status)
        systemctl status "$SERVICE" --no-pager || true
        echo
        curl -fsS http://127.0.0.1:8080/api/health && echo || warn "健康检查失败"
        ;;
    logs)
        tail -f "$LOG_DIR/app.log"
        ;;
    stop)
        need_root
        systemctl stop "$SERVICE"
        ok "已停止"
        ;;
    *)
        cat <<USAGE
用法: sudo bash deploy.sh <命令>

  init      首次部署：建库导数据 + 安装文件与服务 + 健康检查
  upgrade   升级：替换 jar 并重启（不动数据库）
  status    查看服务状态与健康检查
  logs      跟踪应用日志
  stop      停止服务

可用环境变量：DB_NAME DB_USER DB_PASS
例：sudo DB_PASS='你的密码' bash deploy.sh init
USAGE
        exit 1
        ;;
esac
