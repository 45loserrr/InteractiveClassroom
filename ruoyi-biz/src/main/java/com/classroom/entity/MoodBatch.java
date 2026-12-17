package com.classroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 模块 9：心情采集批次。
 * V4 表里有 id / classroom_id / start_time / end_time，
 * V5 迁移补了 question / emojis / status / create_by 四个字段。
 */
@Data
@TableName("mood_batch")
public class MoodBatch {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long classroomId;

    /** 采集时显示的问题，默认"你现在的心情怎么样？" */
    private String question;

    /** 允许的表情，逗号分隔：happy,calm,confused,tired */
    private String emojis;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime startTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime endTime;

    /** 1 进行中，0 已结束/已删除 */
    private Integer status;

    /** 发起老师 user.id */
    private Long createBy;
}
