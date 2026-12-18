package com.classroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;






@Data
@TableName("classroom")
public class Classroom {

    
    @TableId(type = IdType.AUTO)
    private Long id;

    
    private String code;

    
    private String name;

    
    private Long teacherId;

    
    private Integer status;

    
    private LocalDate startDate;

    
    private LocalDate endDate;

    
    private String term;

    
    private String joinMode;

    
    @TableField(exist = false)
    private String teacherName;

    
    @TableField(exist = false)
    private Integer memberCount;

    
    @TableField(exist = false)
    private Integer exerciseCount;

    
    @TableField(exist = false)
    private Integer checkinCount;

    
    @TableField(exist = false)
    private Integer answerCount;

    
    @TableField(exist = false)
    private Double avgScore;
}
