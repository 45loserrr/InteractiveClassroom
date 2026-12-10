-- 演示数据：3 个课堂、6 个学生、题目/签到/答题/作业/练习/批次/心情/消息/待办
USE classroom;

DELETE FROM answer;
DELETE FROM answer_item;
DELETE FROM answer_batch;
DELETE FROM homework_submit;
DELETE FROM homework;
DELETE FROM checkin;
DELETE FROM attendance_record;
DELETE FROM attendance_batch;
DELETE FROM mood;
DELETE FROM mood_batch;
DELETE FROM comp_team;
DELETE FROM grade_publication;
DELETE FROM report_access;
DELETE FROM import_task;
DELETE FROM exercise;
DELETE FROM classroom_member;
DELETE FROM file_reference;
DELETE FROM file;
DELETE FROM message;
DELETE FROM todo;
DELETE FROM classroom;

INSERT INTO `user` (`id`, `username`, `password`, `role`, `status`, `phone`, `email`, `real_name`) VALUES
(5, 'stu04', '123456', 'student', 1, '13800000004', 'stu04@example.com', '赵六'),
(6, 'stu05', '123456', 'student', 1, '13800000005', 'stu05@example.com', '孙七'),
(7, 'stu06', '123456', 'student', 1, '13800000006', 'stu06@example.com', '周八')
ON DUPLICATE KEY UPDATE real_name = VALUES(real_name), role = 'student', status = 1;

INSERT INTO `classroom` (`id`, `code`, `name`, `teacher_id`, `status`, `start_date`, `end_date`, `term`, `join_mode`) VALUES
(1, 'DEMO01', '软件工程', 1, 1, '2026-09-01', '2027-01-10', '2026秋', 'code'),
(2, 'DS2026', '数据结构', 1, 1, '2026-09-01', '2027-01-10', '2026秋', 'free'),
(3, 'DB2026', '数据库原理', 1, 1, '2026-09-01', '2027-01-10', '2026秋', 'code');

INSERT INTO `classroom_member` (`id`, `classroom_id`, `user_id`, `student_no`, `role`, `source`, `join_time`, `roster_name`, `expected_username`) VALUES
(1, 1, 2, '20260101', 'student', 'roster', '2026-09-02 08:30:00', '张三', 'stu01'),
(2, 1, 3, '20260102', 'student', 'roster', '2026-09-02 08:31:00', '李四', 'stu02'),
(3, 1, 4, '20260103', 'student', 'roster', '2026-09-02 08:32:00', '王五', 'stu03'),
(4, 1, 5, '20260104', 'student', 'roster', '2026-09-02 08:33:00', '赵六', 'stu04'),
(5, 1, 6, '20260105', 'student', 'roster', '2026-09-02 08:34:00', '孙七', 'stu05'),
(6, 1, 7, '20260106', 'student', 'roster', '2026-09-02 08:35:00', '周八', 'stu06'),
(7, 2, 2, '20260201', 'student', 'roster', '2026-09-03 09:00:00', '张三', 'stu01'),
(8, 2, 3, '20260202', 'student', 'roster', '2026-09-03 09:01:00', '李四', 'stu02'),
(9, 2, 5, '20260204', 'student', 'roster', '2026-09-03 09:03:00', '赵六', 'stu04'),
(10, 2, 6, '20260205', 'student', 'roster', '2026-09-03 09:04:00', '孙七', 'stu05'),
(11, 3, 4, '20260303', 'student', 'roster', '2026-09-04 10:00:00', '王五', 'stu03'),
(12, 3, 7, '20260306', 'student', 'roster', '2026-09-04 10:01:00', '周八', 'stu06');

