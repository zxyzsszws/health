-- =============================================================
-- 海屋筹 数据库初始化 v1.5：建库与会话设置
-- 依据: 数据库设计v1.5.md §1.1 / §7.1
-- 目标: MySQL 8.0.16+（CHECK 约束自 8.0.16 起才真正生效）
-- 说明: 本目录脚本按文件名字典序执行（docker-entrypoint-initdb.d 语义），
--       只保证"从零到一"，不含任何 ALTER TABLE，存量环境变更走 Flyway。
--       v1.5 共 30 张表；完整形态（70 表）见 mysql/v2/，升级路径见 v1.5 文档 §9。
-- =============================================================

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;   -- 允许按模块顺序建表，最后一句恢复

CREATE DATABASE IF NOT EXISTS haiwu_user
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_0900_ai_ci;

CREATE DATABASE IF NOT EXISTS haiwu_shop
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_0900_ai_ci;

CREATE DATABASE IF NOT EXISTS haiwu_health
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_0900_ai_ci;

CREATE DATABASE IF NOT EXISTS haiwu_community
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_0900_ai_ci;

CREATE DATABASE IF NOT EXISTS haiwu_ai
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_0900_ai_ci;

-- 拆库上线时（user/health/ai/community/shop 各一库），把 01~05 的 USE 改为目标库，
-- 并删除脚本内跨模块物理外键（脚本中均以 "-- FK(跨模块)" 标注）。
