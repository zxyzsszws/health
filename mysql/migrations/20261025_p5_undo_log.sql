-- P5：Seata AT 模式在每个业务库各建一张 undo_log（后端完整路线 §4 P5）。
-- 这是基础设施表，不属于 v1.5 的 29 张业务表，不改变任何业务列的定义。
-- 表名与列名必须与 Seata 2.0.0 的 io.seata.rm.datasource.undo 约定一致，不能改。
--
-- 非破坏性增量：只用 CREATE TABLE IF NOT EXISTS，不改任何既有表。

CREATE TABLE IF NOT EXISTS haiwu_user.undo_log (
    branch_id BIGINT NOT NULL COMMENT '分支事务 id',
    xid VARCHAR(128) NOT NULL COMMENT '全局事务 id',
    context VARCHAR(128) NOT NULL COMMENT 'undo_log 序列化上下文',
    rollback_info LONGBLOB NOT NULL COMMENT '回滚快照，由 Seata 序列化后写入',
    log_status INT NOT NULL COMMENT '0 正常，1 防悬挂（二阶段补偿挂起）',
    log_created DATETIME(6) NOT NULL COMMENT '写入时间',
    log_modified DATETIME(6) NOT NULL COMMENT '最后修改时间',
    UNIQUE KEY ux_undo_log (xid, branch_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Seata AT 回滚日志';

CREATE TABLE IF NOT EXISTS haiwu_shop.undo_log LIKE haiwu_user.undo_log;
CREATE TABLE IF NOT EXISTS haiwu_health.undo_log LIKE haiwu_user.undo_log;
CREATE TABLE IF NOT EXISTS haiwu_ai.undo_log LIKE haiwu_user.undo_log;
CREATE TABLE IF NOT EXISTS haiwu_community.undo_log LIKE haiwu_user.undo_log;