INSERT INTO `exercise` (`id`, `classroom_id`, `title`, `options`, `answer`, `analysis`, `type`, `difficulty`, `knowledge`) VALUES
(1, 1, 'HTTP 协议默认端口是？', 'A.80|B.443|C.8080|D.3306', 'A', 'HTTP 默认使用 80 端口，HTTPS 默认 443，8080 常用于开发/代理，3306 是 MySQL。', 'single', 'easy', '网络基础'),
(2, 1, '软件需求规格说明书（SRS）的主要作用是？', 'A.描述软件要做什么|B.给出数据库表结构|C.安排开发人员排班|D.记录测试用例执行结果', 'A', 'SRS 描述系统要做什么，是开发、测试和验收的共同依据。', 'single', 'normal', '需求分析'),
(3, 1, '下列哪一项属于非功能需求？', 'A.页面响应时间不超过 2 秒|B.学生可以提交作业|C.老师可以发布题目|D.管理员可以导入名单', 'A', '性能、安全、可用性属于非功能需求；能做什么属于功能需求。', 'single', 'hard', '需求分类'),
(4, 1, '需求变更不需要评审，改完直接开发即可。', 'A.正确|B.错误|C.看情况|D.只通知开发', 'B', '需求变更必须评审并留变更记录，否则范围会失控。', 'single', 'normal', '需求管理'),
(5, 1, '用例图主要从谁的视角描述系统功能？', 'A.数据库管理员|B.用户/参与者|C.测试人员|D.运维人员', 'B', '用例图描述参与者与用例之间的关系，属于功能需求视图。', 'single', 'normal', 'UML'),
(6, 2, '栈的存取特点是？', 'A.先进先出|B.后进先出|C.随机存取|D.按优先级', 'B', '栈是 LIFO，队列是 FIFO。', 'single', 'easy', '线性表'),
(7, 2, '二叉树中序遍历的顺序是？', 'A.根左右|B.左根右|C.左右根|D.右根左', 'B', '中序：左子树 → 根 → 右子树。', 'single', 'normal', '树'),
(8, 2, '快速排序的平均时间复杂度是？', 'A.O(n)|B.O(n log n)|C.O(n²)|D.O(log n)', 'B', '快排平均 O(n log n)，最坏 O(n²)。', 'single', 'normal', '排序'),
(9, 3, '关系数据库中主键的作用是？', 'A.唯一标识一行|B.加快所有查询|C.自动排序|D.保存图片', 'A', '主键唯一标识一行记录。', 'single', 'easy', '关系模型'),
(10, 3, '查询学生表全部字段的 SQL 是？', 'A.SELECT * FROM student|B.DELETE FROM student|C.UPDATE student|D.INSERT INTO student', 'A', 'SELECT * 查询全部字段。', 'single', 'easy', 'SQL');

INSERT INTO `checkin` (`id`, `classroom_id`, `student_id`, `create_time`) VALUES
(1, 1, 2, '2026-12-10 09:00:00'),
(2, 1, 3, '2026-12-10 09:00:20'),
(3, 1, 4, '2026-12-10 09:01:10'),
(4, 1, 5, '2026-12-10 09:02:00'),
(5, 1, 6, '2026-12-10 09:03:00'),
(6, 1, 7, '2026-12-10 09:04:00'),
(7, 2, 2, '2026-12-09 14:00:00'),
(8, 2, 3, '2026-12-09 14:01:00'),
(9, 2, 5, '2026-12-09 14:02:00'),
(10, 2, 6, '2026-12-09 14:03:00'),
(11, 3, 4, '2026-12-08 10:00:00'),
(12, 3, 7, '2026-12-08 10:01:00');

INSERT INTO `attendance_batch` (`id`, `classroom_id`, `lesson_no`, `sign_date`, `sign_type`, `qr_expire`, `status`) VALUES
(1, 1, '第12周', '2026-12-10', 'code', '2026-12-10 09:10:00', 0);

