-- 文件管理/导入中心/报表访问的演示数据（配合 V9）
USE classroom;

INSERT INTO `file` (`id`, `classroom_id`, `uploader_id`, `name`, `path`, `size`, `type`, `downloads`, `create_time`, `visibility`, `sha256`) VALUES
(1, 1, 1, '课程说明.txt', 'demo-course-notes.txt', 133, 'text/plain', 3, '2026-12-10 12:00:00', 'classroom', NULL);

INSERT INTO `file_reference` (`id`, `file_id`, `exercise_id`, `create_time`) VALUES
(1, 1, 1, '2026-12-10 12:01:00');

INSERT INTO `import_task` (`id`, `type`, `submitter_id`, `status`, `total`, `success`, `fail`, `fail_detail`, `create_time`, `classroom_id`, `success_detail`, `elapsed_ms`) VALUES
(1, 'member', 1, 2, 12, 11, 1, '20260199,学号不存在', '2026-12-10 12:10:00', 1, '11 条导入成功', 320);

INSERT INTO `report_access` (`teacher_id`, `report_type`, `access_count`, `total_ms`, `last_time`) VALUES
(1, 'checkin', 8, 640, '2026-12-10 12:20:00'),
(1, 'answer', 6, 580, '2026-12-10 12:21:00'),
(1, 'grade', 5, 720, '2026-12-10 12:22:00'),
(1, 'classroom', 4, 410, '2026-12-10 12:23:00');