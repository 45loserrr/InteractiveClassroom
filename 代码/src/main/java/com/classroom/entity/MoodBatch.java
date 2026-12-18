package com.classroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;






@Data
@TableName("mood_batch")
public class MoodBatch {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long classroomId;

    
    private String question;

    
    private String emojis;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime startTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime endTime;

    
    private Integer status;

    
    private Long createBy;
}
