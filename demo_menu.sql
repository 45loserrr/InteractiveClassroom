USE classroom;
DELETE FROM menu WHERE path IN ('/student/batch.html', '/student/practice.html');
INSERT INTO menu (name, path, role, sort, visible) VALUES
('答题批次', '/student/batch.html', 'teacher', 5, 1),
('在线练习', '/student/practice.html', 'student', 2, 1);
