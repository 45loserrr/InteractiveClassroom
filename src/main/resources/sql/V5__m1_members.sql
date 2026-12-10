-- 先选择已执行 V3–V4 的项目库。保留 V4 名单及既有答题/签到数据。
ALTER TABLE classroom_member
  MODIFY COLUMN user_id BIGINT NULL COMMENT '平台账号 ID，未绑定时可为空',
  ADD COLUMN roster_name VARCHAR(50) NULL COMMENT '名单姓名',
  ADD COLUMN expected_username VARCHAR(50) NULL COMMENT '待关联账号',
  ADD COLUMN nickname VARCHAR(50) NULL COMMENT '课堂昵称',
  ADD UNIQUE KEY uq_member_user (classroom_id, user_id),
  ADD UNIQUE KEY uq_member_number (classroom_id, student_no),
  ADD UNIQUE KEY uq_member_account (classroom_id, expected_username);

-- 将已有的课堂签到映射为已加入课堂的名单记录，保留原签到。
INSERT INTO classroom_member (classroom_id, user_id, student_no, roster_name, expected_username, role, source, join_time)
SELECT previous.classroom_id, u.id, u.username, u.real_name, u.username, 'student', 'code', previous.join_time
FROM (
  SELECT classroom_id, student_id, MIN(create_time) AS join_time
  FROM checkin GROUP BY classroom_id, student_id
) previous
JOIN classroom c ON c.id = previous.classroom_id
JOIN `user` u ON u.id = previous.student_id AND u.role = 'student'
WHERE NOT EXISTS (
  SELECT 1 FROM classroom_member m
  WHERE m.classroom_id = c.id
    AND (m.user_id = u.id OR m.student_no = u.username OR m.expected_username = u.username)
)
AND NOT EXISTS (SELECT 1 FROM `user` other_user WHERE other_user.username = u.username AND other_user.id <> u.id);

INSERT INTO menu (name, path, role, sort, visible)
SELECT '课堂成员', '/teacher/members.html', 'teacher', 10, 1
WHERE NOT EXISTS (SELECT 1 FROM menu WHERE path = '/teacher/members.html' AND role = 'teacher');
