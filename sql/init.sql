-- =============================================================
-- AI 资讯聚合平台 DDL
-- 引擎: InnoDB  字符集: utf8mb4
-- =============================================================
CREATE DATABASE IF NOT EXISTS ai_news_db
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_unicode_ci;

USE ai_news_db;

-- -------------------------------------------------------------
-- 订阅源表
-- -------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `feed_source`
(
    `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `source_name` VARCHAR(128) NOT NULL COMMENT '订阅源名称',
    `rss_url`     VARCHAR(512) NOT NULL COMMENT 'RSS 链接',
    `category`    VARCHAR(64)  DEFAULT NULL COMMENT '分类',
    `weight`      INT          NOT NULL DEFAULT 0 COMMENT '权重(越大越优先)',
    `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_rss_url` (`rss_url`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT ='订阅源表';

-- -------------------------------------------------------------
-- 核心资讯表
-- -------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `article`
(
    `id`           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `source_id`    BIGINT       DEFAULT NULL COMMENT '订阅源ID',
    `title`        VARCHAR(512) NOT NULL COMMENT '标题',
    `original_url` VARCHAR(768) NOT NULL COMMENT '原文链接',
    `content`      LONGTEXT     COMMENT '正文',
    `content_blocks` LONGTEXT   COMMENT '结构化正文(JSON块数组), 用于站内自定义排版展示',
    `publish_time` DATETIME     DEFAULT NULL COMMENT '发布时间',
    `create_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '入库时间',
    PRIMARY KEY (`id`),
    -- 原文链接唯一索引, 配合布隆过滤器做兜底去重
    UNIQUE KEY `uk_original_url` (`original_url`),
    KEY `idx_publish_time` (`publish_time`),
    KEY `idx_source_id` (`source_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT ='核心资讯表';

-- -------------------------------------------------------------
-- 初始化几个示例订阅源
-- -------------------------------------------------------------
INSERT INTO `feed_source` (`source_name`, `rss_url`, `category`, `weight`)
VALUES ('阮一峰的网络日志', 'https://www.ruanyifeng.com/blog/atom.xml', '科技', 10),
       ('Hacker News', 'https://hnrss.org/frontpage', '科技', 8),
       ('少数派', 'https://sspai.com/feed', '数码', 6)
ON DUPLICATE KEY UPDATE `source_name` = VALUES(`source_name`);
