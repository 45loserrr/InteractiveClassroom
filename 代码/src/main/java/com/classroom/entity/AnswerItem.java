package com.classroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;


@Data
@TableName("answer_item")
public class AnswerItem {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long batchId;
    private Long exerciseId;
    private Integer score;
    private Integer sort;
}
