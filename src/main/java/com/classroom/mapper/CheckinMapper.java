package com.classroom.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.classroom.entity.Checkin;
import com.fasterxml.jackson.annotation.JsonFormat;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

public interface CheckinMapper extends BaseMapper<Checkin> {
    @Select("SELECT id FROM classroom WHERE id = #{classroomId} FOR UPDATE")
    Long lockClassroom(@Param("classroomId") Long classroomId);

    @Select("""
        SELECT ranked.classroom_id AS classroomId,
               classroom.name AS classroomName,
               ranked.create_time AS createTime
        FROM (
            SELECT id, classroom_id, create_time,
                   ROW_NUMBER() OVER (PARTITION BY classroom_id ORDER BY create_time, id) AS checkin_order
            FROM checkin
            WHERE student_id = #{studentId}
        ) ranked
        LEFT JOIN classroom ON classroom.id = ranked.classroom_id
        WHERE ranked.checkin_order = 1
        ORDER BY ranked.create_time DESC, ranked.id DESC
        """)
    List<CheckinHistoryRow> selectHistoryByStudentId(@Param("studentId") Long studentId);

    record CheckinHistoryRow(
        Long classroomId,
        String classroomName,
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createTime
    ) {
    }
}
