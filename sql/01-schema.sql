-- FitLife 初始化脚本
-- 容器首次启动时由 docker-entrypoint-initdb.d 自动执行，按文件名排序

CREATE DATABASE IF NOT EXISTS `fitlife`
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;

USE `fitlife`;

-- ---------------------------------------------------------------
-- 1. 用户档案（只保留“当前”状态，历史体重在 t_body_metric）
-- 表名避开 MySQL 关键字 user
-- ---------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `app_user` (
  `id`               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `openid`           VARCHAR(64)     NOT NULL                COMMENT '微信 openid / 网页版 phone_xxx，登录唯一标识',
  `phone`            VARCHAR(20)              DEFAULT NULL    COMMENT '手机号，网页版登录标识，微信用户可为空',
  `nickname`         VARCHAR(64)     NOT NULL DEFAULT ''      COMMENT '昵称',
  `avatar_url`       VARCHAR(512)    NOT NULL DEFAULT ''      COMMENT '头像地址',
  `gender`           TINYINT         NOT NULL DEFAULT 0       COMMENT '0 未知 1 男 2 女',
  `birth_year`       SMALLINT        NOT NULL DEFAULT 2000    COMMENT '出生年份，年龄实时计算',
  `height_cm`        DECIMAL(4,1)    NOT NULL DEFAULT 170.0,
  `activity_level`   TINYINT         NOT NULL DEFAULT 2       COMMENT '1 久坐 2 轻度 3 中度 4 高强度',
  `goal_type`        TINYINT         NOT NULL DEFAULT 1       COMMENT '1 减脂 2 维持 3 增肌',
  `target_weight_kg` DECIMAL(5,1)             DEFAULT NULL,
  `target_date`      DATE                     DEFAULT NULL,
  `created_at`       DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`       DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_openid` (`openid`),
  UNIQUE KEY `uk_phone` (`phone`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '用户档案';

-- ---------------------------------------------------------------
-- 2. 身体数据：一天一条，重复提交覆盖
-- ---------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `t_body_metric` (
  `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `user_id`      BIGINT UNSIGNED NOT NULL,
  `record_date`  DATE            NOT NULL,
  `weight_kg`    DECIMAL(5,2)    NOT NULL,
  `body_fat_pct` DECIMAL(4,1)             DEFAULT NULL,
  `waist_cm`     DECIMAL(4,1)             DEFAULT NULL,
  `hip_cm`       DECIMAL(4,1)             DEFAULT NULL,
  `chest_cm`     DECIMAL(4,1)             DEFAULT NULL,
  `arm_cm`       DECIMAL(4,1)             DEFAULT NULL,
  `thigh_cm`     DECIMAL(4,1)             DEFAULT NULL,
  `note`         VARCHAR(255)    NOT NULL DEFAULT '',
  `created_at`   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_date` (`user_id`, `record_date`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '身体数据记录';

-- ---------------------------------------------------------------
-- 3. 每日目标版本：只增不改，保证历史统计口径一致
-- 查询某天目标：effective_date <= 当天 ORDER BY effective_date DESC LIMIT 1
-- ---------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `t_user_target` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `user_id`        BIGINT UNSIGNED NOT NULL,
  `effective_date` DATE     NOT NULL COMMENT '从这天起生效',
  `bmr`            SMALLINT          DEFAULT NULL COMMENT '基础代谢 kcal',
  `tdee`           SMALLINT          DEFAULT NULL COMMENT '每日总消耗 kcal',
  `kcal`           SMALLINT NOT NULL COMMENT '每日目标热量',
  `protein_g`      SMALLINT NOT NULL,
  `carbs_g`        SMALLINT NOT NULL,
  `fat_g`          SMALLINT NOT NULL,
  `source`         TINYINT  NOT NULL DEFAULT 1 COMMENT '1 自动测算 2 手动调整',
  `created_at`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_date` (`user_id`, `effective_date`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '每日营养目标版本';

-- ---------------------------------------------------------------
-- 4. 食物营养库（每 100g 营养值）
-- ---------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `t_food` (
  `id`           BIGINT UNSIGNED  NOT NULL AUTO_INCREMENT,
  `name`         VARCHAR(64)      NOT NULL,
  `alias`        VARCHAR(255)     NOT NULL DEFAULT ''      COMMENT '别名，逗号分隔，用于搜索命中',
  `pinyin`       VARCHAR(255)     NOT NULL DEFAULT ''      COMMENT '拼音首字母，用于快速检索',
  `category`     VARCHAR(32)      NOT NULL DEFAULT ''      COMMENT '谷薯/肉蛋/蔬菜/水果/乳品/零食',
  `brand`        VARCHAR(64)      NOT NULL DEFAULT '',
  `kcal_100g`    DECIMAL(6,2)     NOT NULL                 COMMENT '每 100g 热量 kcal',
  `protein_100g` DECIMAL(5,2)     NOT NULL DEFAULT 0,
  `carbs_100g`   DECIMAL(5,2)     NOT NULL DEFAULT 0,
  `fat_100g`     DECIMAL(5,2)     NOT NULL DEFAULT 0,
  `fiber_100g`   DECIMAL(5,2)     NOT NULL DEFAULT 0,
  `sodium_100g`  DECIMAL(7,2)              DEFAULT NULL     COMMENT 'mg',
  `unit_name`    VARCHAR(16)      NOT NULL DEFAULT '克'     COMMENT '常用单位：碗/个/份/片',
  `unit_grams`   DECIMAL(7,2)     NOT NULL DEFAULT 100     COMMENT '1 个单位等于多少克',
  `source`       TINYINT          NOT NULL DEFAULT 1       COMMENT '1 内置 2 用户自建 3 接口同步',
  `creator_id`   BIGINT UNSIGNED           DEFAULT NULL,
  `status`       TINYINT          NOT NULL DEFAULT 1       COMMENT '1 正常 0 隐藏',
  `search_count` INT UNSIGNED     NOT NULL DEFAULT 0       COMMENT '搜索热度，用于排序',
  `created_at`   DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_name` (`name`),
  KEY `idx_category` (`category`),
  KEY `idx_creator` (`creator_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '食物营养库';

-- ---------------------------------------------------------------
-- 5. 饮食记录：营养值做快照，食物库变更不影响历史
-- ---------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `t_food_log` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `user_id`     BIGINT UNSIGNED NOT NULL,
  `log_date`    DATE            NOT NULL COMMENT '按 Asia/Shanghai 截出的日期',
  `meal`        TINYINT         NOT NULL COMMENT '1 早餐 2 午餐 3 晚餐 4 加餐',
  `food_id`     BIGINT UNSIGNED          DEFAULT NULL      COMMENT '食物被删除后置空，靠快照展示',
  `food_name`   VARCHAR(64)     NOT NULL                   COMMENT '名称快照',
  `quantity`    DECIMAL(5,2)    NOT NULL DEFAULT 1         COMMENT '份数',
  `amount_g`    DECIMAL(7,2)    NOT NULL                   COMMENT '总克数，统计唯一口径',
  `kcal`        DECIMAL(6,2)    NOT NULL                   COMMENT '该条记录总热量快照',
  `protein_g`   DECIMAL(5,2)    NOT NULL DEFAULT 0,
  `carbs_g`     DECIMAL(5,2)    NOT NULL DEFAULT 0,
  `fat_g`       DECIMAL(5,2)    NOT NULL DEFAULT 0,
  `source`      TINYINT         NOT NULL DEFAULT 1         COMMENT '1 手动 2 Agent 解析',
  `created_at`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_user_date` (`user_id`, `log_date`),
  KEY `idx_user_food` (`user_id`, `food_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '饮食记录';

-- ---------------------------------------------------------------
-- 6. 每日汇总（物化表，写入记录时同步刷新）
-- ---------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `t_daily_summary` (
  `user_id`      BIGINT UNSIGNED NOT NULL,
  `summary_date` DATE            NOT NULL,
  `target_kcal`  SMALLINT        NOT NULL DEFAULT 0         COMMENT '当天生效目标，来自 t_user_target',
  `intake_kcal`  DECIMAL(7,2)    NOT NULL DEFAULT 0,
  `protein_g`    DECIMAL(6,2)    NOT NULL DEFAULT 0,
  `carbs_g`      DECIMAL(6,2)    NOT NULL DEFAULT 0,
  `fat_g`        DECIMAL(6,2)    NOT NULL DEFAULT 0,
  `burned_kcal`  DECIMAL(7,2)    NOT NULL DEFAULT 0         COMMENT '预留：接入运动后启用',
  `water_ml`     SMALLINT        NOT NULL DEFAULT 0         COMMENT '预留：接入饮水后启用',
  `weight_kg`    DECIMAL(5,2)             DEFAULT NULL,
  `log_count`    SMALLINT        NOT NULL DEFAULT 0         COMMENT '记录条数，0 表示当天未记录',
  `updated_at`   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`user_id`, `summary_date`),
  KEY `idx_date` (`summary_date`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '每日营养汇总';
