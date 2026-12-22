# ArenaOps · 游戏运营与对局治理平台

> 2026 软件开发实践 · 期末项目 · Java Web 管理系统
> 一个**以算法内核承载创新**的游戏运营后台：不靠"多写业务规则"，靠"可复现的实验结论"。

## 这个项目是什么

游戏上线后，运营团队每天要做四件"必须算"的事：**给玩家配对、抓作弊、控经济、排赛程**。
市场上多数"游戏后台"只做前者之外的增删改查。本项目把四件事做成**可跑批、可对照、可复现**的算法模块，
外面套一层完整的运营管理系统（玩家、对局、处罚、申诉、工单、报表、权限、日志）。

## 四个创新内核（都带 ground truth 与对照基线）

| 内核 | 要回答的问题 | 算法 | 可证明什么 |
|---|---|---|---|
| 匹配引擎 | 这 10 个人怎么分成两队最公平 | ELO / Glicko / TrueSkill-lite + **枚举最优队伍划分** | 质量分、胜率偏离、50±5% 对局占比 |
| 风控反作弊 | 谁在开挂，凭什么 | 8 维行为特征 + 可解释权重 / 逻辑回归系数推理 + 标签回流 | Precision / Recall / F1、分型召回 |
| 经济模拟 | 三个月后游戏币会不会通胀 | 存量递推 + 1000 次蒙特卡洛 | 30 日通胀率、基尼系数、p99 集中度 |
| 赛制编排 | 瑞士轮下一轮谁打谁 | 约束回溯配对 + 局部交换修复 | 配对可行性 100%、重复对局 0 |

## 为什么它不是"AI 一句话能生成"的

1. **数据有答案**：对局由 Bradley-Terry 模型生成，每个玩家有隐藏真实 MMR、每个作弊样本有标签——评价指标算得出来。
2. **有对照基线**：随机匹配 vs ELO vs TrueSkill；随机抽检 vs 规则阈值 vs 特征评分。老师说"你的好在哪"，拿表。
3. **有工程正确性**：10 人队伍划分是枚举**全局最优**；证据链、审计日志、幂等重跑、标签回流闭环。
4. **AI 只是组件**：逻辑回归系数离线训练、Java 端只做 `w·x` 推理；LLM 仅用于"运营日报自然语言摘要"，且失败可降级。

## 目录结构

```
arena-ops/
├── README.md
├── .gitignore / .gitattributes
├── docs/
│   ├── 01-选题论证.md            # 给老师看的一页纸 + 创新点论证 + 答辩话术
│   ├── 02-需求规格.md            # 角色、模块、业务闭环、状态机、验收标准
│   ├── 03-系统与数据库设计.md      # 架构、包结构、接口清单、ER、表说明、安全
│   ├── 04-算法与评测设计.md        # 四内核伪代码 + 四组可复现实验
│   ├── 05-数据生成方案.md         # 模拟器、ground truth、量与合规
│   ├── 06-部署与GitHub规范.md     # 仓库规范、服务器部署、AI 记录要求
│   ├── 07-开发环境.md             # Windows 本机环境、中文路径坑、启动步骤
│   ├── 08-实验记录-E1.md          # ★ 匹配引擎的实测结论（真实数字）
│   ├── 09-交接说明.md             # ★ 当前进度、环境、坑表、剩余工作顺序
│   ├── 14-实现与验证记录.md        # ★ 接手实现阶段的功能、实测结果与已知偏差
│   ├── 15-本地验收记录.md          # ★ 重建数据库与端到端验证记录
│   ├── 16-真实数据外部验证.md       # ★ Kaggle 真实 LoL 数据下载与时长分布对照（负结果）
│   ├── 17-通用与专属方法设计.md     # ★ 通用方法 / LoL 适配层 / 管理员导入的下一步设计
│   ├── 10-现场演示脚本.md          # ★ 5 分钟演示分镜 + 10 个答辩问答 + 翻车预案
│   ├── 11-开工指令.md              # ★ 可直接复制给下一个执行模型的完整任务书
│   ├── 12-开场词.md                # 演示/答辩开场词（15/60/90 秒，可直接朗读）
│   ├── 13-新对话开场词.md          # ★ 开新 AI 对话时粘贴的第一条消息（三个版本）
│   ├── AI使用记录-模板.md          # 6 条真实记录（提交前补 commit 哈希）
│   ├── ArenaOps-项目说明文档.docx   # ★ 提交用（44 页 / 50 表，由 md 生成）
│   └── ArenaOps-AI使用记录.docx     # ★ 提交用
├── sql/
│   ├── schema.sql               # 23 张表完整 DDL（含注释与索引）
│   ├── seed_core.sql            # 基础数据（规则字典、经济配置）
│   └── data/                    # 生成器输出：CSV + import_data.sql（部署用）
├── deploy/
│   ├── preflight.sh             # 服务器上机前置检查（只读）
│   ├── deploy.sh                # 一键部署（init/upgrade/status/logs/stop）
│   ├── arena-ops.service        # systemd unit
│   ├── nginx.conf               # 反向代理示例
│   ├── app.env.example          # 环境变量模板（不含真实口令）
│   └── README.md                # 部署手册 + 现场 10 步清单
├── tools/
│   ├── gen_dataset.py           # 数据生成器（固定随机种子，可复现）
│   ├── fetch_mysql.py           # 下载免安装 MySQL（镜像限速时的备选）
│   ├── md_to_docx.py            # Markdown → DOCX（生成提交文档）
│   ├── dev-run.ps1              # 一键：建 ASCII 联接 + 起库 + 起应用
│   ├── run_e1.ps1               # 跑 E1 匹配实验并打印对照表
│   ├── train_risk_model.py      # E2 风控离线训练（numpy 逻辑回归 + 加权/规则对照）
│   ├── demo_seed.py             # 一键准备 E2 扫描 / E3 模拟 / E4 瑞士轮演示数据
│   ├── smoke_test.py            # 端到端 HTTP 冒烟验收
│   ├── push-github.ps1          # 建好远端仓库后一条命令推送
│   └── fix-ps1-bom.ps1          # 给 .ps1 补 UTF-8 BOM（PS 5.1 必需）
└── src/
```

