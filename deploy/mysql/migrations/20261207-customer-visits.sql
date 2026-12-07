-- 客户浏览记录的分页索引；仅增量添加索引，不清空或重建现有数据。
-- 对尚未包含此索引的已有数据库执行一次；全新数据库直接使用 schema.sql。
ALTER TABLE operation_log
  ADD INDEX ix_log_customer_visit (actor_id, action, occurred_at, id);
