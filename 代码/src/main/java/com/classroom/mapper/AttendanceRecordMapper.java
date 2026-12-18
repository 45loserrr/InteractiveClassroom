package com.classroom.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.classroom.entity.AttendanceRecord;
import com.classroom.m1.M1Support;
import com.fasterxml.jackson.annotation.JsonFormat;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public interface AttendanceRecordMapper extends BaseMapper<AttendanceRecord> {
    @Select("""
        <script>
        SELECT r.id, r.batch_id AS batchId, r.member_id AS memberId, r.student_id AS studentId,
               r.student_no AS studentNo, r.student_name AS studentName, r.status, r.source,
               r.sign_time AS signTime, b.lesson_no AS lessonNo, b.sign_date AS signDate, b.status AS batchStatus
        FROM attendance_record r JOIN attendance_batch b ON b.id = r.batch_id
        WHERE b.classroom_id = #{classroomId}
        <if test="batchId != null">AND b.id = #{batchId}</if>
        <if test="from != null">AND b.sign_date &gt;= #{from}</if>
        <if test="to != null">AND b.sign_date &lt;= #{to}</if>
        ORDER BY b.sign_date DESC, b.id DESC, r.id
        </script>
        """)
    List<AttendanceRow> list(@Param("classroomId") Long classroomId, @Param("batchId") Long batchId,
                             @Param("from") LocalDate from, @Param("to") LocalDate to);

    record AttendanceRow(
        Long id, Long batchId, Long memberId, Long studentId, String studentNo, String studentName,
        String status, String source, @JsonFormat(pattern = M1Support.DATE_TIME) LocalDateTime signTime,
        String lessonNo, LocalDate signDate, Integer batchStatus
    ) {
    }
}
