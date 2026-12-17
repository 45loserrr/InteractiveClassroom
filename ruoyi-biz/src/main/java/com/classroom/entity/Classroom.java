package com.classroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;

/**
 * 课堂表实体，对应数据库的 classroom 表（M2 负责）。
 * V1 只有 id / code / name / teacher_id；V5 补了 status、起止时间、学期、入课方式。
 * teacherName、memberCount 等是查出来的展示字段，数据库没有，用 @TableField(exist = false)。
 */
@Data
@TableName("classroom")
public class Classroom {

    /** 主键，数据库自增 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 课堂口令：6 位大写字母 + 数字，学生凭它签到 */
    private String code;

    /** 课程名称 */
    private String name;

    /** 建课老师的 user.id */
    private Long teacherId;

    /** 1 进行中，0 已结课 */
    private Integer status;

    /** 开课日期 */
    private LocalDate startDate;

    /** 结课日期 */
    private LocalDate endDate;

    /** 学期，例如 2026秋 */
    private String term;

    /** 入课方式：code 口令入课 / free 自由加入 */
    private String joinMode;

    /** 老师姓名，数据库没有这一列，返回给前端用 */
    @TableField(exist = false)
    private String teacherName;

    /** 成员数（课堂主页聚合用） */
    @TableField(exist = false)
    private Integer memberCount;

    /** 题目数 */
    @TableField(exist = false)
    private Integer exerciseCount;

    /** 签到人次 */
    @TableField(exist = false)
    private Integer checkinCount;

    /** 答题条数，作为互动场次的口径 */
    @TableField(exist = false)
    private Integer answerCount;

    /** 平均得分，按答题正确率折算成百分制 */
    @TableField(exist = false)
    private Double avgScore;
}