## 技术选型（与课程要求逐条对齐）

| 要求 | 本项目 |
|---|---|
| Java Web | Spring Boot 2.7.18（内嵌 Tomcat，`java -jar` 部署） |
| 持久层 | MyBatis + PageHelper（SQL 可控、便于讲数据库设计） |
| 数据库 | MySQL 8（InnoDB、事务、行锁、分区） |
| 前端 | Vue 3 + Element Plus + ECharts，静态资源随 jar 部署，**不依赖外网 CDN** |
| 权限 | Session + 拦截器 + `@RequireRole` 双端校验 |
| 日志 | Spring AOP + `@OpLog` 注解，操作日志入库可查 |
| 部署 | 单 jar + MySQL + Nginx（可选）+ systemd；环境变量注入配置 |

## 快速开始

```powershell
# Windows 一键：建 ASCII 目录联接 → 起 MySQL → 起应用（首次加 -Init 建表导数据）
powershell -ExecutionPolicy Bypass -File tools\dev-run.ps1 -Init

# 运行 E1 匹配实验（另开一个窗口）
powershell -ExecutionPolicy Bypass -File tools\run_e1.ps1 -Matches 20000 -Seeds "20260101,20260102,20260103"
```

手动方式（Linux/服务器上就是标准流程）：

```bash
mysql -uroot -p < sql/schema.sql
mysql -uroot -p arena_ops < sql/seed_core.sql
mysql -uroot -p arena_ops < sql/data/import_data.sql   # 或用 tools/gen_dataset.py 重新生成
mvn clean package -DskipTests
java -jar target/arena-ops-1.0.0.jar
# 浏览器访问 http://localhost:8080
```

> Windows 本机没有 MySQL 可用，需用免安装版 + 目录联接绕开中文路径问题，详见 [07-开发环境.md](docs/07-开发环境.md)。

默认账号（应用启动时幂等创建，不写死在 SQL 里；首次登录请改密）：

| 账号 | 角色 | 密码 |
|---|---|---|
| `admin` | ADMIN | `Admin@123` |
| `analyst01` | ANALYST | `An@123456` |
| `gm01` | OPERATOR | `Gm@123456` |
| `player01` | PLAYER | `Pl@123456` |

## 状态

设计与环境完成后，接手实现阶段已补齐：玩家/对局接口、11 个算法测试类、风控内核与闭环、
经济模拟、瑞士轮、后端报表、CSV 导入，以及 Vue3 + Element Plus + ECharts 本地化前端。
实测数据与已知偏差见 [14-实现与验证记录.md](docs/14-实现与验证记录.md)。

| 阶段 | 内容 | 状态 |
|---|---|---|
| M0 | 设计包（11 份文档）+ 23 表 DDL + 数据生成器 + 免安装 MySQL + 提交用 docx | ✅ 完成 |
| M1 | 工程骨架、认证权限、操作日志、日志导出、玩家/对局查询、CSV 导入 | ✅ 完成并冒烟通过 |
| M2 | 匹配引擎（ELO/Glicko/TrueSkill/枚举最优/ε-greedy）+ 实验台 + E1 实测 | ✅ 完成，结论见 docs/08 |
| M3 | 风控评分 + 复核 → 处罚 → 申诉闭环 + E2 | ✅ 完成（E2 F1：加权 0.8085 / 逻辑回归 1.0） |
| M4 | 经济模拟 + 瑞士轮 + 报表 + 前端 | ✅ 完成（E3/E4 实测见 docs/14） |
| 交付 | 本地 git 仓库（多模块提交，含 11 个测试类 40 个测试） | ✅ 完成 |
| 交付 | GitHub 远端仓库 | ✅ https://github.com/VisionsOT/arena-ops （public，main） |
| 交付 | 服务器部署 | ⏸ 等租机器（`deploy/preflight.sh` + `deploy.sh init`） |

### 一键验证

```powershell
mvn test                     # 40 个单元测试
powershell -File tools\dev-run.ps1
powershell -File tools\run_e1.ps1 -Matches 20000 -Seeds "20260101,20260102,20260103"
python tools\demo_seed.py    # E2 扫描 + E3 baseline/tuned + E4 32 人 5 轮
python tools\smoke_test.py   # 真实 HTTP 端到端冒烟
```

前端：浏览器打开 `http://localhost:8080`，演示账号见上表（`admin` 全功能；`player01` 仅我的空间/通知）。

## 许可

课程项目，仅用于教学。数据全部由本项目生成器合成，不含任何真实玩家信息。
