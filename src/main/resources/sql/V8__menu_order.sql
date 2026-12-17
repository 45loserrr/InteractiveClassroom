-- 左侧菜单重新排序：按“建课 → 成员 → 考勤 → 题库/作业 → 大屏/总览 → 成绩/报表 → 附件 → 消息 → 系统管理”排列
USE classroom;

DELETE FROM `menu`;

INSERT INTO `menu` (`name`, `path`, `role`, `sort`, `visible`) VALUES
('建课', '/teacher/', 'teacher', 1, 1),
('课堂成员', '/teacher/members.html', 'teacher', 2, 1),
('课堂考勤', '/teacher/attendance.html', 'teacher', 3, 1),
('发题与题库', '/teacher/publish.html', 'teacher', 4, 1),
('作业', '/teacher/homework.html', 'teacher', 5, 1),
('大屏', '/screen/', 'teacher', 6, 1),
('教学总览', '/teacher/dashboard.html', 'teacher', 7, 1),
('成绩分析', '/report/grades.html', 'teacher', 8, 1),
('数据导出', '/report/', 'teacher', 9, 1),
('导入导出', '/report/import.html', 'teacher', 10, 1),
('自定义报表', '/report/custom.html', 'teacher', 11, 1),
('竞赛组队', '/teacher/competition.html', 'teacher', 12, 1),
('心情反馈', '/teacher/mood.html', 'teacher', 13, 1),
('课件与附件', '/files.html', 'teacher', 14, 1),
('消息与待办', '/message.html', 'teacher', 15, 1),
('用户管理', '/admin/users.html', 'teacher', 16, 1),
('菜单管理', '/admin/menus.html', 'teacher', 17, 1),
('个人中心', '/profile.html', 'teacher', 18, 1),
('签到', '/student/', 'student', 1, 1),
('答题', '/student/answer.html', 'student', 2, 1),
('课堂心情', '/student/mood.html', 'student', 3, 1),
('我的成绩', '/student/grades.html', 'student', 4, 1),
('课件与附件', '/files.html', 'student', 5, 1),
('消息与待办', '/message.html', 'student', 6, 1),
('个人中心', '/profile.html', 'student', 7, 1);
