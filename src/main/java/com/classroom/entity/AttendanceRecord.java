package com.classroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.classroom.m1.M1Support;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("attendance_record")
public class AttendanceRecord {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long batchId;
    private Long memberId;
    private Long studentId;
    private String studentNo;
    private String studentName;
    private String status;
    private String source;
    @JsonFormat(pattern = M1Support.DATE_TIME)
    private LocalDateTime signTime;
}
