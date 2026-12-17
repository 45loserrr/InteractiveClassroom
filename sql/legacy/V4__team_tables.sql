-- 组员模块的公共表：PM 提前建好，组员直接使用。
-- 执行顺序：V1__init.sql → V2__add_analysis.sql → V3__pm_base.sql → 本文件。
USE classroom;

-- 模块 3 课堂成员（于文博）
CREATE TABLE IF NOT EXISTS `classroom_member` (
  `id`           BIGINT NOT NULL AUTO_INCREMENT,
  `classroom_id` BIGINT NOT NULL COMMENT '课堂id',
  `user_id`      BIGINT NOT NULL COMMENT '用户id',
  `student_no`   VARCHAR(50) NULL COMMENT '学号',
  `role`         VARCHAR(20) NOT NULL DEFAULT 'student' COMMENT 'student/assistant/audit',
  `source`       VARCHAR(20) NOT NULL DEFAULT 'manual' COMMENT 'manual/code/import',
  `join_time`    DATETIME NOT NULL COMMENT '加入时间',
  PRIMARY KEY (`id`),
  KEY `idx_member_classroom` (`classroom_id`),
  KEY `idx_member_user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='课堂成员';

-- 模块 7 考勤批次（于文博）
CREATE TABLE IF NOT EXISTS `attendance_batch` (
  `id`           BIGINT NOT NULL AUTO_INCREMENT,
  `classroom_id` BIGINT NOT NULL COMMENT '课堂id',
  `lesson_no`    VARCHAR(50) NULL COMMENT '节次',
  `sign_date`    DATE NULL COMMENT '签到日期',
  `sign_type`    VARCHAR(20) NOT NULL DEFAULT 'code' COMMENT 'code/manual',
  `qr_expire`    DATETIME NULL COMMENT '口令/二维码过期时间',
  `status`       TINYINT NOT NULL DEFAULT 1 COMMENT '1进行中 0已结束',
  PRIMARY KEY (`id`),
  KEY `idx_batch_classroom` (`classroom_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='考勤批次';

-- 模块 10 答题批次（刘子瑜）
CREATE TABLE IF NOT EXISTS `answer_batch` (
  `id`           BIGINT NOT NULL AUTO_INCREMENT,
  `classroom_id` BIGINT NOT NULL COMMENT '课堂id',
  `answer_type`  VARCHAR(20) NOT NULL DEFAULT 'single' COMMENT 'single/multi',
  `start_time`   DATETIME NOT NULL COMMENT '开始时间',
  `duration`     INT NOT NULL DEFAULT 0 COMMENT '限时秒数，0不限',
  `scope_json`   TEXT NULL COMMENT '参与范围（简化）',
  `status`       TINYINT NOT NULL DEFAULT 0 COMMENT '0未开始 1进行中 2已结束 3作废',
  PRIMARY KEY (`id`),
  KEY `idx_abatch_classroom` (`classroom_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='课堂答题批次';

-- 模块 10 批次里的题目（刘子瑜）
CREATE TABLE IF NOT EXISTS `answer_item` (
  `id`          BIGINT NOT NULL AUTO_INCREMENT,
  `batch_id`    BIGINT NOT NULL COMMENT '批次id',
  `exercise_id` BIGINT NOT NULL COMMENT '题目id',
  `score`       INT NOT NULL DEFAULT 5 COMMENT '分值',
  `sort`        INT NOT NULL DEFAULT 0 COMMENT '顺序',
  PRIMARY KEY (`id`),
  KEY `idx_item_batch` (`batch_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='答题批次题目';

-- 模块 9 心情反馈（张宇轩）
CREATE TABLE IF NOT EXISTS `mood_batch` (
  `id`           BIGINT NOT NULL AUTO_INCREMENT,
  `classroom_id` BIGINT NOT NULL COMMENT '课堂id',
  `start_time`   DATETIME NOT NULL COMMENT '开始时间',
  `end_time`     DATETIME NULL COMMENT '结束时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='心情采集批次';

CREATE TABLE IF NOT EXISTS `mood` (
  `id`          BIGINT NOT NULL AUTO_INCREMENT,
  `batch_id`    BIGINT NOT NULL COMMENT '批次id',
  `mood_type`   VARCHAR(20) NOT NULL COMMENT 'happy/calm/confused/tired',
  `reason`      VARCHAR(200) NULL COMMENT '匿名理由',
  `create_time` DATETIME NOT NULL COMMENT '提交时间',
  PRIMARY KEY (`id`),
  KEY `idx_mood_batch` (`batch_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='心情反馈记录（匿名）';

-- 模块 36 附件与文件（于文博）
CREATE TABLE IF NOT EXISTS `file` (
  `id`           BIGINT NOT NULL AUTO_INCREMENT,
  `classroom_id` BIGINT NULL COMMENT '关联课堂，可为空',
  `uploader_id`  BIGINT NOT NULL COMMENT '上传人',
  `name`         VARCHAR(200) NOT NULL COMMENT '文件名',
  `path`         VARCHAR(500) NOT NULL COMMENT '磁盘路径',
  `size`         BIGINT NOT NULL DEFAULT 0 COMMENT '字节数',
  `type`         VARCHAR(50) NULL COMMENT '类型',
  `downloads`    INT NOT NULL DEFAULT 0 COMMENT '下载次数',
  `create_time`  DATETIME NOT NULL COMMENT '上传时间',
  PRIMARY KEY (`id`),
  KEY `idx_file_classroom` (`classroom_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='课件/附件文件';

-- 模块 37 导入任务（郭曦）
CREATE TABLE IF NOT EXISTS `import_task` (
  `id`          BIGINT NOT NULL AUTO_INCREMENT,
  `type`        VARCHAR(50) NOT NULL COMMENT '业务类型，如 member/attendance',
  `submitter_id` BIGINT NOT NULL COMMENT '提交人',
  `status`      TINYINT NOT NULL DEFAULT 0 COMMENT '0处理中 1成功 2部分失败',
  `total`       INT NOT NULL DEFAULT 0 COMMENT '总行数',
  `success`     INT NOT NULL DEFAULT 0 COMMENT '成功行数',
  `fail`        INT NOT NULL DEFAULT 0 COMMENT '失败行数',
  `fail_detail` TEXT NULL COMMENT '失败清单（CSV 或文本）',
  `create_time` DATETIME NOT NULL COMMENT '提交时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='导入任务';
