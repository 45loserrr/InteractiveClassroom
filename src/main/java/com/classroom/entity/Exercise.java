package com.classroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;







@Data
@TableName("exercise")
public class Exercise {

    
    @TableId(type = IdType.AUTO)
    private Long id;

    
    private Long classroomId;

    
    private String title;

    
    private String options;

    
    private String answer;

    
    private String analysis;

    
    private String type;

    
    private String difficulty;

    
    private String knowledge;

    
    @TableField(exist = false)
    private String classroomName;
}
