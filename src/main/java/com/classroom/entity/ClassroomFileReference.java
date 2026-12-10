package com.classroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("file_reference")
public class ClassroomFileReference {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long fileId;
    private Long exerciseId;
    private LocalDateTime createTime;
}
