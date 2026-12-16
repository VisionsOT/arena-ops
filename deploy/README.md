# 服务器部署手册（ArenaOps）

> 目标：在一台**全新租用的云服务器（2C2G 起）**上，从零把系统跑起来，并能在老师面前复现。
> 全文按"现场考核 20 分"的顺序编排，照着做即可。

## 0. 选机器与前置检查

| 项 | 建议 | 说明 |
|---|---|---|
| 规格 | 2C2G（最低）/ 2C4G（推荐） | JVM 用 `-Xmx512m`；2G 内存建议加 2G swap（见 §6） |
| 系统 | Ubuntu 22.04 / 24.04 LTS | 与本文所有命令一致 |
| 磁盘 | 40G 起 | MySQL 数据 + jar + 日志 |
| 带宽 | 3~5 Mbps | 演示够用 |
| 安全组 | 放行 22、80（可选 443）；**8080 不对外** | 走 Nginx 反代 |
| 时区 | Asia/Shanghai | `sudo timedatectl set-timezone Asia/Shanghai` |

上机第一件事——**前置检查（只读，不改任何东西）**：

```bash
bash deploy/preflight.sh
```

会逐项检查：系统版本、CPU/内存/磁盘、JDK 11、MySQL 运行状态、80/8080 端口占用、
curl/nginx/systemd、时区、`/opt` 与 `arena` 用户，最后给 PASS/WARN/FAIL 汇总。
**有 FAIL 先处理，再执行 `deploy.sh init`。**

## 0.1 目录约定

```
/opt/arena-ops/
├── app.jar              # 应用（单 jar，内嵌 Tomcat）
├── app.env              # 环境变量（chmod 600，含数据库口令）
└── sql/
    ├── schema.sql
    ├── seed_core.sql
    └── data/import_data.sql   # 数据集（约 8MB）
/var/log/arena-ops/app.log
```

## 1. 装环境（一次性，可提前做）

```bash
# Ubuntu / Debian
sudo apt update
sudo apt install -y openjdk-11-jdk mysql-server nginx curl
java -version    # 必须是 11
mysql --version  # 8.0+
```

> 也可以用 Docker / 云厂商镜像，但**现场要能解释每一步**，原生安装最稳。

## 2. 建库与应用账号

```bash
sudo mysql -e "CREATE DATABASE IF NOT EXISTS arena_ops DEFAULT CHARSET utf8mb4 COLLATE utf8mb4_0900_ai_ci;"
sudo mysql -e "CREATE USER IF NOT EXISTS 'arena'@'localhost' IDENTIFIED BY '换成强口令';"
sudo mysql -e "GRANT ALL PRIVILEGES ON arena_ops.* TO 'arena'@'localhost'; FLUSH PRIVILEGES;"
```

> **不要用 root 跑应用**；口令不要写进仓库，只放 `app.env`。

## 3. 一键部署

把项目目录（含 `sql/`、`target/`、`deploy/`）上传到服务器后：

```bash
cd /path/to/arena-ops
sudo DB_PASS='换成强口令' bash deploy/deploy.sh init
```

脚本会依次完成：环境检查 → 建表 → 导基础数据 → 导数据集 → 安装文件 → 建系统用户 → 装 systemd → 启动 → 健康检查。

> 首次启动会由 DataInitializer 幂等创建 4 个默认账号（`admin/Admin@123` 等，见 README）。
> 登录后请先改密，再把 `app.env` 里的 `ARENAOPS_INIT_DEFAULT_ACCOUNTS` 改为 `false` 并重启（可选）。
> 已有旧库升级时，执行一次 `mysql -uarena -p arena_ops < sql/migrations/20261216_impl_updates.sql` 对齐新增列与配置行（全新安装不需要）。

也可以用 Nginx 反代：

```bash
sudo cp deploy/nginx.conf /etc/nginx/sites-available/arena-ops
sudo ln -sf /etc/nginx/sites-available/arena-ops /etc/nginx/sites-enabled/
sudo sed -i 's/your-domain-or-ip/你的域名或IP/' /etc/nginx/sites-available/arena-ops
sudo nginx -t && sudo systemctl reload nginx
```

## 4. 现场考核 10 步（照着念都行）

