-- 刘子瑜（模块10/11/22）扩展：批次答案关联 + 批改字段
-- 执行顺序：V1 → V2 → V3 → V4 → 本文件

USE classroom;

-- answer 表加：批次id、老师评分、评语、雷同标记（不重建表，不丢数据）
ALTER TABLE `answer`
  ADD COLUMN `batch_id`      BIGINT NULL COMMENT '答题批次/练习id' AFTER `id`,
  ADD COLUMN `teacher_score` INT NULL COMMENT '老师改判分（主观题）',
  ADD COLUMN `comment`       VARCHAR(300) NULL COMMENT '老师评语',
  ADD COLUMN `similar_flag`  TINYINT NOT NULL DEFAULT 0 COMMENT '雷同标记 0否1是';

-- 练习表：复用 answer_batch，用 answer_type='practice' 表示练习；加练习名和开放结束时间
ALTER TABLE `answer_batch`
  ADD COLUMN `name`     VARCHAR(100) NULL COMMENT '批次/练习名称',
  ADD COLUMN `end_time` DATETIME NULL COMMENT '开放结束时间（练习用）';
