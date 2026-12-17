package com.classroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.util.Date;

/** 答题批次/练习，对应 answer_batch 表。answer_type=practice 表示在线练习。 */
@Data
@TableName("answer_batch")
public class AnswerBatch {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long classroomId;
    private String name;
    private String answerType;   // single / practice
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date startTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date endTime;
    private Integer duration;    // 限时秒数，0不限
    private String scopeJson;
    private Integer status;      // 0未开始 1进行中 2已结束 3作废/归档
}
