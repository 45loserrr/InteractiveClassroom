package com.classroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 答题表实体，对应数据库 answer 表。
 * 字段名驼峰，数据库下划线，MyBatis-Plus 自动转换。
 */
@Data
@TableName("`answer`")
public class Answer {

    /** 主键，数据库自增 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属批次/练习 id */
    private Long batchId;

    /** 题目 id */
    private Long exerciseId;

    /** 学生 user.id */
    private Long studentId;

    /** 学生选的答案，例如 A */
    private String chooseOption;

    /** 老师改判分（主观题） */
    private Integer teacherScore;

    /** 老师评语 */
    private String comment;

    /** 雷同标记 0否1是 */
    private Integer similarFlag;
}
