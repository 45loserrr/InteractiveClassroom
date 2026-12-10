package com.classroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 作业提交与批改（M2 模块 26），对应 V5 新建的 homework_submit 表。
 * 同一份作业同一学生只有一条记录（uk_hw_student），重做时覆盖原记录。
 */
@Data
@TableName("homework_submit")
public class HomeworkSubmit {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long homeworkId;

    private Long studentId;

    /** 学生选的选项（A/B/C/D） */
    private String chooseOption;

    /** 得分，自动判分或老师改分 */
    private Integer score;

    /** 老师评语 */
    private String comment;

    private LocalDateTime submitTime;

    /** 1 迟交 / 0 按时 */
    private Integer late;

    /** 0 待批改 / 1 已批改 / 2 已打回重做 */
    private Integer status;

    @TableField(exist = false)
    private String studentName;

    @TableField(exist = false)
    private String studentNo;

    @TableField(exist = false)
    private String homeworkTitle;
}
