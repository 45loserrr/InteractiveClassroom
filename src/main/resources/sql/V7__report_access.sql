USE classroom;

CREATE TABLE IF NOT EXISTS report_access (
  teacher_id BIGINT NOT NULL,
  report_type VARCHAR(20) NOT NULL,
  access_count BIGINT NOT NULL DEFAULT 0,
  total_ms BIGINT NOT NULL DEFAULT 0,
  last_time DATETIME NOT NULL,
  PRIMARY KEY (teacher_id, report_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO menu (name, path, role, sort, visible)
SELECT '自定义报表', '/report/custom.html', 'teacher', 22, 1
WHERE NOT EXISTS (SELECT 1 FROM menu WHERE path = '/report/custom.html' AND role = 'teacher');
