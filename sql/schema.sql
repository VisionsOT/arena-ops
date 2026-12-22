-- =====================================================================
-- ArenaOps · 游戏运营与对局治理平台
-- 数据库初始化脚本（MySQL 8.0+ / InnoDB / utf8mb4）
-- 执行：mysql -uroot -p < sql/schema.sql
-- 说明：默认账号由应用启动时 DataInitializer 幂等创建（避免硬编码 BCrypt 密文）
-- =====================================================================

CREATE DATABASE IF NOT EXISTS `arena_ops`
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;

USE `arena_ops`;

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ---------------------------------------------------------------------
-- 1. sys_user 后台账号
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `sys_user`;
CREATE TABLE `sys_user` (
  `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `username`      VARCHAR(32)  NOT NULL                COMMENT '登录名/工号',
  `password`      VARCHAR(100) NOT NULL                COMMENT 'BCrypt 密文',
  `nickname`      VARCHAR(32)  NOT NULL                COMMENT '显示名',
  `role`          VARCHAR(20)  NOT NULL DEFAULT 'PLAYER' COMMENT 'ADMIN/ANALYST/OPERATOR/PLAYER',
  `status`        TINYINT      NOT NULL DEFAULT 1      COMMENT '1 启用 0 禁用',
  `phone`         VARCHAR(20)           DEFAULT NULL   COMMENT '手机号',
  `email`         VARCHAR(64)           DEFAULT NULL   COMMENT '邮箱',
  `player_id`     BIGINT                DEFAULT NULL   COMMENT '关联玩家 ID（PLAYER 角色用于我的战绩/申诉/通知）',
  `last_login_at` DATETIME              DEFAULT NULL   COMMENT '最近登录时间',
  `created_at`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_username` (`username`),
  KEY `idx_role` (`role`),
  KEY `idx_status` (`status`),
  KEY `idx_user_player` (`player_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='后台账号表';

-- ---------------------------------------------------------------------
-- 2. operation_log 审计日志
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `operation_log`;
CREATE TABLE `operation_log` (
  `id`         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id`    BIGINT                DEFAULT NULL   COMMENT '操作人 ID（不设外键，日志独立留存）',
  `username`   VARCHAR(32)           DEFAULT NULL   COMMENT '操作人账号快照',
  `module`     VARCHAR(32)  NOT NULL                COMMENT '模块，如 PLAYER/RISK/PUNISH/ECONOMY',
  `action`     VARCHAR(32)  NOT NULL                COMMENT '动作，如 BAN/REVIEW/SIMULATE',
  `detail`     VARCHAR(500)          DEFAULT NULL   COMMENT '摘要（不含敏感信息）',
  `ip`         VARCHAR(45)           DEFAULT NULL   COMMENT '客户端 IP（兼容 IPv6）',
  `cost_ms`    INT                   DEFAULT NULL   COMMENT '耗时毫秒',
  `created_at` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
  PRIMARY KEY (`id`),
  KEY `idx_log_created` (`created_at`),
  KEY `idx_log_user` (`user_id`, `created_at`),
  KEY `idx_log_module` (`module`, `action`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='操作日志表';

-- ---------------------------------------------------------------------
-- 3. notification 站内通知
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `notification`;
CREATE TABLE `notification` (
  `id`         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id`    BIGINT       NOT NULL                COMMENT '接收人',
  `type`       VARCHAR(20)  NOT NULL                COMMENT 'RISK/PUNISH/APPEAL/EXPERIMENT/SYSTEM',
  `title`      VARCHAR(100) NOT NULL                COMMENT '标题',
  `content`    VARCHAR(500) NOT NULL DEFAULT ''     COMMENT '内容',
  `related_id` BIGINT                DEFAULT NULL   COMMENT '关联业务 ID',
  `is_read`    TINYINT      NOT NULL DEFAULT 0      COMMENT '0 未读 1 已读',
  `created_at` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_notify_user_read` (`user_id`, `is_read`, `created_at`),
  CONSTRAINT `fk_notify_user` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='站内通知表';

-- ---------------------------------------------------------------------
-- 4. player 玩家主数据（仅系统观测值，不含真值）
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `player`;
CREATE TABLE `player` (
  `id`              BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  `game_uid`        VARCHAR(40)   NOT NULL                COMMENT '游戏内唯一 ID',
  `nickname`        VARCHAR(40)   NOT NULL                COMMENT '昵称',
  `region`          VARCHAR(20)   NOT NULL DEFAULT 'CN-EAST' COMMENT '区服',
  `level`           INT           NOT NULL DEFAULT 1      COMMENT '等级',
  `mmr`             DECIMAL(10,2) NOT NULL DEFAULT 1500   COMMENT '系统观测 MMR（算法估计值）',
  `mmr_sigma`       DECIMAL(10,2) NOT NULL DEFAULT 350    COMMENT 'MMR 不确定度（TrueSkill σ）',
  `matches_played`  INT           NOT NULL DEFAULT 0      COMMENT '总对局数',
  `win_count`       INT           NOT NULL DEFAULT 0      COMMENT '胜场数',
  `report_count_30d` INT          NOT NULL DEFAULT 0      COMMENT '近 30 天被举报次数',
  `status`          TINYINT       NOT NULL DEFAULT 1      COMMENT '1 正常 0 封禁',
  `banned_until`    DATETIME               DEFAULT NULL   COMMENT '封禁到期（NULL 且 status=0 表示永久）',
  `last_active_at`  DATETIME               DEFAULT NULL   COMMENT '最近活跃',
  `dataset_version` VARCHAR(16)            DEFAULT NULL   COMMENT '数据批次',
  `created_at`      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at`      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_game_uid` (`game_uid`),
  KEY `idx_player_mmr` (`mmr`),
  KEY `idx_player_status` (`status`),
  KEY `idx_player_region` (`region`, `mmr`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='玩家主数据表';

-- ---------------------------------------------------------------------
-- 5. player_ground_truth 评测真值（业务接口禁止访问）
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `player_ground_truth`;
CREATE TABLE `player_ground_truth` (
  `player_id`       BIGINT       NOT NULL             COMMENT '玩家 ID',
  `true_mmr`        DECIMAL(10,2) NOT NULL            COMMENT '真实技能（模拟器生成）',
  `cheat_type`      VARCHAR(20)           DEFAULT NULL COMMENT 'NULL/AIMBOT/SUBTLE/ACTOR',
  `cheat_prob`      DECIMAL(4,3) NOT NULL DEFAULT 0   COMMENT '作弊概率（1.000 表示确定）',
  `dataset_version` VARCHAR(16)  NOT NULL             COMMENT '数据批次',
  `created_at`      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`player_id`),
  KEY `idx_gt_cheat` (`cheat_type`),
  CONSTRAINT `fk_gt_player` FOREIGN KEY (`player_id`) REFERENCES `player` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='玩家真值表（仅评测使用）';

-- ---------------------------------------------------------------------
-- 6. game_match 对局主表
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `game_match`;
CREATE TABLE `game_match` (
  `id`              BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  `match_uid`       VARCHAR(40)   NOT NULL                COMMENT '对局唯一标识（导入幂等键）',
  `mode`            VARCHAR(20)   NOT NULL DEFAULT 'RANKED' COMMENT '模式',
  `start_time`      DATETIME      NOT NULL                COMMENT '开始时间',
  `duration_sec`    INT           NOT NULL                COMMENT '时长（秒）',
  `winning_team`    TINYINT       NOT NULL                COMMENT '1 A 队胜 2 B 队胜',
  `avg_mmr`         DECIMAL(10,2) NOT NULL DEFAULT 0      COMMENT '双方平均 MMR',
  `mmr_gap`         DECIMAL(10,2) NOT NULL DEFAULT 0      COMMENT '两队 MMR 差',
  `quality_score`   DECIMAL(5,4)  NOT NULL DEFAULT 0      COMMENT '匹配质量分 0~1',
  `anomaly_flag`    TINYINT       NOT NULL DEFAULT 0      COMMENT '1 系统标记异常',
  `dataset_version` VARCHAR(16)            DEFAULT NULL   COMMENT '数据批次',
  `created_at`      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '入库时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_match_uid` (`match_uid`),
  KEY `idx_match_time` (`start_time`),
  KEY `idx_match_quality` (`quality_score`),
  KEY `idx_match_anomaly` (`anomaly_flag`, `start_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='对局主表';

-- ---------------------------------------------------------------------
-- 7. match_player 玩家-对局明细
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `match_player`;
CREATE TABLE `match_player` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `match_id`    BIGINT       NOT NULL                COMMENT '对局 ID',
  `player_id`   BIGINT       NOT NULL                COMMENT '玩家 ID',
  `team`        TINYINT      NOT NULL                COMMENT '1 A 队 2 B 队',
  `role_name`   VARCHAR(20)           DEFAULT NULL   COMMENT '位置/角色',
  `hero_id`     INT                   DEFAULT NULL   COMMENT '英雄/角色 ID',
  `result`      TINYINT      NOT NULL                COMMENT '1 胜 0 负',
  `kills`       INT          NOT NULL DEFAULT 0      COMMENT '击杀',
  `deaths`      INT          NOT NULL DEFAULT 0      COMMENT '死亡',
  `assists`     INT          NOT NULL DEFAULT 0      COMMENT '助攻',
  `accuracy`    DECIMAL(5,2) NOT NULL DEFAULT 0      COMMENT '命中率（%）',
  `apm`         INT          NOT NULL DEFAULT 0      COMMENT '每分钟操作数',
  `damage`      INT          NOT NULL DEFAULT 0      COMMENT '输出',
  `gold`        INT          NOT NULL DEFAULT 0      COMMENT '经济',
  `event_count` INT          NOT NULL DEFAULT 0      COMMENT '关键事件数（反作弊用）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_match_player` (`match_id`, `player_id`),
  KEY `idx_mp_player` (`player_id`),
  KEY `idx_mp_match` (`match_id`),
  CONSTRAINT `fk_mp_match` FOREIGN KEY (`match_id`) REFERENCES `game_match` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_mp_player` FOREIGN KEY (`player_id`) REFERENCES `player` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='玩家对局明细表';

-- ---------------------------------------------------------------------
-- 8. match_event 对局关键事件（P1，反作弊序列特征）
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `match_event`;
CREATE TABLE `match_event` (
  `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `match_id`      BIGINT       NOT NULL                COMMENT '对局 ID',
  `player_id`     BIGINT       NOT NULL                COMMENT '玩家 ID',
  `event_time`    INT          NOT NULL                COMMENT '对局内秒数',
  `event_type`    VARCHAR(20)  NOT NULL                COMMENT 'KILL/DEATH/SKILL/ITEM/CHAT',
  `payload`       VARCHAR(255)          DEFAULT NULL   COMMENT '事件载荷（JSON 摘要）',
  PRIMARY KEY (`id`),
  KEY `idx_event_match` (`match_id`),
  KEY `idx_event_player` (`player_id`, `event_time`),
  CONSTRAINT `fk_event_match` FOREIGN KEY (`match_id`) REFERENCES `game_match` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='对局关键事件表';

-- ---------------------------------------------------------------------
-- 9. match_experiment 匹配实验批次
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `match_experiment`;
CREATE TABLE `match_experiment` (
  `id`              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `name`            VARCHAR(100)          DEFAULT NULL   COMMENT '实验名',
  `dataset_version` VARCHAR(16)  NOT NULL                COMMENT '数据集批次',
  `algorithm`       VARCHAR(20)  NOT NULL                COMMENT 'RANDOM/ELO/GLICKO/TRUESKILL',
  `team_split`      VARCHAR(20)  NOT NULL                COMMENT 'SNAKE/ENUM_OPT/RANDOM',
  `params_json`     JSON                  DEFAULT NULL   COMMENT '参数快照',
  `params_hash`     CHAR(40)     NOT NULL                COMMENT '参数哈希（幂等键）',
  `status`          VARCHAR(20)  NOT NULL DEFAULT 'RUNNING' COMMENT 'RUNNING/SUCCESS/FAILED/STALE',
  `error_msg`       VARCHAR(500)          DEFAULT NULL   COMMENT '失败原因',
  `match_count`     INT          NOT NULL DEFAULT 0      COMMENT '参与对局数',
  `started_at`      DATETIME              DEFAULT NULL   COMMENT '开始时间',
  `finished_at`     DATETIME              DEFAULT NULL   COMMENT '结束时间',
  `created_by`      BIGINT                DEFAULT NULL   COMMENT '创建人',
  `created_at`      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_exp_idem` (`dataset_version`, `algorithm`, `team_split`, `params_hash`),
  KEY `idx_exp_status` (`status`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='匹配实验批次表';

-- ---------------------------------------------------------------------
-- 10. match_experiment_metric 实验指标（长表，便于对照）
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `match_experiment_metric`;
CREATE TABLE `match_experiment_metric` (
  `id`            BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  `experiment_id` BIGINT        NOT NULL                COMMENT '实验 ID',
  `metric_name`   VARCHAR(40)   NOT NULL                COMMENT '指标名，如 quality_mean',
  `metric_value`  DECIMAL(18,6) NOT NULL                COMMENT '指标值',
  `extra_json`    JSON                   DEFAULT NULL   COMMENT '附加信息（分桶、曲线点）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_exp_metric` (`experiment_id`, `metric_name`),
  CONSTRAINT `fk_metric_exp` FOREIGN KEY (`experiment_id`) REFERENCES `match_experiment` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='匹配实验指标表';

-- ---------------------------------------------------------------------
-- 11. risk_rule 风控规则字典（特征权重与阈值）
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `risk_rule`;
CREATE TABLE `risk_rule` (
  `id`           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `rule_code`    VARCHAR(20)  NOT NULL                COMMENT '规则编码 F1~F8',
  `feature_name` VARCHAR(64)  NOT NULL                COMMENT '特征名（中文）',
  `weight`       DECIMAL(6,2) NOT NULL DEFAULT 0      COMMENT '权重',
  `threshold`    DECIMAL(10,4)         DEFAULT NULL   COMMENT '单特征阈值（为 NULL 表示只参与加权）',
  `score_cap`    INT          NOT NULL DEFAULT 100    COMMENT '该特征分值上限',
  `enabled`      TINYINT      NOT NULL DEFAULT 1      COMMENT '1 启用 0 停用',
  `description`  VARCHAR(255)          DEFAULT NULL   COMMENT '说明',
  `updated_by`   BIGINT                DEFAULT NULL   COMMENT '最后修改人',
  `updated_at`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_rule_code` (`rule_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='风控规则字典表';

-- ---------------------------------------------------------------------
-- 12. risk_task 风险任务（证据 + 分数 + 状态）
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `risk_task`;
CREATE TABLE `risk_task` (
  `id`              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `player_id`       BIGINT       NOT NULL                COMMENT '涉嫌玩家',
  `rule_code`       VARCHAR(20)           DEFAULT NULL   COMMENT '主触发规则',
  `score`           DECIMAL(6,2) NOT NULL DEFAULT 0      COMMENT '风险分',
  `model_type`      VARCHAR(20)  NOT NULL DEFAULT 'WEIGHTED' COMMENT 'RULE/WEIGHTED/LOGISTIC',
  `features_json`   JSON                  DEFAULT NULL   COMMENT '8 维特征快照',
  `evidence_json`   JSON                  DEFAULT NULL   COMMENT '证据（对局 ID、举报 ID）',
  `status`          VARCHAR(20)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/CONFIRMED/REJECTED/EXPIRED',
  `handled_by`      BIGINT                DEFAULT NULL   COMMENT '处理人',
  `handled_at`      DATETIME              DEFAULT NULL   COMMENT '处理时间',
  `handle_reason`   VARCHAR(255)          DEFAULT NULL   COMMENT '处理理由（≥10 字）',
  `punishment_id`   BIGINT                DEFAULT NULL   COMMENT '生成的处罚 ID',
  `dataset_version` VARCHAR(16)           DEFAULT NULL   COMMENT '数据批次',
  `created_at`      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_risk_status` (`status`, `created_at`),
  KEY `idx_risk_player` (`player_id`),
  KEY `idx_risk_score` (`score`),
  CONSTRAINT `fk_risk_player` FOREIGN KEY (`player_id`) REFERENCES `player` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='风险任务表';

-- ---------------------------------------------------------------------
-- 13. punishment 处罚记录
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `punishment`;
CREATE TABLE `punishment` (
  `id`           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `player_id`    BIGINT       NOT NULL                COMMENT '被处罚玩家',
  `type`         VARCHAR(20)  NOT NULL                COMMENT 'BAN/WARN/CREDIT',
  `reason`       VARCHAR(255) NOT NULL                COMMENT '处罚理由',
  `start_at`     DATETIME     NOT NULL                COMMENT '生效时间',
  `end_at`       DATETIME              DEFAULT NULL   COMMENT '结束时间（NULL=永久）',
  `status`       VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/EXPIRED/REVOKED',
  `risk_task_id` BIGINT                DEFAULT NULL   COMMENT '来源风险任务',
  `operator_id`  BIGINT       NOT NULL                COMMENT '执行人',
  `revoked_by`   BIGINT                DEFAULT NULL   COMMENT '撤销人',
  `revoked_at`   DATETIME              DEFAULT NULL   COMMENT '撤销时间',
  `revoke_reason` VARCHAR(255)         DEFAULT NULL   COMMENT '撤销原因',
  `created_at`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_pun_player` (`player_id`, `status`),
  KEY `idx_pun_status` (`status`, `end_at`),
  CONSTRAINT `fk_pun_player` FOREIGN KEY (`player_id`) REFERENCES `player` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='处罚记录表';

-- ---------------------------------------------------------------------
-- 14. ticket 举报/申诉工单
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `ticket`;
CREATE TABLE `ticket` (
  `id`                BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `type`              VARCHAR(20)  NOT NULL                COMMENT 'REPORT/APPEAL/OTHER',
  `title`             VARCHAR(100) NOT NULL                COMMENT '标题',
  `content`           VARCHAR(1000) NOT NULL               COMMENT '内容',
  `player_id`         BIGINT       NOT NULL                COMMENT '提交人',
  `target_player_id`  BIGINT                DEFAULT NULL   COMMENT '被举报人',
  `match_id`          BIGINT                DEFAULT NULL   COMMENT '关联对局',
  `punishment_id`     BIGINT                DEFAULT NULL   COMMENT '关联处罚（申诉时必填）',
  `priority`          VARCHAR(10)  NOT NULL DEFAULT 'NORMAL' COMMENT 'LOW/NORMAL/HIGH',
  `status`            VARCHAR(20)  NOT NULL DEFAULT 'OPEN' COMMENT 'OPEN/PROCESSING/RESOLVED/REJECTED/CLOSED',
  `assignee_id`       BIGINT                DEFAULT NULL   COMMENT '受理人',
  `first_reviewer_id` BIGINT                DEFAULT NULL   COMMENT '首次复核人（处罚来源）',
  `reviewer_id`       BIGINT                DEFAULT NULL   COMMENT '当前复核人（须与首次不同）',
  `reply`             VARCHAR(500)          DEFAULT NULL   COMMENT '处理结果',
  `resolved_at`       DATETIME              DEFAULT NULL   COMMENT '完成时间',
  `created_at`        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at`        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_ticket_status` (`status`, `priority`, `created_at`),
  KEY `idx_ticket_player` (`player_id`),
  KEY `idx_ticket_pun` (`punishment_id`),
  CONSTRAINT `fk_ticket_player` FOREIGN KEY (`player_id`) REFERENCES `player` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='工单表（举报/申诉）';

-- ---------------------------------------------------------------------
-- 15. item 道具与掉落配置（P1）
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `item`;
CREATE TABLE `item` (
  `id`          BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  `name`        VARCHAR(64)   NOT NULL                COMMENT '道具名',
  `type`        VARCHAR(20)   NOT NULL DEFAULT 'MATERIAL' COMMENT 'MATERIAL/CONSUMABLE/SKIN',
  `base_price`  DECIMAL(12,2) NOT NULL DEFAULT 0      COMMENT '基准价',
  `drop_rate`   DECIMAL(6,5)  NOT NULL DEFAULT 0      COMMENT '掉落率',
  `rarity`      VARCHAR(20)   NOT NULL DEFAULT 'COMMON' COMMENT 'COMMON/RARE/EPIC',
  `status`      TINYINT       NOT NULL DEFAULT 1      COMMENT '1 上架 0 下架',
  PRIMARY KEY (`id`),
  KEY `idx_item_type` (`type`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='道具配置表';

-- ---------------------------------------------------------------------
-- 16. economy_config 经济参数
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `economy_config`;
CREATE TABLE `economy_config` (
  `id`           BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  `config_key`   VARCHAR(64)   NOT NULL                COMMENT '参数键',
  `config_value` DECIMAL(18,4) NOT NULL                COMMENT '参数值',
  `config_group` VARCHAR(32)   NOT NULL DEFAULT 'GENERAL' COMMENT 'INCOME/SINK/PLAYER/GENERAL',
  `description`  VARCHAR(255)           DEFAULT NULL   COMMENT '说明',
  `updated_by`   BIGINT                 DEFAULT NULL   COMMENT '修改人',
  `updated_at`   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_config_key` (`config_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='经济参数表';

-- ---------------------------------------------------------------------
-- 17. economy_tx 经济流水
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `economy_tx`;
CREATE TABLE `economy_tx` (
  `id`              BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  `player_id`       BIGINT        NOT NULL                COMMENT '玩家',
  `tx_time`         DATETIME      NOT NULL                COMMENT '发生时间',
  `currency`        VARCHAR(10)   NOT NULL DEFAULT 'GOLD' COMMENT '币种',
  `amount`          DECIMAL(18,2) NOT NULL                COMMENT '金额（正数）',
  `direction`       TINYINT       NOT NULL                COMMENT '1 产出 0 消耗',
  `source_type`     VARCHAR(20)            DEFAULT NULL   COMMENT 'MATCH/DROP/QUEST/SHOP/FEE',
  `ref_id`          VARCHAR(40)            DEFAULT NULL   COMMENT '业务引用',
  `dataset_version` VARCHAR(16)            DEFAULT NULL   COMMENT '数据批次',
  PRIMARY KEY (`id`),
  KEY `idx_tx_player_time` (`player_id`, `tx_time`),
  KEY `idx_tx_time_dir` (`tx_time`, `direction`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='经济流水表';

-- ---------------------------------------------------------------------
-- 18. economy_sim_run 经济模拟批次
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `economy_sim_run`;
CREATE TABLE `economy_sim_run` (
  `id`             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `name`           VARCHAR(100)          DEFAULT NULL   COMMENT '批次名',
  `days`           INT          NOT NULL DEFAULT 30    COMMENT '模拟天数',
  `runs`           INT          NOT NULL DEFAULT 1000  COMMENT '蒙特卡洛次数',
  `seed`           BIGINT       NOT NULL                COMMENT '随机种子（幂等键）',
  `params_json`    JSON                  DEFAULT NULL   COMMENT '参数快照',
  `params_hash`    CHAR(40)     NOT NULL                COMMENT '参数哈希（幂等键）',
  `drop_rate`      DECIMAL(6,3) NOT NULL DEFAULT 1.000 COMMENT '掉落率倍率',
  `sink_scale`     DECIMAL(6,3) NOT NULL DEFAULT 1.000 COMMENT '消耗倍率',
  `inflation_rate` DECIMAL(8,4)          DEFAULT NULL   COMMENT '30 日通胀率 %',
  `gini`           DECIMAL(6,4)          DEFAULT NULL   COMMENT '基尼系数',
  `p99_share`      DECIMAL(6,4)          DEFAULT NULL   COMMENT '前 1% 持有占比',
  `turnover`       DECIMAL(8,4)          DEFAULT NULL   COMMENT '周转率',
  `warn_flag`      VARCHAR(64)           DEFAULT NULL   COMMENT '预警标记，逗号分隔',
  `status`         VARCHAR(20)  NOT NULL DEFAULT 'RUNNING' COMMENT 'RUNNING/SUCCESS/FAILED',
  `created_by`     BIGINT                DEFAULT NULL   COMMENT '创建人',
  `created_at`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sim_idem` (`seed`, `params_hash`),
  KEY `idx_sim_created` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='经济模拟批次表';

-- ---------------------------------------------------------------------
-- 19. economy_sim_daily 每日模拟结果
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `economy_sim_daily`;
CREATE TABLE `economy_sim_daily` (
  `id`           BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  `run_id`       BIGINT        NOT NULL                COMMENT '模拟批次',
  `day_no`       INT           NOT NULL                COMMENT '第几天',
  `stock_p05`    DECIMAL(18,2) NOT NULL DEFAULT 0      COMMENT '总存量 P5',
  `stock_p50`    DECIMAL(18,2) NOT NULL DEFAULT 0      COMMENT '总存量 P50',
  `stock_p95`    DECIMAL(18,2) NOT NULL DEFAULT 0      COMMENT '总存量 P95',
  `inflow`       DECIMAL(18,2) NOT NULL DEFAULT 0      COMMENT '当日产出',
  `outflow`      DECIMAL(18,2) NOT NULL DEFAULT 0      COMMENT '当日消耗',
  `gini`         DECIMAL(6,4)  NOT NULL DEFAULT 0      COMMENT '当日基尼系数',
  `p99_share`    DECIMAL(6,4)  NOT NULL DEFAULT 0      COMMENT '当日前 1% 占比',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sim_day` (`run_id`, `day_no`),
  CONSTRAINT `fk_daily_run` FOREIGN KEY (`run_id`) REFERENCES `economy_sim_run` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='经济模拟每日结果表';

-- ---------------------------------------------------------------------
-- 20. season 赛季（P1）
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `season`;
CREATE TABLE `season` (
  `id`         BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
  `name`       VARCHAR(64) NOT NULL                COMMENT '赛季名',
  `start_date` DATE        NOT NULL                COMMENT '开始日期',
  `end_date`   DATE        NOT NULL                COMMENT '结束日期',
  `status`     VARCHAR(20) NOT NULL DEFAULT 'ONGOING' COMMENT 'PLANNED/ONGOING/CLOSED',
  `created_at` DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_season_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='赛季表';

-- ---------------------------------------------------------------------
-- 21. season_rank 赛季积分榜（P1）
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `season_rank`;
CREATE TABLE `season_rank` (
  `id`         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `season_id`  BIGINT       NOT NULL                COMMENT '赛季',
  `player_id`  BIGINT       NOT NULL                COMMENT '玩家',
  `points`     INT          NOT NULL DEFAULT 0      COMMENT '积分',
  `wins`       INT          NOT NULL DEFAULT 0      COMMENT '胜',
  `losses`     INT          NOT NULL DEFAULT 0      COMMENT '负',
  `buchholz`   INT          NOT NULL DEFAULT 0      COMMENT 'Buchholz 分',
  `sb`         INT          NOT NULL DEFAULT 0      COMMENT 'Sonneborn-Berger 分',
  `rank_no`    INT                   DEFAULT NULL   COMMENT '名次',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_season_player` (`season_id`, `player_id`),
  KEY `idx_rank_points` (`season_id`, `points` DESC),
  CONSTRAINT `fk_rank_season` FOREIGN KEY (`season_id`) REFERENCES `season` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_rank_player` FOREIGN KEY (`player_id`) REFERENCES `player` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='赛季积分榜';

-- ---------------------------------------------------------------------
-- 22. tournament 赛事（P1）
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `tournament`;
CREATE TABLE `tournament` (
  `id`           BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
  `season_id`    BIGINT               DEFAULT NULL   COMMENT '所属赛季',
  `name`         VARCHAR(64) NOT NULL                COMMENT '赛事名',
  `format`       VARCHAR(20) NOT NULL DEFAULT 'SWISS' COMMENT 'SWISS/ROUND_ROBIN/ELIMINATION',
  `total_rounds` INT         NOT NULL DEFAULT 5      COMMENT '总轮数',
  `status`       VARCHAR(20) NOT NULL DEFAULT 'ONGOING' COMMENT 'ONGOING/FINISHED',
  `participants_json` JSON            DEFAULT NULL   COMMENT '参赛玩家 ID 列表（按种子顺序）',
  `created_by`   BIGINT               DEFAULT NULL   COMMENT '创建人',
  `created_at`   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_tour_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='赛事表';

-- ---------------------------------------------------------------------
-- 23. tournament_pairing 每轮配对（P1）
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `tournament_pairing`;
CREATE TABLE `tournament_pairing` (
  `id`            BIGINT   NOT NULL AUTO_INCREMENT COMMENT '主键',
  `tournament_id` BIGINT   NOT NULL                COMMENT '赛事',
  `round_no`      INT      NOT NULL                COMMENT '轮次，从 1 开始',
  `board_no`      INT      NOT NULL                COMMENT '台号',
  `player_a`      BIGINT   NOT NULL                COMMENT '选手 A',
  `player_b`      BIGINT            DEFAULT NULL   COMMENT '选手 B（NULL 表示轮空）',
  `result`        TINYINT  NOT NULL DEFAULT 0      COMMENT '0 未打 1 A 胜 2 B 胜',
  `score_a`       DECIMAL(3,1) NOT NULL DEFAULT 0  COMMENT 'A 得分',
  `score_b`       DECIMAL(3,1) NOT NULL DEFAULT 0  COMMENT 'B 得分',
  `created_at`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_tour_round_board` (`tournament_id`, `round_no`, `board_no`),
  KEY `idx_pair_player_a` (`player_a`),
  KEY `idx_pair_player_b` (`player_b`),
  CONSTRAINT `fk_pair_tour` FOREIGN KEY (`tournament_id`) REFERENCES `tournament` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='瑞士轮配对表';

-- ---------------------------------------------------------------------
-- 24. dataset 数据集元数据（通用/专属方法的数据集登记，2026-12-18 新增）
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `dataset`;
CREATE TABLE `dataset` (
  `id`              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `dataset_version` VARCHAR(32)  NOT NULL                COMMENT '数据集版本号（生成器版本或导入版本）',
  `game_code`       VARCHAR(20)  NOT NULL DEFAULT 'LOL'  COMMENT '游戏编码：LOL/GENERIC/...',
  `name`            VARCHAR(100) NOT NULL                COMMENT '数据集名称',
  `source_type`     VARCHAR(20)  NOT NULL DEFAULT 'GENERATED' COMMENT 'GENERATED/IMPORTED/REAL_EXTERNAL',
  `source_uri`      VARCHAR(500)          DEFAULT NULL   COMMENT '来源说明（生成器/文件名/URL，不存敏感信息）',
  `manifest_json`   JSON                  DEFAULT NULL   COMMENT 'manifest：行数、列映射、SHA1、校验摘要',
  `status`          VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/STALE/FAILED',
  `created_by`      BIGINT                DEFAULT NULL   COMMENT '创建人（ADMIN，系统生成可为空）',
  `created_at`      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at`      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dataset_version` (`dataset_version`),
  KEY `idx_dataset_game` (`game_code`, `status`),
  CONSTRAINT `fk_dataset_creator` FOREIGN KEY (`created_by`) REFERENCES `sys_user` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='数据集元数据表（通用/专属方法的数据上下文）';

-- ---------------------------------------------------------------------
-- 25. import_job 管理员数据导入任务（2026-12-18 新增）
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `import_job`;
CREATE TABLE `import_job` (
  `id`              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `game_code`       VARCHAR(20)  NOT NULL                COMMENT '目标游戏',
  `dataset_version` VARCHAR(32)           DEFAULT NULL   COMMENT '目标数据集版本（preview 阶段可空）',
  `file_name`       VARCHAR(255)          DEFAULT NULL   COMMENT '上传文件名',
  `file_size`       BIGINT                DEFAULT NULL   COMMENT '上传文件大小（字节）',
  `status`          VARCHAR(20)  NOT NULL DEFAULT 'PREVIEWING' COMMENT 'PREVIEWING/IMPORTING/SUCCESS/FAILED',
  `preview_json`    JSON                  DEFAULT NULL   COMMENT '预览/校验报告',
  `result_json`     JSON                  DEFAULT NULL   COMMENT '导入结果（插入/跳过/失败行数）',
  `created_by`      BIGINT                DEFAULT NULL   COMMENT '操作人（ADMIN）',
  `created_at`      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `finished_at`     DATETIME              DEFAULT NULL   COMMENT '完成时间',
  PRIMARY KEY (`id`),
  KEY `idx_import_game` (`game_code`, `created_at`),
  KEY `idx_import_dataset` (`dataset_version`),
  CONSTRAINT `fk_import_creator` FOREIGN KEY (`created_by`) REFERENCES `sys_user` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='管理员数据导入任务表';

SET FOREIGN_KEY_CHECKS = 1;

-- =====================================================================
-- 建议的额外索引（数据导入完成后再建，加速导入）
-- 说明：game_match 的联合索引用于「时间段 + 质量」筛选
-- =====================================================================
-- ALTER TABLE `game_match` ADD INDEX `idx_match_time_quality` (`start_time`, `quality_score`);
