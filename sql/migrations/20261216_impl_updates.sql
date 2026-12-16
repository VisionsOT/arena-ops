-- =====================================================================
-- ArenaOps 实现阶段增量迁移（在已有旧库上执行一次）
-- 说明：
--   1) 全新安装请直接使用 sql/schema.sql + sql/seed_core.sql，不需要本文件；
--   2) 本文件只做幂等/可重复执行的增量变更：新增两列 + 配置行；
--   3) 仍保持 23 张表，不新增表。
-- 执行： mysql -uarena -p arena_ops < sql/migrations/20261216_impl_updates.sql
-- =====================================================================
USE `arena_ops`;

-- 1) sys_user.player_id（PLAYER 账号绑定玩家，用于我的战绩/处罚/通知）
SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
                 WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user' AND COLUMN_NAME = 'player_id');
SET @ddl := IF(@has_col = 0,
  'ALTER TABLE `sys_user` ADD COLUMN `player_id` BIGINT DEFAULT NULL COMMENT ''关联玩家 ID（PLAYER 角色）'' AFTER `email`, ADD KEY `idx_user_player` (`player_id`)',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 2) tournament.participants_json（参赛玩家 ID 列表，按种子顺序）
SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
                 WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'tournament' AND COLUMN_NAME = 'participants_json');
SET @ddl := IF(@has_col = 0,
  'ALTER TABLE `tournament` ADD COLUMN `participants_json` JSON DEFAULT NULL COMMENT ''参赛玩家 ID 列表（按种子顺序）'' AFTER `status`',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 3) 风控全局阈值行（F1~F8 之外的两行配置）
INSERT INTO `risk_rule` (`rule_code`, `feature_name`, `weight`, `threshold`, `score_cap`, `enabled`, `description`) VALUES
('THRESHOLD_WEIGHTED', '加权模型判定阈值', 0.00, 55.0000, 100, 1, '加权风险分 >= 该值自动生成任务（0~100，由 recalibrate 校准）'),
('THRESHOLD_LOGISTIC', '逻辑回归判定阈值', 0.00, 35.0000, 100, 1, '逻辑回归概率*100 >= 该值自动生成任务（由 recalibrate 校准）')
ON DUPLICATE KEY UPDATE
  `feature_name` = VALUES(`feature_name`), `threshold` = VALUES(`threshold`),
  `description` = VALUES(`description`);

-- 4) 经济模拟的两个基础掉落参数（与 seed_core.sql 保持一致）
INSERT INTO `economy_config` (`config_key`, `config_value`, `config_group`, `description`) VALUES
('income.drop_base_prob', 0.3500, 'INCOME', '单场基础掉落概率（乘以 drop_rate 倍率）'),
('income.drop_value', 420.0000, 'INCOME', '掉落物平均价值')
ON DUPLICATE KEY UPDATE
  `config_value` = VALUES(`config_value`), `description` = VALUES(`description`);

-- 5) 演示账号 player01 绑定玩家 #2（只在尚未绑定时设置，不覆盖人工绑定）
UPDATE `sys_user`
SET `player_id` = 2
WHERE `username` = 'player01'
  AND `player_id` IS NULL
  AND EXISTS (SELECT 1 FROM `player` WHERE `id` = 2);
