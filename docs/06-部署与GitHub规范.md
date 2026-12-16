# 06 · 部署与 GitHub 规范

> **现状（已完成）**：仓库 **https://github.com/VisionsOT/arena-ops**（public，默认分支 `main`），
> 4 次提交 / 99 个文件已推送。本机 git 为免安装 MinGit 2.56.1（`D:\arenaops-rt\git\cmd\git.exe`）。
> 仓库已配置 `http.sslBackend=openssl` + `http.sslCAInfo=D:/arenaops-ca.crt`（原因见 `07` §5 第 13 条：
> 本机有 TLS 中间人代理，git 自带的根证书不认它）。
> 后续提交直接 `git add/commit/push` 即可；令牌不写入 `.git/config`（推送时用 `http.extraHeader` 临时注入）。

## 1. GitHub 仓库

### 1.1 仓库结构

```
arena-ops/
├── .gitignore / .gitattributes
├── README.md
├── pom.xml
├── docs/                     # 设计文档（md）+ 提交用 docx
├── sql/
│   ├── schema.sql            # 建库建表
│   ├── seed_core.sql         # 规则字典、经济配置、道具
│   └── data/                 # 生成的 CSV（不入库）+ import_data.sql（部署用）
├── tools/
│   ├── gen_dataset.py        # 数据生成器
│   ├── md_to_docx.py         # 文档生成
│   ├── dev-run.ps1           # 本机一键环境
│   └── run_e1.ps1            # 实验脚本
├── deploy/
│   ├── arena-ops.service     # systemd unit
│   ├── nginx.conf            # 反代示例
│   ├── app.env.example       # 环境变量模板
│   ├── deploy.sh             # 一键部署脚本（init/upgrade/status/logs/stop）
│   └── README.md             # 服务器操作手册 + 现场 10 步清单
└── src/
    ├── main/java/com/arenaops/...
    └── main/resources/{application.yml, mapper/, static/}
```

### 1.2 `.gitignore` 要点

```gitignore
target/
!.mvn/wrapper/maven-wrapper.jar
*.log
logs/
.idea/  *.iml  .vscode/
application-local.yml
# 大数据文件不入库，靠生成器复现
sql/data/*.csv
sql/data/manifest.json
# 但保留说明
!sql/data/.gitkeep
```

> **取舍**：25 万行 CSV 不入库（仓库会膨胀，且可重生成）；**生成脚本必须入库**。
> 交付压缩包（`项目名.zip`）里可以带上生成的 CSV 与 `seed.sql`，保证老师那边"不用跑 Python 也能起"。
> 为此额外提供 `sql/seed_full.sql.gz`（由生成器产出的纯 SQL 版本），见 1.5。

### 1.3 分支与提交规范

| 分支 | 用途 |
|---|---|
| `main` | 可运行、可演示的稳定版本（每次合并前本地 `mvn package` 通过） |
| `dev` | 集成分支 |
| `feat/<模块>-<简述>` | 功能分支，例如 `feat/risk-scorer` |

提交信息（Conventional Commits 简化版）：

```
feat(matching): 加入枚举最优队伍划分
fix(risk): 修正 z-score 在 MAD=0 时的除零
docs(design): 补充 E2 实验协议
test(economy): 增加同种子一致性测试
chore(deploy): 增加 systemd unit
```

**要求**：至少 20 次有意义的提交，跨 4 周分布（老师会看提交历史判断是否真实迭代）。

### 1.4 README 必备内容

徽章可省，但必须有：项目简介、四个内核一句话、技术栈、快速开始（建库/生成数据/构建/启动）、默认账号、截图、实验结论表、文档链接、许可。

### 1.5 交付包（`项目名.zip`）内容

```
arena-ops-src/            源码（不含 target）
  sql/schema.sql
  sql/seed_core.sql
  sql/seed_full.sql.gz    ← 全量数据（纯 SQL，免 Python）
  docs/*.md
  deploy/*
项目说明文档.docx
项目名_AI使用记录.docx
```

## 2. 服务器部署（租用云服务器，2C2G 起）

### 2.1 环境准备（一次性，可提前做）

```bash
# JDK 11
sudo apt update && sudo apt install -y openjdk-11-jdk
# MySQL 8
sudo apt install -y mysql-server
sudo mysql_secure_installation

# 建库建用户（注意：不要用 root 跑应用）
sudo mysql -e "CREATE DATABASE arena_ops DEFAULT CHARSET utf8mb4 COLLATE utf8mb4_0900_ai_ci;"
sudo mysql -e "CREATE USER 'arena'@'localhost' IDENTIFIED BY '<强口令>';"
sudo mysql -e "GRANT ALL PRIVILEGES ON arena_ops.* TO 'arena'@'localhost'; FLUSH PRIVILEGES;"
```

### 2.2 导入数据

```bash
mysql -uarena -p arena_ops < sql/schema.sql
mysql -uarena -p arena_ops < sql/seed_core.sql
# 二选一：① 纯 SQL 全量（免 Python）   ② 用生成器现场生成
gunzip -c sql/seed_full.sql.gz | mysql -uarena -p arena_ops
```

### 2.3 配置（全部走环境变量）

