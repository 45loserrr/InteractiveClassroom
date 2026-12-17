-- 先选择已执行 V5 的项目库。已有 checkin 保持课堂级，批次明细另存。
CREATE TABLE IF NOT EXISTS attendance_record (
  id BIGINT NOT NULL AUTO_INCREMENT,
  batch_id BIGINT NOT NULL,
  member_id BIGINT NOT NULL COMMENT '名单快照标识，移出成员后保留',
  student_id BIGINT NULL COMMENT '已绑定的平台账号',
  student_no VARCHAR(50) NULL,
  student_name VARCHAR(50) NOT NULL,
  status VARCHAR(20) NOT NULL COMMENT 'present/late/excused/absent',
  source VARCHAR(20) NOT NULL COMMENT 'roster/code/manual',
  sign_time DATETIME NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_attendance_batch_member (batch_id, member_id),
  UNIQUE KEY uq_attendance_batch_student (batch_id, student_id),
  KEY idx_attendance_student (student_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

ALTER TABLE attendance_batch
  MODIFY COLUMN status TINYINT NOT NULL DEFAULT 1 COMMENT '1进行中 0已结束 2作废';

INSERT INTO menu (name, path, role, sort, visible)
SELECT '课堂考勤', '/teacher/attendance.html', 'teacher', 11, 1
WHERE NOT EXISTS (SELECT 1 FROM menu WHERE path = '/teacher/attendance.html' AND role = 'teacher');
