package com.classroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 题目表实体，对应数据库的 exercise 表（M2 负责）。
 * options 存的是一个字符串，选项之间用竖线分隔，例如：A.80|B.443|C.8080|D.3306
 * answer / analysis 只在老师端返回，学生端接口绝对不能带出去。
 * type / difficulty / knowledge 是 V5 补的题库分类字段。
 */
@Data
@TableName("exercise")
public class Exercise {

    /** 主键，数据库自增 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 属于哪个课堂 */
    private Long classroomId;

    /** 题干 */
    private String title;

    /** 选项，用 | 分隔 */
    private String options;

    /** 正确答案：A / B / C / D */
    private String answer;

    /** 解析，选填 */
    private String analysis;

    /** 题型：single 单选 / judge 判断题 */
    private String type;

    /** 难度：easy / normal / hard */
    private String difficulty;

    /** 知识点，例如「HTTP 协议」 */
    private String knowledge;

    /** 课堂名，题库列表展示用，数据库没有 */
    @TableField(exist = false)
    private String classroomName;
}
