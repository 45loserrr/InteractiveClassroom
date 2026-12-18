package com.classroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;





@Data
@TableName("`answer`")
public class Answer {

    
    @TableId(type = IdType.AUTO)
    private Long id;

    
    private Long batchId;

    
    private Long exerciseId;

    
    private Long studentId;

    
    private String chooseOption;

    
    private Integer teacherScore;

    
    private String comment;

    
    private Integer similarFlag;
}
