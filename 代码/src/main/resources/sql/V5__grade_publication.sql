USE classroom;

CREATE TABLE IF NOT EXISTS grade_publication (
  classroom_id BIGINT NOT NULL PRIMARY KEY,
  batch_id BIGINT NULL,
  start_time DATETIME NOT NULL,
  end_time DATETIME NOT NULL,
  show_score BOOLEAN NOT NULL,
  show_rank BOOLEAN NOT NULL,
  show_detail BOOLEAN NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO menu (name, path, role, sort, visible)
SELECT '成绩分析', '/report/grades.html', 'teacher', 20, 1
WHERE NOT EXISTS (SELECT 1 FROM menu WHERE path = '/report/grades.html' AND role = 'teacher');

INSERT INTO menu (name, path, role, sort, visible)
SELECT '我的公示成绩', '/student/grades.html', 'student', 20, 1
WHERE NOT EXISTS (SELECT 1 FROM menu WHERE path = '/student/grades.html' AND role = 'student');
