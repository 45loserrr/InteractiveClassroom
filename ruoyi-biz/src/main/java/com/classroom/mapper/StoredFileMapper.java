package com.classroom.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.classroom.entity.StoredFile;
import com.classroom.m1.M1Support;
import com.fasterxml.jackson.annotation.JsonFormat;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

public interface StoredFileMapper extends BaseMapper<StoredFile> {
    @Select("SELECT user_id FROM sys_user WHERE user_id = #{userId} FOR UPDATE")
    Long lockUploader(@Param("userId") Long userId);

    @Select("""
        <script>
        SELECT f.id, f.classroom_id AS classroomId, c.name AS classroomName, f.uploader_id AS uploaderId,
               COALESCE(NULLIF(u.real_name, ''), u.username) AS uploader, f.name, f.size, f.type,
               f.visibility, f.sha256, f.downloads, f.create_time AS createTime,
               (SELECT COUNT(*) FROM file_reference r WHERE r.file_id = f.id) AS referenceCount
        FROM `file` f
        LEFT JOIN classroom c ON c.id = f.classroom_id
        LEFT JOIN `user` u ON u.id = f.uploader_id
        <where>
        <choose>
          <when test="teacher">f.uploader_id = #{userId}</when>
          <otherwise>
            f.visibility = 'classroom' AND c.id IS NOT NULL AND EXISTS (
              SELECT 1 FROM classroom_member m WHERE m.classroom_id = c.id AND m.user_id = #{userId}
            )
          </otherwise>
        </choose>
        <if test="fileId != null">AND f.id = #{fileId}</if>
        <if test="classroomId != null">AND f.classroom_id = #{classroomId}</if>
        </where>
        ORDER BY f.id DESC
        </script>
        """)
    List<FileRow> visible(@Param("userId") Long userId, @Param("teacher") boolean teacher,
                          @Param("classroomId") Long classroomId, @Param("fileId") Long fileId);

    record FileRow(
        Long id, Long classroomId, String classroomName, Long uploaderId, String uploader, String name,
        long size, String type, String visibility, String sha256, int downloads,
        @JsonFormat(pattern = M1Support.DATE_TIME) LocalDateTime createTime, long referenceCount
    ) {
    }
}
