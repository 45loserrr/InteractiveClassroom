package com.classroom.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.classroom.entity.ClassroomMember;
import com.classroom.m1.M1Support;
import com.fasterxml.jackson.annotation.JsonFormat;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

public interface ClassroomMemberMapper extends BaseMapper<ClassroomMember> {

    @Select("""
        SELECT m.id, m.user_id AS userId, m.student_no AS studentNo,
               COALESCE(NULLIF(m.roster_name, ''), NULLIF(u.real_name, ''), u.username, m.expected_username) AS studentName,
               COALESCE(u.username, m.expected_username) AS username, m.nickname, m.role, m.source, m.join_time AS joinTime,
               EXISTS (SELECT 1 FROM checkin c WHERE c.classroom_id = m.classroom_id AND c.student_id = m.user_id)
                   OR EXISTS (SELECT 1 FROM answer a JOIN exercise e ON e.id = a.exercise_id
                              WHERE e.classroom_id = m.classroom_id AND a.student_id = m.user_id) AS active
        FROM classroom_member m
        LEFT JOIN `user` u ON u.id = m.user_id
        WHERE m.classroom_id = #{classroomId}
        ORDER BY m.id
        """)
    List<MemberRow> roster(@Param("classroomId") Long classroomId);

    @Select("""
        SELECT (SELECT COUNT(*) FROM checkin WHERE classroom_id = #{classroomId} AND student_id = #{userId}) AS checkins,
               COUNT(a.id) AS answers,
               COALESCE(SUM(CASE WHEN a.choose_option = e.answer THEN 1 ELSE 0 END), 0) AS correctAnswers
        FROM answer a JOIN exercise e ON e.id = a.exercise_id
        WHERE e.classroom_id = #{classroomId} AND a.student_id = #{userId}
        """)
    MemberActivity activity(@Param("classroomId") Long classroomId, @Param("userId") Long userId);

    record MemberRow(
        Long id, Long userId, String studentNo, String studentName, String username, String nickname,
        String role, String source, @JsonFormat(pattern = M1Support.DATE_TIME) LocalDateTime joinTime,
        boolean active
    ) {
    }

    record MemberActivity(long checkins, long answers, long correctAnswers) {
    }
}
