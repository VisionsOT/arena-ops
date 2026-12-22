-- =====================================================================
-- ArenaOps · 基础数据（不依赖生成器，随 schema 直接导入）
-- 执行：mysql -uarena -p arena_ops < sql/seed_core.sql
-- 说明：
--   1) 后台默认账号由应用启动时 DataInitializer 幂等创建（见 docs/03 §7.5）
--   2) 本文件只放规则字典、经济参数、道具配置——它们是"可调但要有初值"的配置
-- =====================================================================

USE `arena_ops`;

-- ---------------------------------------------------------------------
-- 风控规则字典：8 维特征（对应 docs/04 §2.1）
-- 权重先验之和 = 100，风险分 = Σ weight · 归一化后的 z
-- ---------------------------------------------------------------------
INSERT INTO `risk_rule`
  (`rule_code`, `feature_name`, `weight`, `threshold`, `score_cap`, `enabled`, `description`) VALUES
('F1', '命中率 z-score',            20.00, 3.0000, 100, 1, '本人命中率相对同段位同角色均值的标准分，>3 视为异常'),
('F2', '操作稳定性（APM 方差）',      10.00, NULL,   100, 1, 'APM/反应时间离散度取负，越低越像脚本；无数值阈值，仅参与加权'),
('F3', '胜率跃迁',                  15.00, 0.2500, 100, 1, '近 20 场胜率减历史胜率，>0.25 记为跃迁'),
('F4', '关键局提升幅度',            15.00, 0.1500, 100, 1, '赛点/晋级局表现减普通局表现，>0.15 可疑'),
('F5', '事件间隔熵',                 8.00, 1.2000, 100, 1, '操作事件时间间隔香农熵，<1.2 视为过于机械'),
('F6', '账号资历',                  10.00, NULL,   100, 1, '账号天数与对局数联合评分，新号高分最可疑'),
('F7', '举报密度',                  12.00, 0.1500, 100, 1, '近 30 天被举报数/对局数，>0.15 计入'),
('F8', '效能异常（演员特征）',        10.00, NULL,   100, 1, '死亡高但输出/治疗低，判定消极比赛'),
('THRESHOLD_WEIGHTED', '加权模型判定阈值', 0.00, 55.0000, 100, 1, '加权风险分 >= 该值自动生成任务（0~100，由 recalibrate 校准）'),
('THRESHOLD_LOGISTIC', '逻辑回归判定阈值', 0.00, 35.0000, 100, 1, '逻辑回归概率*100 >= 该值自动生成任务（由 recalibrate 校准）')
ON DUPLICATE KEY UPDATE
  `weight` = VALUES(`weight`), `threshold` = VALUES(`threshold`),
  `description` = VALUES(`description`);

-- ---------------------------------------------------------------------
-- 经济参数：模拟的默认输入（对应 docs/04 §3.1）
-- ---------------------------------------------------------------------
INSERT INTO `economy_config`
  (`config_key`, `config_value`, `config_group`, `description`) VALUES
('income.match_base',        120.0000, 'INCOME',  '每场对局基础奖励'),
('income.match_win_bonus',    80.0000, 'INCOME',  '胜场额外奖励'),
('income.quest_daily',       300.0000, 'INCOME',  '每日任务奖励'),
('income.drop_rate',           1.0000, 'INCOME',  '掉落率倍率（1.0 = 基准）'),
('income.drop_base_prob',      0.3500, 'INCOME',  '单场基础掉落概率（乘以 drop_rate 倍率）'),
('income.drop_value',        420.0000, 'INCOME',  '掉落物平均价值'),
('sink.item_avg_price',      450.0000, 'SINK',    '道具平均售价'),
('sink.purchase_prob',         0.3500, 'SINK',    '玩家每日购买概率'),
('sink.fee_rate',              0.0300, 'SINK',    '交易手续费率'),
('sink.scale',                 1.0000, 'SINK',    '消耗整体倍率（调参用）'),
('player.count',             500.0000, 'PLAYER',  '模拟玩家数'),
('player.init_stock_mean',  2000.0000, 'PLAYER',  '初始存量均值'),
('player.init_stock_sd',     800.0000, 'PLAYER',  '初始存量标准差'),
('player.daily_matches',       6.0000, 'PLAYER',  '日均场次（按活跃度缩放）'),
('player.activity_alpha',      2.0000, 'PLAYER',  '活跃度 Beta 分布 α'),
('player.activity_beta',       5.0000, 'PLAYER',  '活跃度 Beta 分布 β'),
('warn.inflation_pct',        15.0000, 'GENERAL', '30 日通胀率预警阈值（%）'),
('warn.gini',                  0.6000, 'GENERAL', '基尼系数预警阈值')
ON DUPLICATE KEY UPDATE
  `config_value` = VALUES(`config_value`), `description` = VALUES(`description`);

-- ---------------------------------------------------------------------
-- 道具与掉落（P1，但经济模拟会引用，先给初值）
-- ---------------------------------------------------------------------
INSERT INTO `item` (`name`, `type`, `base_price`, `drop_rate`, `rarity`, `status`) VALUES
('强化石',     'MATERIAL',    120.00, 0.35000, 'COMMON', 1),
('精炼砂',     'MATERIAL',    260.00, 0.18000, 'COMMON', 1),
('幸运符',     'CONSUMABLE',  480.00, 0.06000, 'RARE',   1),
('复活币',     'CONSUMABLE',  650.00, 0.04000, 'RARE',   1),
('经验药水',   'CONSUMABLE',  300.00, 0.12000, 'COMMON', 1),
('限定皮肤碎片', 'SKIN',     2200.00, 0.00800, 'EPIC',   1),
('坐骑碎片',   'SKIN',       1800.00, 0.01200, 'EPIC',   1),
('公会贡献券', 'MATERIAL',    900.00, 0.01500, 'RARE',   1);

-- ---------------------------------------------------------------------
-- 示例赛季与赛事（P1 演示用）
-- ---------------------------------------------------------------------
INSERT INTO `season` (`name`, `start_date`, `end_date`, `status`)
VALUES ('S1 启航赛季', '2026-01-01', '2026-03-31', 'ONGOING');

-- ---------------------------------------------------------------------
-- 数据集登记：当前默认生成器数据集（game_code=LOL）
-- 说明：dataset_version 由 tools/gen_dataset.py 按固定 seed 计算；
--       若更换生成参数，需同步更新这里或由导入/初始化流程登记。
-- ---------------------------------------------------------------------
INSERT INTO `dataset` (`dataset_version`, `game_code`, `name`, `source_type`, `source_uri`, `status`)
VALUES ('ced58c71', 'LOL', 'ArenaOps 合成基线数据集（500 玩家 / 5000 对局）',
        'GENERATED', 'tools/gen_dataset.py', 'ACTIVE')
ON DUPLICATE KEY UPDATE
  `game_code` = VALUES(`game_code`),
  `name` = VALUES(`name`),
  `source_type` = VALUES(`source_type`),
  `source_uri` = VALUES(`source_uri`),
  `status` = VALUES(`status`);