```bash
sudo mkdir -p /opt/arena-ops /var/log/arena-ops
sudo cp target/arena-ops-1.0.0.jar /opt/arena-ops/app.jar
sudo tee /opt/arena-ops/app.env > /dev/null <<'EOF'
DB_HOST=127.0.0.1
DB_PORT=3306
DB_NAME=arena_ops
DB_USERNAME=arena
DB_PASSWORD=<强口令>
SERVER_PORT=8080
APP_PROFILE=prod
EOF
sudo chmod 600 /opt/arena-ops/app.env
```

### 2.4 systemd（开机自启 + 崩溃重启）

`/etc/systemd/system/arena-ops.service`：

```ini
[Unit]
Description=ArenaOps Game Ops Platform
After=network.target mysql.service

[Service]
Type=simple
User=arena
WorkingDirectory=/opt/arena-ops
EnvironmentFile=/opt/arena-ops/app.env
ExecStart=/usr/bin/java -Xms256m -Xmx512m -jar /opt/arena-ops/app.jar
SuccessExitStatus=143
Restart=on-failure
RestartSec=5
StandardOutput=append:/var/log/arena-ops/app.log
StandardError=append:/var/log/arena-ops/app.log

[Install]
WantedBy=multi-user.target
```

```bash
sudo systemctl daemon-reload
sudo systemctl enable --now arena-ops
sudo systemctl status arena-ops
```

### 2.5 Nginx 反代（可选，用于 80 端口 / HTTPS）

```nginx
server {
    listen 80;
    server_name your-domain-or-ip;

    client_max_body_size 20m;

    location / {
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_read_timeout 300s;     # 实验跑批可能较久
    }
}
```

### 2.6 安全组与防火墙

```bash
sudo ufw allow 22/tcp
sudo ufw allow 80/tcp
sudo ufw allow 443/tcp
sudo ufw enable
```

云厂商安全组同步放行 80/443；**8080 不对公网开放**（只给 Nginx 用）。

### 2.7 一键部署脚本 `deploy/deploy.sh`

```bash
#!/usr/bin/env bash
set -euo pipefail
APP=/opt/arena-ops
JAR=$APP/app.jar

echo "==> 备份旧包"
[ -f "$JAR" ] && cp "$JAR" "$JAR.bak.$(date +%s)"

echo "==> 上传并重启"
scp target/arena-ops-1.0.0.jar "$USER@$HOST:$JAR"
ssh "$USER@$HOST" 'sudo systemctl restart arena-ops && sleep 3 && curl -fsS localhost:8080/api/auth/me || true'

echo "==> 健康检查"
curl -fsS "http://$HOST/api/dashboard/summary" | head -c 200 || echo "（未登录返回 401 属正常）"
```

## 3. 现场部署考核清单（20 分，按这个顺序做）

| # | 动作 | 命令 / 检查点 | 常见坑 |
|---|---|---|---|
| 1 | 环境检查 | `java -version`、`mysql --version`、`curl -V` | JDK 版本不对（必须 11） |
| 2 | 建库 | `CREATE DATABASE arena_ops` | 字符集不是 utf8mb4 |
| 3 | 导表 | `mysql < sql/schema.sql` | 外键顺序：先主表后子表 |
| 4 | 导数据 | `seed_core.sql` + `seed_full.sql.gz` | 忘了 `SET FOREIGN_KEY_CHECKS=0` |
| 5 | 改配置 | 改 `app.env` 里的 DB 口令 | 忘了 `chmod 600` |
| 6 | 启动 | `systemctl restart arena-ops` | 端口占用 / 内存不足 |
| 7 | 看日志 | `tail -f /var/log/arena-ops/app.log` | 连不上库（host/口令/权限） |
| 8 | 浏览器访问 | `http://IP` | 安全组没放行 |
| 9 | 核心演示 | 风控扫描 → 复核 → 处罚 → 申诉 → 撤销 | 账号角色不对 |
| 10 | 解释配置 | 能说出每个环境变量的作用、为什么不用 root | — |

## 4. 运行时运维

| 场景 | 做法 |
|---|---|
| 查日志 | `journalctl -u arena-ops -n 200` 或 `tail -f /var/log/arena-ops/app.log` |
| 重启 | `sudo systemctl restart arena-ops` |
| 备份数据库 | `mysqldump -uarena -p arena_ops \| gzip > backup_$(date +%F).sql.gz` |
| 查看连接数 | `mysql -e "show processlist"` |
| 内存不足 | 调 `-Xmx`；2C2G 机器建议 512m 上限 |
| 实验跑批慢 | 降低 `--matches` 或把跑批改到后台线程（本项目已异步） |

## 5. AI 使用记录（10 分，别丢）

按课程要求逐条记录：日期与工具、开发阶段、问题描述、关键提示词、AI 建议要点、采纳/未采纳及原因、测试或人工修改、相关文件与提交记录、最终结果。**至少 5 条，覆盖两个以上开发环节**。

建议固定记录的 6 个场景：
1. 选题论证（为什么放弃会议室题）
2. 匹配算法设计（枚举最优 vs 蛇形分配）
3. 风控特征与评测集设计
4. 数据生成器的可复现设计
5. MySQL 索引与慢查询排查
6. 服务器部署排障（systemd / 安全组 / 连接失败）
