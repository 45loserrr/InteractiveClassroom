USE classroom;

ALTER TABLE `message`
  ADD COLUMN `template_id` BIGINT NULL,
  ADD COLUMN `biz_type` VARCHAR(30) NULL DEFAULT 'system',
  ADD COLUMN `biz_name` VARCHAR(50) NULL,
  ADD COLUMN `link_type` VARCHAR(30) NULL,
  ADD COLUMN `link_id` BIGINT NULL,
  ADD COLUMN `read_time` DATETIME NULL,
  ADD INDEX `idx_message_receiver_read` (`receiver_id`, `is_read`),
  ADD INDEX `idx_message_biz_type` (`biz_type`),
  ADD INDEX `idx_message_template` (`template_id`),
  ADD INDEX `idx_message_link` (`link_type`, `link_id`);

CREATE TABLE IF NOT EXISTS `message_template` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `name` VARCHAR(100) NOT NULL,
  `biz_type` VARCHAR(30) NOT NULL,
  `title` VARCHAR(150) NOT NULL,
  `content` TEXT NOT NULL,
  `channels` VARCHAR(100) NOT NULL DEFAULT 'site',
  `quiet_start` VARCHAR(5) NULL,
  `quiet_end` VARCHAR(5) NULL,
  `status` TINYINT NOT NULL DEFAULT 1,
  `creator_id` BIGINT NULL,
  `create_time` DATETIME NOT NULL,
  `update_time` DATETIME NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_message_template_biz` (`biz_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `notice` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `title` VARCHAR(200) NOT NULL,
  `content` TEXT NOT NULL,
  `audience` VARCHAR(20) NOT NULL DEFAULT 'all',
  `pinned` TINYINT NOT NULL DEFAULT 0,
  `status` TINYINT NOT NULL DEFAULT 0,
  `publish_time` DATETIME NULL,
  `expire_time` DATETIME NULL,
  `creator_id` BIGINT NULL,
  `create_time` DATETIME NOT NULL,
  `update_time` DATETIME NOT NULL,
  `view_count` INT NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_notice_status_audience` (`status`, `audience`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

SET @template_seed = (SELECT COUNT(*) = 0 FROM `message_template`);
SET @notice_seed = (SELECT COUNT(*) = 0 FROM `notice`);
SET @seed_teacher_id = (SELECT `id` FROM `user` WHERE `username` = 'teacher' LIMIT 1);

INSERT INTO `message_template` (`name`, `biz_type`, `title`, `content`, `channels`, `quiet_start`, `quiet_end`, `status`, `creator_id`, `create_time`, `update_time`)
SELECT s.`name`, s.`biz_type`, s.`title`, s.`content`, 'site', s.`quiet_start`, s.`quiet_end`, 1, @seed_teacher_id, NOW(), NOW()
FROM (
  SELECT '作业截止提醒' AS `name`, 'homework' AS `biz_type`, '【作业提醒】{bizName}即将截止' AS `title`, '{receiverName}同学，{bizName}即将截止，请及时完成并提交。' AS `content`, '22:00' AS `quiet_start`, '07:00' AS `quiet_end`
  UNION ALL SELECT '成绩公示通知', 'grade', '【成绩公示】{bizName}已发布', '{receiverName}同学，{bizName}已公示，请登录查看。', '22:00', '07:00'
  UNION ALL SELECT '课堂通知', 'notice', '【课堂通知】{bizName}', '{receiverName}同学，{bizName}', NULL, NULL
  UNION ALL SELECT '待办到期提醒', 'todo', '【待办提醒】{bizName}即将到期', '{receiverName}，{bizName}即将到期，请及时处理。', '22:00', '07:00'
) s
WHERE @template_seed = 1;

INSERT INTO `notice` (`title`, `content`, `audience`, `pinned`, `status`, `publish_time`, `expire_time`, `creator_id`, `create_time`, `update_time`, `view_count`)
SELECT '期末考试周课堂安排', '各位同学：期末考试周即将到来，请留意各课程课堂通知与作业截止时间，按时完成随堂练习和作业提交。', 'all', 1, 1, DATE_SUB(NOW(), INTERVAL 1 DAY), DATE_ADD(NOW(), INTERVAL 30 DAY), @seed_teacher_id, DATE_SUB(NOW(), INTERVAL 1 DAY), DATE_SUB(NOW(), INTERVAL 1 DAY), 0
WHERE @notice_seed = 1;

INSERT INTO `notice` (`title`, `content`, `audience`, `pinned`, `status`, `publish_time`, `expire_time`, `creator_id`, `create_time`, `update_time`, `view_count`)
SELECT '本周随堂测成绩已公示', '本周随堂测成绩已经公示，请同学们登录系统查看成绩与答题详情，如有疑问请及时联系任课老师。', 'student', 0, 1, DATE_SUB(NOW(), INTERVAL 2 HOUR), DATE_ADD(NOW(), INTERVAL 14 DAY), @seed_teacher_id, DATE_SUB(NOW(), INTERVAL 2 HOUR), DATE_SUB(NOW(), INTERVAL 2 HOUR), 0
WHERE @notice_seed = 1;

INSERT INTO `notice` (`title`, `content`, `audience`, `pinned`, `status`, `publish_time`, `expire_time`, `creator_id`, `create_time`, `update_time`, `view_count`)
SELECT '下学期课程预习安排', '请各位老师提前准备下学期课程预习资料与课堂活动安排，具体内容将在教研会议后公布。', 'teacher', 0, 0, NULL, DATE_ADD(NOW(), INTERVAL 45 DAY), @seed_teacher_id, NOW(), NOW(), 0
WHERE @notice_seed = 1;
