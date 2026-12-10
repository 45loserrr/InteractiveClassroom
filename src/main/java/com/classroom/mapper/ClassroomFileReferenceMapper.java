package com.classroom.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.classroom.entity.ClassroomFileReference;
import com.classroom.m1.M1Support;
import com.fasterxml.jackson.annotation.JsonFormat;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

public interface ClassroomFileReferenceMapper extends BaseMapper<ClassroomFileReference> {
    @Select("""
        SELECT r.id, r.exercise_id AS exerciseId, e.title,
               r.create_time AS createTime
        FROM file_reference r LEFT JOIN exercise e ON e.id = r.exercise_id
        WHERE r.file_id = #{fileId}
        ORDER BY r.id
        """)
    List<ReferenceRow> references(@Param("fileId") Long fileId);

    record ReferenceRow(Long id, Long exerciseId, String title,
                        @JsonFormat(pattern = M1Support.DATE_TIME) LocalDateTime createTime) {
    }
}
