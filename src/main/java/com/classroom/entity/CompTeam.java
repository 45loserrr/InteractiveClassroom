package com.classroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 模块 28：竞赛队伍。
 * 简化做法：队伍成员用 memberIds 存用户 id，多个用英文逗号隔开，例如 "2,3,4"。
 * 队伍得分不存表，实时从 answer + exercise 算出来（答对一题算一分）。
 */
@Data
@TableName("comp_team")
public class CompTeam {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long classroomId;

    /** 队名 */
    private String name;

    /** 队员 id 列表，逗号分隔 */
    private String memberIds;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    private String remark;
}
