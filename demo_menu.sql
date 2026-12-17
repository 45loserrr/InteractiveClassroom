USE classroom;
-- 学生端已迁移到微信小程序（新目录：D:\移动互动课堂\小程序）；网页端只保留教师端菜单。
DELETE FROM menu WHERE role = 'student';
DELETE FROM menu WHERE path IN ('/student/batch.html', '/student/practice.html');
INSERT INTO menu (name, path, role, sort, visible) VALUES
('答题批次', '/student/batch.html', 'teacher', 5, 1);
