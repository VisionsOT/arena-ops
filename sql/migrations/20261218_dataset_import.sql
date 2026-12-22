-- =====================================================================
-- ArenaOps 通用/专属方法 & 管理员导入：数据集元数据迁移
-- 日期：2026-12-18
-- 内容：
--   1) 新增 dataset 表（数据集登记）
--   2) 新增 import_job 表（管理员导入任务）
--   3) 登记现有生成器数据集 ced58c71（game_code=LOL）
-- 说明：表数量 23 -> 25；旧库可重复执行；全新安装直接用 schema.sql + seed_core.sql
-- 执行：mysql -uarena -p arena_ops < sql/migrations/20261218_dataset_import.sql
-- =====================================================================
USE `arena_ops`;

CREATE TABLE IF NOT EXISTS `dataset` (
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

CREATE TABLE IF NOT EXISTS `import_job` (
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

INSERT INTO `dataset` (`dataset_version`, `game_code`, `name`, `source_type`, `source_uri`, `status`)
VALUES ('ced58c71', 'LOL', 'ArenaOps 合成基线数据集（500 玩家 / 5000 对局）',
        'GENERATED', 'tools/gen_dataset.py', 'ACTIVE')
ON DUPLICATE KEY UPDATE
  `game_code` = VALUES(`game_code`),
  `name` = VALUES(`name`),
  `source_type` = VALUES(`source_type`),
  `source_uri` = VALUES(`source_uri`),
  `status` = VALUES(`status`);