INSERT INTO `attendance_record` (`id`, `batch_id`, `member_id`, `student_id`, `student_no`, `student_name`, `status`, `source`, `sign_time`) VALUES
(1, 1, 1, 2, '20260101', '张三', 'present', 'roster', '2026-12-10 09:00:00'),
(2, 1, 2, 3, '20260102', '李四', 'present', 'roster', '2026-12-10 09:00:20'),
(3, 1, 3, 4, '20260103', '王五', 'late', 'roster', '2026-12-10 09:08:00'),
(4, 1, 4, 5, '20260104', '赵六', 'present', 'roster', '2026-12-10 09:02:00'),
(5, 1, 5, 6, '20260105', '孙七', 'excused', 'roster', NULL),
(6, 1, 6, 7, '20260106', '周八', 'absent', 'roster', NULL);

INSERT INTO `answer` (`id`, `batch_id`, `exercise_id`, `student_id`, `choose_option`) VALUES
(1, NULL, 1, 2, 'A'), (2, NULL, 1, 3, 'B'), (3, NULL, 1, 4, 'A'),
(4, NULL, 1, 5, 'C'), (5, NULL, 1, 6, 'A'), (6, NULL, 1, 7, 'D'),
(7, NULL, 2, 2, 'A'), (8, NULL, 2, 3, 'A'), (9, NULL, 2, 4, 'B'), (10, NULL, 2, 5, 'A'),
(11, NULL, 3, 2, 'A'), (12, NULL, 3, 3, 'B'), (13, NULL, 3, 6, 'A'),
(14, NULL, 4, 2, 'A'), (15, NULL, 4, 5, 'B'),
(16, NULL, 5, 3, 'A'), (17, NULL, 5, 4, 'A'),
(18, NULL, 6, 2, 'B'), (19, NULL, 6, 3, 'A'), (20, NULL, 6, 5, 'B'), (21, NULL, 6, 6, 'B'),
(22, NULL, 7, 2, 'B'), (23, NULL, 7, 3, 'B'), (24, NULL, 7, 5, 'A'),
(25, NULL, 8, 2, 'C'), (26, NULL, 8, 6, 'B'),
(27, NULL, 9, 4, 'A'), (28, NULL, 9, 7, 'A'),
(29, NULL, 10, 4, 'A'), (30, NULL, 10, 7, 'B');

INSERT INTO `homework` (`id`, `classroom_id`, `exercise_id`, `title`, `deadline`, `full_score`, `attach_note`, `status`, `create_time`) VALUES
(1, 1, 2, '第12周作业：需求分析', '2026-12-20 23:59:00', 10, '交实验报告 PDF，命名 学号-姓名', 1, '2026-12-08 09:00:00'),
(2, 1, 3, '第13周作业：非功能需求', '2026-12-18 23:59:00', 10, '简答题，写出判断依据', 1, '2026-12-09 09:00:00');

INSERT INTO `homework_submit` (`id`, `homework_id`, `student_id`, `choose_option`, `score`, `comment`, `submit_time`, `late`, `status`) VALUES
(1, 1, 2, 'A', 10, '思路清楚，SRS 的作用答得很准', '2026-12-12 20:15:00', 0, 1),
(2, 1, 3, 'B', 0, 'SRS 不是数据库表结构，复习第 2 章', '2026-12-21 10:20:00', 1, 1),
(3, 1, 4, 'A', 10, '回答完整', '2026-12-13 19:00:00', 0, 1),
(4, 1, 5, 'A', 8, '要点基本齐，补充验收标准更好', '2026-12-14 20:00:00', 0, 1),
(5, 1, 6, 'B', 0, NULL, '2026-12-15 21:00:00', 0, 0),
(6, 2, 2, 'A', NULL, NULL, '2026-12-15 10:00:00', 0, 0),
(7, 2, 3, 'B', NULL, NULL, '2026-12-15 10:05:00', 0, 0);

INSERT INTO `answer_batch` (`id`, `classroom_id`, `answer_type`, `start_time`, `duration`, `status`, `name`, `end_time`) VALUES
(1, 2, 'practice', '2026-12-09 15:00:00', 0, 1, '数据结构练习一', NULL),
(2, 1, 'single', '2026-12-10 10:00:00', 300, 2, '第12周随堂测', NULL);

