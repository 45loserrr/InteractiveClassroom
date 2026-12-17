USE classroom;

-- 在 V4 的导入任务表上保存本模块的结果，不保存原始上传文件。
ALTER TABLE import_task
  ADD COLUMN classroom_id BIGINT NULL,
  ADD COLUMN success_detail LONGTEXT NULL,
  MODIFY COLUMN fail_detail LONGTEXT NULL,
  ADD COLUMN elapsed_ms BIGINT NOT NULL DEFAULT 0;

INSERT INTO menu (name, path, role, sort, visible)
SELECT '导入导出中心', '/report/import.html', 'teacher', 21, 1
WHERE NOT EXISTS (SELECT 1 FROM menu WHERE path = '/report/import.html' AND role = 'teacher');
