-- 先选择已执行 V6 的项目库。扩展 V4 已有的文件表。
ALTER TABLE `file`
  ADD COLUMN visibility VARCHAR(20) NOT NULL DEFAULT 'private' COMMENT 'private/classroom',
  ADD COLUMN sha256 CHAR(64) NULL COMMENT '内容 SHA-256',
  ADD KEY idx_file_uploader_hash (uploader_id, sha256);

CREATE TABLE IF NOT EXISTS file_reference (
  id BIGINT NOT NULL AUTO_INCREMENT,
  file_id BIGINT NOT NULL,
  exercise_id BIGINT NOT NULL,
  create_time DATETIME NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_file_exercise (file_id, exercise_id),
  KEY idx_file_ref_exercise (exercise_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO menu (name, path, role, sort, visible)
SELECT '课件与附件', '/files.html', 'all', 12, 1
WHERE NOT EXISTS (SELECT 1 FROM menu WHERE path = '/files.html' AND role = 'all');
