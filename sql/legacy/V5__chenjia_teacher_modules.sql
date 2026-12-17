-- ============================================================
-- 陈嘉（M2）负责的三个模块：模块 2 课堂开设与列表、模块 21 题库管理、模块 26 作业发布与批改
-- 执行顺序：V1__init.sql → V2__add_analysis.sql → V3__pm_base.sql → V4__team_tables.sql → 本文件
-- 注意：ALTER TABLE 的 ADD COLUMN 不是幂等的，本文件只执行一次
-- ============================================================
USE classroom;

-- 模块 2：课堂补状态、起止时间、学期、入课方式
ALTER TABLE `classroom`
  ADD COLUMN `status`     TINYINT     NOT NULL DEFAULT 1    COMMENT '1进行中 0已结课' AFTER `teacher_id`,
  ADD COLUMN `start_date` DATE        NULL                  COMMENT '开课日期' AFTER `status`,
  ADD COLUMN `end_date`   DATE        NULL                  COMMENT '结课日期' AFTER `start_date`,
  ADD COLUMN `term`       VARCHAR(50) NULL                  COMMENT '学期，例如 2026秋' AFTER `end_date`,
  ADD COLUMN `join_mode`  VARCHAR(20) NOT NULL DEFAULT 'code' COMMENT 'code 口令入课 / free 自由加入' AFTER `term`;

-- 模块 21：题库补题型、难度、知识点（analysis 解析字段 V1 已有）
ALTER TABLE `exercise`
  ADD COLUMN `type`       VARCHAR(20)  NOT NULL DEFAULT 'single' COMMENT 'single 单选 / judge 判断题' AFTER `answer`,
  ADD COLUMN `difficulty` VARCHAR(20)  NOT NULL DEFAULT 'normal' COMMENT 'easy / normal / hard' AFTER `type`,
  ADD COLUMN `knowledge`  VARCHAR(100) NULL                  COMMENT '知识点' AFTER `difficulty`;

-- 模块 26：作业（作业 = 题目 + 截止时间 + 满分 + 附件要求）
CREATE TABLE IF NOT EXISTS `homework` (
  `id`           BIGINT       NOT NULL AUTO_INCREMENT,
  `classroom_id` BIGINT       NOT NULL COMMENT '课堂id',
  `exercise_id`  BIGINT       NOT NULL COMMENT '题目id，复用 exercise',
  `title`        VARCHAR(200) NOT NULL COMMENT '作业标题',
  `deadline`     DATETIME     NOT NULL COMMENT '截止时间',
  `full_score`   INT          NOT NULL DEFAULT 10 COMMENT '满分',
  `attach_note`  VARCHAR(500) NULL COMMENT '附件要求（只做说明，不做文件上传）',
  `status`       TINYINT      NOT NULL DEFAULT 1 COMMENT '1进行中 2已关闭（已提交的作业只关闭不删除）',
  `create_time`  DATETIME     NOT NULL COMMENT '发布时间',
  PRIMARY KEY (`id`),
  KEY `idx_hw_classroom` (`classroom_id`),
  KEY `idx_hw_deadline` (`deadline`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='作业发布';

-- 作业提交与批改：得分、评语、是否迟交、批改状态
CREATE TABLE IF NOT EXISTS `homework_submit` (
  `id`            BIGINT       NOT NULL AUTO_INCREMENT,
  `homework_id`   BIGINT       NOT NULL COMMENT '作业id',
  `student_id`    BIGINT       NOT NULL COMMENT '学生 user.id',
  `choose_option` VARCHAR(10)  NOT NULL COMMENT '提交的答案',
  `score`         INT          NULL COMMENT '得分，未批改时为空',
  `comment`       VARCHAR(500) NULL COMMENT '老师评语',
  `submit_time`   DATETIME     NOT NULL COMMENT '提交时间',
  `late`          TINYINT      NOT NULL DEFAULT 0 COMMENT '1迟交 0按时',
  `status`        TINYINT      NOT NULL DEFAULT 0 COMMENT '0待批改 1已批改 2已打回重做',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_hw_student` (`homework_id`, `student_id`),
  KEY `idx_sub_homework` (`homework_id`),
  KEY `idx_sub_student` (`student_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='作业提交与批改';

-- 新页面进左侧菜单（也可以在“菜单管理”页面里改排序或隐藏）
INSERT INTO `menu` (`name`, `path`, `role`, `sort`, `visible`) VALUES
('作业', '/teacher/homework.html', 'teacher', 3, 1);
