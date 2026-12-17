-- ============================================================
-- 网页端 / 微信小程序 功能拆分
-- 网页端（RuoYi-Vue3）只保留教师 / 管理员菜单；学生端功能迁到微信小程序。
-- 学生角色不再分配网页菜单，只保留小程序接口所需的隐藏按钮权限。
-- 在 ruoyi-classroom-seed.sql 之后执行。
-- ============================================================
SET NAMES utf8mb4;

-- 1. 删除学生端网页菜单（3000~3199），教师/管理员在网页端不会再看到“学习中心”
DELETE FROM sys_role_menu WHERE menu_id BETWEEN 3000 AND 3199;
DELETE FROM sys_menu WHERE menu_id BETWEEN 3000 AND 3199;

-- 2. 只保留学生角色访问小程序接口所需的权限（menu_type=F 不出现在网页菜单/路由中）
INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query, route_name, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark) VALUES
(3101, '小程序-签到', 0, 1, '', NULL, '', '', 1, 0, 'F', '0', '0', 'biz:checkin:access', '#', 'admin', NOW(), '', NULL, '微信小程序学生接口权限'),
(3102, '小程序-课堂答题', 0, 2, '', NULL, '', '', 1, 0, 'F', '0', '0', 'biz:answer:access', '#', 'admin', NOW(), '', NULL, '微信小程序学生接口权限'),
(3103, '小程序-题库查看', 0, 3, '', NULL, '', '', 1, 0, 'F', '0', '0', 'biz:exercise:access', '#', 'admin', NOW(), '', NULL, '微信小程序学生接口权限'),
(3104, '小程序-在线练习', 0, 4, '', NULL, '', '', 1, 0, 'F', '0', '0', 'biz:practice:access', '#', 'admin', NOW(), '', NULL, '微信小程序学生接口权限'),
(3105, '小程序-作业提交', 0, 5, '', NULL, '', '', 1, 0, 'F', '0', '0', 'biz:homework:access', '#', 'admin', NOW(), '', NULL, '微信小程序学生接口权限'),
(3106, '小程序-我的成绩', 0, 6, '', NULL, '', '', 1, 0, 'F', '0', '0', 'biz:grade:access', '#', 'admin', NOW(), '', NULL, '微信小程序学生接口权限'),
(3107, '小程序-课堂心情', 0, 7, '', NULL, '', '', 1, 0, 'F', '0', '0', 'biz:mood:access', '#', 'admin', NOW(), '', NULL, '微信小程序学生接口权限'),
(3108, '小程序-课件附件', 0, 8, '', NULL, '', '', 1, 0, 'F', '0', '0', 'biz:file:access', '#', 'admin', NOW(), '', NULL, '微信小程序学生接口权限'),
(3109, '小程序-消息', 0, 9, '', NULL, '', '', 1, 0, 'F', '0', '0', 'biz:message:access', '#', 'admin', NOW(), '', NULL, '微信小程序学生接口权限'),
(3110, '小程序-待办', 0, 10, '', NULL, '', '', 1, 0, 'F', '0', '0', 'biz:todo:access', '#', 'admin', NOW(), '', NULL, '微信小程序学生接口权限'),
(3111, '小程序-成员加入', 0, 11, '', NULL, '', '', 1, 0, 'F', '0', '0', 'biz:member:access', '#', 'admin', NOW(), '', NULL, '微信小程序学生接口权限')
ON DUPLICATE KEY UPDATE menu_name = VALUES(menu_name), perms = VALUES(perms), menu_type = 'F', status = '0';

DELETE FROM sys_role_menu WHERE role_id = 100;
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 100, menu_id FROM sys_menu WHERE menu_id BETWEEN 3101 AND 3111;

-- 说明：教师 teacher 是用户 1（若依超级管理员），网页端可见教学管理与系统管理；学生账号登录网页端不显示菜单，
-- 学生登录后走微信小程序（同一套 /login、/getInfo 与 /biz/** 接口）。
