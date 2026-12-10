-- PM 模块底座：用户扩展字段 + 菜单/登录日志/消息/待办
USE classroom;

ALTER TABLE `user`
  ADD COLUMN `status` TINYINT NOT NULL DEFAULT 1 COMMENT '1正常 0禁用' AFTER `role`,
  ADD COLUMN `phone` VARCHAR(20) NULL COMMENT '手机号' AFTER `status`,
  ADD COLUMN `email` VARCHAR(100) NULL COMMENT '邮箱' AFTER `phone`;

CREATE TABLE IF NOT EXISTS `menu` (
  `id`         BIGINT NOT NULL AUTO_INCREMENT,
  `name`       VARCHAR(50)  NOT NULL COMMENT '菜单名',
  `path`       VARCHAR(200) NOT NULL COMMENT '页面路径',
  `role`       VARCHAR(20)  NOT NULL DEFAULT 'all' COMMENT 'all/teacher/student',
  `sort`       INT NOT NULL DEFAULT 0 COMMENT '排序，小在前',
  `visible`    TINYINT NOT NULL DEFAULT 1 COMMENT '1显示 0隐藏',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='左侧菜单';

CREATE TABLE IF NOT EXISTS `login_log` (
  `id`         BIGINT NOT NULL AUTO_INCREMENT,
  `user_id`    BIGINT NULL COMMENT '用户id，登录失败可能为空',
  `username`   VARCHAR(50) NOT NULL COMMENT '登录账号',
  `success`    TINYINT NOT NULL DEFAULT 0 COMMENT '1成功 0失败',
  `ip`         VARCHAR(50) NULL COMMENT '来源IP',
  `login_time` DATETIME NOT NULL COMMENT '登录时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='登录日志';

CREATE TABLE IF NOT EXISTS `message` (
  `id`          BIGINT NOT NULL AUTO_INCREMENT,
  `sender_id`   BIGINT NULL COMMENT '发送人，系统消息为空',
  `receiver_id` BIGINT NOT NULL COMMENT '接收人',
  `title`       VARCHAR(100) NOT NULL COMMENT '标题',
  `content`     TEXT NOT NULL COMMENT '内容',
  `is_read`     TINYINT NOT NULL DEFAULT 0 COMMENT '1已读 0未读',
  `create_time` DATETIME NOT NULL COMMENT '发送时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='站内消息';

CREATE TABLE IF NOT EXISTS `todo` (
  `id`          BIGINT NOT NULL AUTO_INCREMENT,
  `user_id`     BIGINT NOT NULL COMMENT '所属用户',
  `title`       VARCHAR(100) NOT NULL COMMENT '标题',
  `content`     TEXT NULL COMMENT '内容',
  `deadline`    DATETIME NULL COMMENT '截止时间',
  `status`      TINYINT NOT NULL DEFAULT 0 COMMENT '0未完成 1已完成',
  `create_time` DATETIME NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='待办事项';

-- 左侧菜单种子数据
INSERT INTO `menu` (`name`, `path`, `role`, `sort`, `visible`) VALUES
('建课', '/teacher/', 'teacher', 1, 1),
('发题', '/teacher/publish.html', 'teacher', 2, 1),
('大屏', '/screen/', 'teacher', 3, 1),
('数据导出', '/report/', 'teacher', 4, 1),
('用户管理', '/admin/users.html', 'teacher', 5, 1),
('菜单管理', '/admin/menus.html', 'teacher', 6, 1),
('消息与待办', '/message.html', 'all', 7, 1),
('个人中心', '/profile.html', 'all', 8, 1),
('签到', '/student/', 'student', 1, 1),
('答题', '/student/answer.html', 'student', 2, 1);
