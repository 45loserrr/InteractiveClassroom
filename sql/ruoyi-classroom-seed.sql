-- ============================================================
-- 移动互动课堂 · 若依（RuoYi-Vue 3.9.3 / springboot3）初始化数据
-- 在已执行 ry_20261117.sql、并已存在课堂业务表（classroom 等）的库上执行。
-- 账号：teacher / 123456（教师，超级管理员）
--       stu01 ~ stu06 / 123456（学生）
-- ============================================================

SET NAMES utf8mb4;

-- 0. 关闭登录验证码，方便课程演示；其余若依配置保留
UPDATE sys_config SET config_value = 'false' WHERE config_key = 'sys.account.captchaEnabled';
UPDATE sys_config SET config_value = '0'     WHERE config_key = 'sys.account.initPasswordModify';
UPDATE sys_config SET config_value = 'false' WHERE config_key = 'sys.account.registerUser';

-- 1. 课堂部门
INSERT INTO sys_dept (dept_id, parent_id, ancestors, dept_name, order_num, leader, phone, email, status, del_flag, create_by, create_time, update_by, update_time)
VALUES (200, 100, '0,100', '移动互动课堂', 1, '王老师', '13800000000', 'teacher@demo.local', '0', '0', 'admin', NOW(), '', NULL)
ON DUPLICATE KEY UPDATE dept_name = VALUES(dept_name);

-- 2. 账号：教师 teacher 使用 user_id = 1（若依超级管理员）；
--    stu01~stu06 使用 user_id = 2~7，与业务表中的 student_id/teacher_id 保持一致
SET @pwd = '$2a$10$BItpES4AibQ89gvDLdsOVeCcW5MAoDOesnD2psmubBEfqaE75eNjO';

UPDATE sys_user SET dept_id = 200, user_name = 'teacher', nick_name = '王老师', user_type = '00',
       email = 'teacher@demo.local', phonenumber = '13800000001',
       password = @pwd, status = '0', del_flag = '0', pwd_update_date = NOW(),
       remark = '教师（超级管理员）'
WHERE user_id = 1;

UPDATE sys_user SET dept_id = 200, user_name = 'stu01', nick_name = '张三', user_type = '00',
       email = 'stu01@demo.local', phonenumber = '13800000002',
       password = @pwd, status = '0', del_flag = '0', pwd_update_date = NOW(),
       remark = '学生'
WHERE user_id = 2;

INSERT INTO sys_user (user_id, dept_id, user_name, nick_name, user_type, email, phonenumber, sex, avatar, password, status, del_flag, login_ip, login_date, pwd_update_date, create_by, create_time, update_by, update_time, remark) VALUES
(3, 200, 'stu02', '李四', '00', 'stu02@demo.local', '13800000003', '0', '', @pwd, '0', '0', '', NULL, NOW(), 'admin', NOW(), '', NULL, '学生'),
(4, 200, 'stu03', '王五', '00', 'stu03@demo.local', '13800000004', '0', '', @pwd, '0', '0', '', NULL, NOW(), 'admin', NOW(), '', NULL, '学生'),
(5, 200, 'stu04', '赵六', '00', 'stu04@demo.local', '13800000005', '0', '', @pwd, '0', '0', '', NULL, NOW(), 'admin', NOW(), '', NULL, '学生'),
(6, 200, 'stu05', '孙七', '00', 'stu05@demo.local', '13800000006', '0', '', @pwd, '0', '0', '', NULL, NOW(), 'admin', NOW(), '', NULL, '学生'),
(7, 200, 'stu06', '周八', '00', 'stu06@demo.local', '13800000007', '0', '', @pwd, '0', '0', '', NULL, NOW(), 'admin', NOW(), '', NULL, '学生')
ON DUPLICATE KEY UPDATE dept_id = VALUES(dept_id), user_name = VALUES(user_name), nick_name = VALUES(nick_name),
       password = VALUES(password), status = '0', del_flag = '0', pwd_update_date = NOW();

-- 3. 角色：保留若依 admin(1)；新增 student(100)
INSERT INTO sys_role (role_id, role_name, role_key, role_sort, data_scope, menu_check_strictly, dept_check_strictly, status, del_flag, create_by, create_time, update_by, update_time, remark)
VALUES (100, '学生', 'student', 3, '1', 1, 1, '0', '0', 'admin', NOW(), '', NULL, '移动互动课堂学生角色')
ON DUPLICATE KEY UPDATE role_name = VALUES(role_name), role_key = VALUES(role_key), status = '0', del_flag = '0';

