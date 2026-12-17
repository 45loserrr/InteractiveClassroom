package com.classroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 作业实体（M2 模块 26），对应 V5 新建的 homework 表。
 *
 * 作业 = 一道题（exercise_id） + 截止时间 + 满分 + 附件要求。
 * 不另建题目表，避免和题库口径分叉；批改结果落在 homework_submit。
 */
@Data
@TableName("homework")
public class Homework {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属课堂 */
    private Long classroomId;

    /** 作业用的题目，复用 exercise 表 */
    private Long exerciseId;

    /** 作业标题，默认取题干前 60 字 */
    private String title;

    /** 截止时间，过了这个点提交记为迟交 */
    private LocalDateTime deadline;

    /** 满分，答对给满分，答错 0 分 */
    private Integer fullScore;

    /** 附件要求，只存文字说明，本轮不做文件上传 */
    private String attachNote;

    /** 1 进行中 / 2 已关闭（已有人提交的作业只关闭不删除） */
    private Integer status;

    private LocalDateTime createTime;

    // ---------------------------------------------------------------- 展示字段

    @TableField(exist = false)
    private String classroomName;

    @TableField(exist = false)
    private String exerciseTitle;

    /** 提交人数 */
    @TableField(exist = false)
    private Integer submitCount;

    /** 课堂成员数，用于算提交率 */
    @TableField(exist = false)
    private Integer memberCount;

    /** 提交率（%） */
    @TableField(exist = false)
    private Double submitRate;

    @TableField(exist = false)
    private Double onTimeRate;

    @TableField(exist = false)
    private Double avgScore;
}
