




USE classroom;


ALTER TABLE `mood_batch`
  ADD COLUMN `question`  VARCHAR(200) NULL COMMENT '采集问题' AFTER `classroom_id`,
  ADD COLUMN `emojis`    VARCHAR(100) NULL DEFAULT 'happy,calm,confused,tired' COMMENT '允许的表情' AFTER `question`,
  ADD COLUMN `status`    TINYINT      NOT NULL DEFAULT 1 COMMENT '1进行中 0已结束/删除' AFTER `end_time`,
  ADD COLUMN `create_by` BIGINT       NULL COMMENT '发起人 user.id' AFTER `status`;


UPDATE `mood_batch` SET `question` = '你现在的心情怎么样？'
 WHERE `question` IS NULL OR `question` = '';
UPDATE `mood_batch` SET `emojis` = 'happy,calm,confused,tired'
 WHERE `emojis` IS NULL OR `emojis` = '';


CREATE TABLE IF NOT EXISTS `comp_team` (
  `id`           BIGINT NOT NULL AUTO_INCREMENT,
  `classroom_id` BIGINT NOT NULL COMMENT '课堂 id',
  `name`         VARCHAR(50) NOT NULL COMMENT '队名',
  `member_ids`   VARCHAR(500) NULL COMMENT '队员 user.id，逗号分隔，如 2,3,4',
  `create_time`  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `remark`       VARCHAR(200) NULL COMMENT '备注',
  PRIMARY KEY (`id`),
  KEY `idx_comp_team_classroom` (`classroom_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='竞赛队伍（模块28）';


INSERT INTO `menu` (`name`, `path`, `role`, `sort`, `visible`) VALUES
('教学总览', '/teacher/dashboard.html', 'teacher', 9, 1),
('竞赛组队', '/teacher/competition.html', 'teacher', 10, 1),
('心情反馈', '/teacher/mood.html', 'teacher', 11, 1),
('课堂心情', '/student/mood.html', 'student', 3, 1);
