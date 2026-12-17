package com.classroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("classroom_member")
public class ClassroomMember {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long classroomId;
    private Long userId;
    private String studentNo;
    private String rosterName;
    private String expectedUsername;
    private String nickname;
    private String role;
    private String source;
    private LocalDateTime joinTime;
}