DELETE FROM sys_user_role WHERE user_id IN (1,2,3,4,5,6,7);
INSERT INTO sys_user_role (user_id, role_id) VALUES
(1, 1),
(2, 100), (3, 100), (4, 100), (5, 100), (6, 100), (7, 100);

-- 4. 菜单：教师端（教学管理）——teacher 是超级管理员，能看到全部菜单
DELETE FROM sys_menu WHERE menu_id BETWEEN 2000 AND 2199;
INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query, route_name, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark) VALUES
(2000, '教学管理', 0, 1, 'teaching', NULL, '', '', 1, 0, 'M', '0', '0', '', 'education', 'admin', NOW(), '', NULL, '移动互动课堂教学管理'),

(2010, '建课与课堂', 2000, 1, 'classroom', 'biz/classroom/index', '', '', 1, 0, 'C', '0', '0', 'biz:classroom:access', 'build', 'admin', NOW(), '', NULL, '模块2 课堂开设与课堂列表'),
(2020, '课堂成员', 2000, 2, 'members', 'biz/member/index', '', '', 1, 0, 'C', '0', '0', 'biz:member:access', 'peoples', 'admin', NOW(), '', NULL, '模块3 课堂成员与名单导入'),
(2030, '签到考勤', 2000, 3, 'attendance', 'biz/attendance/index', '', '', 1, 0, 'C', '0', '0', 'biz:attendance:access', 'date', 'admin', NOW(), '', NULL, '模块7 签到考勤与签到墙'),
(2040, '题库管理', 2000, 4, 'exercise', 'biz/exercise/index', '', '', 1, 0, 'C', '0', '0', 'biz:exercise:access', 'edit', 'admin', NOW(), '', NULL, '模块21 题库管理'),
(2050, '作业管理', 2000, 5, 'homework', 'biz/homework/index', '', '', 1, 0, 'C', '0', '0', 'biz:homework:access', 'documentation', 'admin', NOW(), '', NULL, '模块26 作业发布与批改'),
(2060, '答题批次', 2000, 6, 'batch', 'biz/batch/index', '', '', 1, 0, 'C', '0', '0', 'biz:batch:access', 'list', 'admin', NOW(), '', NULL, '模块10 课堂答题批次与出题'),
(2070, '答卷批改', 2000, 7, 'review', 'biz/review/index', '', '', 1, 0, 'C', '0', '0', 'biz:review:access', 'clipboard', 'admin', NOW(), '', NULL, '模块11 答题监控与批改'),
(2080, '成绩分析', 2000, 8, 'grade', 'biz/grade/index', '', '', 1, 0, 'C', '0', '0', 'biz:grade:access', 'chart', 'admin', NOW(), '', NULL, '模块12 答题分析与成绩公示'),
(2090, '课堂心情', 2000, 9, 'mood', 'biz/mood/index', '', '', 1, 0, 'C', '0', '0', 'biz:mood:access', 'star', 'admin', NOW(), '', NULL, '模块9 课堂心情反馈'),
(2100, '在线练习', 2000, 10, 'practice', 'biz/practice/index', '', '', 1, 0, 'C', '0', '0', 'biz:practice:access', 'education', 'admin', NOW(), '', NULL, '模块22 在线练习'),
(2110, '竞赛组队', 2000, 11, 'competition', 'biz/competition/index', '', '', 1, 0, 'C', '0', '0', 'biz:screen:access', 'people', 'admin', NOW(), '', NULL, '模块28 学科竞赛与大屏-组队'),
(2120, '课堂大屏', 2000, 12, 'screen', 'biz/screen/index', '', '', 1, 0, 'C', '0', '0', 'biz:screen:access', 'dashboard', 'admin', NOW(), '', NULL, '模块28 学科竞赛与大屏-大屏'),
(2130, '教学总览', 2000, 13, 'dashboard', 'biz/dashboard/index', '', '', 1, 0, 'C', '0', '0', 'biz:dashboard:access', 'chart', 'admin', NOW(), '', NULL, '模块30 教学数据总览与学情分析'),
(2140, '课件与附件', 2000, 14, 'files', 'biz/file/index', '', '', 1, 0, 'C', '0', '0', 'biz:file:access', 'upload', 'admin', NOW(), '', NULL, '模块36 附件与文件存储'),
(2150, '消息与待办', 2000, 15, 'messages', 'biz/message/index', '', '', 1, 0, 'C', '0', '0', 'biz:message:access', 'message', 'admin', NOW(), '', NULL, '模块35 消息通知与待办中心'),
(2160, '数据导出', 2000, 16, 'report', 'biz/report/index', '', '', 1, 0, 'C', '0', '0', 'biz:report:access', 'download', 'admin', NOW(), '', NULL, '数据导出与报表筛选'),
(2170, '导入导出', 2000, 17, 'import', 'biz/import/index', '', '', 1, 0, 'C', '0', '0', 'biz:import:access', 'excel', 'admin', NOW(), '', NULL, '模块37 导入导出中心'),
(2180, '自定义报表', 2000, 18, 'customreport', 'biz/customreport/index', '', '', 1, 0, 'C', '0', '0', 'biz:report:access', 'table', 'admin', NOW(), '', NULL, '模块38 自定义报表与查询');

