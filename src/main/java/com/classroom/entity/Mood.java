package com.classroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/** 模块 9：单条匿名心情记录，对应 V4 的 mood 表。 */
@Data
@TableName("mood")
public class Mood {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long batchId;

    /** happy / calm / confused / tired */
    private String moodType;

    /** 匿名理由，可为空 */
    private String reason;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;
}
