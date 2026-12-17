package com.classroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.classroom.m1.M1Support;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("attendance_batch")
public class AttendanceBatch {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long classroomId;
    private String lessonNo;
    private LocalDate signDate;
    private String signType;
    @JsonFormat(pattern = M1Support.DATE_TIME)
    private LocalDateTime qrExpire;
    private Integer status;
}
