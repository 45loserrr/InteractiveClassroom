package com.classroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("`file`")
public class StoredFile {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long classroomId;
    private Long uploaderId;
    private String name;
    private String path;
    private Long size;
    private String type;
    private String visibility;
    private String sha256;
    private Integer downloads;
    private LocalDateTime createTime;
}