-- 5. 菜单：学生端（学习中心）——只分配给 student 角色
DELETE FROM sys_menu WHERE menu_id BETWEEN 3000 AND 3199;
INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query, route_name, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark) VALUES
(3000, '学习中心', 0, 0, 'study', NULL, '', '', 1, 0, 'M', '0', '0', '', 'education', 'admin', NOW(), '', NULL, '移动互动课堂学生学习中心'),
(3010, '课堂签到', 3000, 1, 'checkin', 'biz/student/checkin', '', '', 1, 0, 'C', '0', '0', 'biz:checkin:access', 'checkbox', 'admin', NOW(), '', NULL, '学生签到与入课'),
(3020, '在线答题', 3000, 2, 'answer', 'biz/student/answer', '', '', 1, 0, 'C', '0', '0', 'biz:answer:access', 'edit', 'admin', NOW(), '', NULL, '学生课堂答题、我的记录、错题本'),
(3030, '在线练习', 3000, 3, 'practice', 'biz/student/practice', '', '', 1, 0, 'C', '0', '0', 'biz:practice:access', 'education', 'admin', NOW(), '', NULL, '学生在线练习'),
(3040, '课堂心情', 3000, 4, 'mood', 'biz/student/mood', '', '', 1, 0, 'C', '0', '0', 'biz:mood:access', 'star', 'admin', NOW(), '', NULL, '学生课堂心情提交'),
(3050, '我的成绩', 3000, 5, 'grades', 'biz/student/grades', '', '', 1, 0, 'C', '0', '0', 'biz:grade:access', 'chart', 'admin', NOW(), '', NULL, '学生查看公示成绩'),
(3060, '课件与附件', 3000, 6, 'files', 'biz/student/files', '', '', 1, 0, 'C', '0', '0', 'biz:file:access', 'upload', 'admin', NOW(), '', NULL, '学生查看/下载课件'),
(3070, '消息与待办', 3000, 7, 'messages', 'biz/student/message', '', '', 1, 0, 'C', '0', '0', 'biz:message:access', 'message', 'admin', NOW(), '', NULL, '学生消息与待办'),
-- 学生端接口所需的额外权限（不出现在菜单中）
(3101, '成员加入权限', 3000, 90, '', NULL, '', '', 1, 0, 'F', '0', '0', 'biz:member:access', '#', 'admin', NOW(), '', NULL, ''),
(3102, '题库查看权限', 3000, 91, '', NULL, '', '', 1, 0, 'F', '0', '0', 'biz:exercise:access', '#', 'admin', NOW(), '', NULL, ''),
(3103, '待办访问权限', 3000, 92, '', NULL, '', '', 1, 0, 'F', '0', '0', 'biz:todo:access', '#', 'admin', NOW(), '', NULL, '');

DELETE FROM sys_role_menu WHERE role_id = 100;
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 100, menu_id FROM sys_menu WHERE menu_id BETWEEN 3000 AND 3199;

-- 6. 兼容旧业务 SQL：旧代码里 JOIN `user`，现在 user 是 sys_user 的只读兼容视图
--    旧表 user 不再使用；先删除旧表（若存在）再建视图。
DROP TABLE IF EXISTS `user`;
DROP VIEW IF EXISTS `user`;
CREATE VIEW `user` AS
SELECT u.user_id AS id,
       u.user_name AS username,
       u.password AS password,
       CASE WHEN EXISTS (
           SELECT 1 FROM sys_user_role ur JOIN sys_role r ON r.role_id = ur.role_id
           WHERE ur.user_id = u.user_id AND r.role_key = 'student'
       ) THEN 'student' ELSE 'teacher' END AS role,
       CASE WHEN u.status = '0' THEN 1 ELSE 0 END AS status,
       u.nick_name AS real_name
FROM sys_user u
WHERE u.del_flag = '0';

-- 7. 兼容旧登录日志表（若依登录日志在 sys_logininfor，旧表保留结构即可）
--    旧 menu / login_log 表不再被新页面使用，可保留用于历史数据对照。
