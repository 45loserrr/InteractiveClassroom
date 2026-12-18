package com.classroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;







@Data
@TableName("homework")
public class Homework {

    @TableId(type = IdType.AUTO)
    private Long id;

    
    private Long classroomId;

    
    private Long exerciseId;

    
    private String title;

    
    private LocalDateTime deadline;

    
    private Integer fullScore;

    
    private String attachNote;

    
    private Integer status;

    private LocalDateTime createTime;

    

    @TableField(exist = false)
    private String classroomName;

    @TableField(exist = false)
    private String exerciseTitle;

    
    @TableField(exist = false)
    private Integer submitCount;

    
    @TableField(exist = false)
    private Integer memberCount;

    
    @TableField(exist = false)
    private Double submitRate;

    @TableField(exist = false)
    private Double onTimeRate;

    @TableField(exist = false)
    private Double avgScore;
}