INSERT INTO `answer_item` (`id`, `batch_id`, `exercise_id`, `score`, `sort`) VALUES
(1, 1, 6, 0, 0), (2, 1, 7, 0, 1), (3, 1, 8, 0, 2),
(4, 2, 1, 5, 0), (5, 2, 2, 5, 1), (6, 2, 3, 5, 2);

INSERT INTO `answer` (`id`, `batch_id`, `exercise_id`, `student_id`, `choose_option`) VALUES
(31, 1, 6, 2, 'B'), (32, 1, 6, 3, 'A'), (33, 1, 7, 2, 'B'), (34, 1, 8, 5, 'B'),
(35, 2, 1, 2, 'A'), (36, 2, 1, 3, 'B'), (37, 2, 2, 2, 'A'), (38, 2, 3, 3, 'B');

INSERT INTO `mood_batch` (`id`, `classroom_id`, `question`, `emojis`, `start_time`, `end_time`, `status`, `create_by`) VALUES
(1, 1, '你现在的听课状态怎么样？', 'happy,calm,confused,tired', '2026-12-10 10:10:00', '2026-12-31 23:59:59', 1, 1);

INSERT INTO `mood` (`id`, `batch_id`, `mood_type`, `reason`, `create_time`) VALUES
(1, 1, 'happy', NULL, '2026-12-10 10:10:10'),
(2, 1, 'calm', NULL, '2026-12-10 10:10:15'),
(3, 1, 'calm', NULL, '2026-12-10 10:10:20'),
(4, 1, 'confused', '需求分类还不太清楚', '2026-12-10 10:10:30'),
(5, 1, 'happy', NULL, '2026-12-10 10:10:40');

INSERT INTO `comp_team` (`id`, `classroom_id`, `name`, `member_ids`, `create_time`, `remark`) VALUES
(1, 1, '需求分析一队', '2,3,4', '2026-12-10 10:00:00', NULL),
(2, 1, '需求分析二队', '5,6,7', '2026-12-10 10:00:00', NULL);

INSERT INTO `grade_publication` (`classroom_id`, `batch_id`, `start_time`, `end_time`, `show_score`, `show_rank`, `show_detail`) VALUES
(1, 2, '2026-12-10 11:00:00', '2026-12-31 23:59:59', 1, 1, 1);

INSERT INTO `message` (`id`, `sender_id`, `receiver_id`, `title`, `content`, `is_read`, `create_time`) VALUES
(1, 1, 2, '第12周作业提醒', '第12周作业已经发布，请在 12 月 20 日前提交。', 0, '2026-12-08 09:10:00'),
(2, 1, 3, '第12周作业提醒', '第12周作业已经发布，请在 12 月 20 日前提交。', 1, '2026-12-08 09:10:00'),
(3, 1, 2, '随堂测成绩已公示', '第12周随堂测成绩已经公示，可以在“我的成绩”里查看。', 0, '2026-12-10 11:05:00'),
(4, 1, 4, '课堂考勤提醒', '本周考勤已记录，迟到和请假请在考勤页查看。', 0, '2026-12-10 11:10:00'),
(5, 3, 1, '老师，第12周作业已提交', '第12周作业已经提交，请老师批改。', 0, '2026-12-10 11:20:00'),
(6, 2, 1, '随堂测有一题想确认', '第2题我选的 B，想确认一下正确答案。', 0, '2026-12-10 11:25:00');

INSERT INTO `todo` (`id`, `user_id`, `title`, `content`, `deadline`, `status`, `create_time`) VALUES
(1, 1, '准备第13周课件', '补需求变更案例', '2026-12-15 18:00:00', 0, '2026-12-09 09:00:00'),
(2, 1, '批改第12周作业', '还有 2 份未批改', '2026-12-16 18:00:00', 0, '2026-12-10 09:00:00'),
(3, 2, '完成第12周作业', '需求分析报告', '2026-12-20 23:59:00', 0, '2026-12-08 10:00:00'),
(4, 2, '复习非功能需求', '看第 2 章', '2026-12-18 20:00:00', 1, '2026-12-08 10:10:00');
