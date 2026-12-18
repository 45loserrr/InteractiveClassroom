package com.classroom.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("message_template")
public class MessageTemplate {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String name;

    private String bizType;

    private String title;

    private String content;

    private String channels;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String quietStart;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String quietEnd;

    private Integer status;

    private Long creatorId;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updateTime;
}
