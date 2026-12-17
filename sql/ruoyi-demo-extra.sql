-- ============================================================
-- 演示补充：为课堂 1（软件工程）创建一个“今天、口令开放”的考勤批次
-- 微信小程序「签到」需要老师先开一个进行中的口令批次；这个脚本用于重置后直接可签到演示。
-- 必须在业务数据基线（ruoyi-biz.sql 等）之后执行。
-- ============================================================
SET NAMES utf8mb4;

-- 只在没有开放批次时创建，避免重复执行产生多个开放批次
SET @open_cnt = (SELECT COUNT(*) FROM attendance_batch WHERE classroom_id = 1 AND status = 1 AND qr_expire > NOW());
INSERT INTO attendance_batch (classroom_id, lesson_no, sign_date, sign_type, qr_expire, status)
SELECT 1, '第15周 周三 第1节', CURDATE(), 'code', DATE_ADD(NOW(), INTERVAL 120 MINUTE), 1
FROM DUAL
WHERE @open_cnt = 0;
SET @bid = (SELECT id FROM attendance_batch WHERE classroom_id = 1 AND status = 1 AND qr_expire > NOW() ORDER BY id DESC LIMIT 1);

-- 为新批次生成全班缺勤快照（与老师通过页面新建批次的逻辑一致）
INSERT INTO attendance_record (batch_id, member_id, student_id, student_no, student_name, status, source, sign_time)
SELECT @bid, m.id, m.user_id, m.student_no,
       COALESCE(NULLIF(m.nickname, ''), NULLIF(m.roster_name, ''), '未填写姓名'),
       'absent', 'roster', NULL
FROM classroom_member m
WHERE m.classroom_id = 1
  AND @bid IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM attendance_record r WHERE r.batch_id = @bid AND r.member_id = m.id);
