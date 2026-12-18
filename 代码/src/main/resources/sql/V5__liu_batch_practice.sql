


USE classroom;


ALTER TABLE `answer`
  ADD COLUMN `batch_id`      BIGINT NULL COMMENT '答题批次/练习id' AFTER `id`,
  ADD COLUMN `teacher_score` INT NULL COMMENT '老师改判分（主观题）',
  ADD COLUMN `comment`       VARCHAR(300) NULL COMMENT '老师评语',
  ADD COLUMN `similar_flag`  TINYINT NOT NULL DEFAULT 0 COMMENT '雷同标记 0否1是';


ALTER TABLE `answer_batch`
  ADD COLUMN `name`     VARCHAR(100) NULL COMMENT '批次/练习名称',
  ADD COLUMN `end_time` DATETIME NULL COMMENT '开放结束时间（练习用）';