| # | 动作 | 命令 / 检查点 | 常见坑 |
|---|---|---|---|
| 1 | 环境检查 | `java -version`、`mysql --version`、`curl -V` | JDK 不是 11 |
| 2 | 建库 | `CREATE DATABASE arena_ops ... utf8mb4` | 字符集不是 utf8mb4 |
| 3 | 导表 | `mysql ... < sql/schema.sql` | 顺序：先 schema 再数据 |
| 4 | 导数据 | `mysql ... < sql/seed_core.sql`、`< sql/data/import_data.sql` | 忘了 `--default-character-set=utf8mb4` |
| 5 | 改配置 | `sudo vim /opt/arena-ops/app.env` | 忘了 `chmod 600`；首次部署保持 `ARENAOPS_INIT_DEFAULT_ACCOUNTS=true`，否则没有可登录账号 |
| 6 | 启动 | `sudo systemctl restart arena-ops` | 端口被占用 / 内存不足 |
| 7 | 看日志 | `tail -f /var/log/arena-ops/app.log` | 连不上库（host/口令/权限） |
| 8 | 浏览器访问 | `http://IP/` 或 `http://IP:8080` | 安全组/防火墙没放行 |
| 9 | 核心演示 | 风控扫描 → 复核 → 处罚 → 申诉 → 撤销 | 账号角色不对（要用 admin/gm01） |
| 10 | 解释配置 | 逐个说明 `app.env` 的作用与"为什么不用 root" | 只会点页面说不清原理 |

## 5. 安全组与防火墙

```bash
sudo ufw allow 22/tcp
sudo ufw allow 80/tcp
sudo ufw allow 443/tcp
sudo ufw enable
```

云厂商控制台的安全组同步放行 80/443；**8080 不对公网开放**（只给 Nginx 用）。

## 6. 日常运维

| 场景 | 做法 |
|---|---|
| 查状态 | `sudo bash deploy/deploy.sh status` |
| 看日志 | `sudo bash deploy/deploy.sh logs` |
| 升级 | 传新 jar 后 `sudo bash deploy/deploy.sh upgrade` |
| 备份数据库 | `mysqldump -uarena -p arena_ops \| gzip > backup_$(date +%F).sql.gz` |
| 内存不足（2C2G） | 调 `-Xmx512m`；必要时加 swap：`sudo fallocate -l 2G /swapfile && sudo mkswap /swapfile && sudo swapon /swapfile` |
| 时间不对 | 应用与 Jackson 都固定 `Asia/Shanghai`；服务器装 `tzdata` 并 `sudo timedatectl set-timezone Asia/Shanghai` |

## 7. 排障对照表

| 现象 | 原因 | 处理 |
|---|---|---|
| 启动即退出，日志 `Access denied for user 'arena'` | app.env 口令错 / 只建了 `arena@localhost` 但连的是 127.0.0.1 | 补建 `arena@127.0.0.1` |
| `Communications link failure` | MySQL 没起 / bind-address 不对 | `systemctl status mysql`、`ss -lntp \| grep 3306` |
| 页面白屏、接口 401 | Nginx 没转发 Cookie / 用 IP+端口直连但 Session 域不同 | 统一走同一入口，或直连 8080 验证 |
| 中文乱码 | 库/连接字符集不是 utf8mb4 | 建库与客户端都指定 `utf8mb4` |
| 实验跑批 504 | Nginx 超时 | `proxy_read_timeout 300s`（已配） |
| 首次访问很慢 | 内嵌 Tomcat 冷启动 + `SecureRandom` 初始化 | 正常，约 3~5 秒 |

## 8. 交付前自检

```bash
curl -fsS http://127.0.0.1:8080/api/health          # {"code":200,...}
mysql -uarena -p -N -e "SELECT COUNT(*) FROM arena_ops.player"   # 500
systemctl is-enabled arena-ops                       # enabled（开机自启）
```

- [ ] 从零部署可在 15 分钟内完成
- [ ] 三个账号（admin / gm01 / analyst01）都能登录且菜单不同
- [ ] 核心闭环可完整演示
- [ ] `app.env` 权限 600，仓库里没有真实口令
- [ ] 服务器重启后服务自动起来（`systemctl is-enabled` = enabled）
