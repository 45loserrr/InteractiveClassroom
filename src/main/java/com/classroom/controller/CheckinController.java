package com.classroom.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.classroom.common.Result;
import com.classroom.entity.Checkin;
import com.classroom.entity.User;
import com.classroom.m1.AttendanceService;
import com.classroom.m1.M1ClassroomAccess;
import com.classroom.m1.M1Support;
import com.classroom.mapper.CheckinMapper;
import com.classroom.mapper.CheckinMapper.CheckinHistoryRow;
import com.classroom.mapper.UserMapper;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;

@RestController
@RequestMapping("/api/checkin")
@Tag(name = "课堂签到", description = "学生签到与教师签到记录")
@PreAuthorize("hasAnyRole('teacher','admin')")
public class CheckinController {
    private final CheckinMapper checkinMapper;
    private final UserMapper userMapper;
    private final M1ClassroomAccess classrooms;
    private final AttendanceService attendance;

    public CheckinController(CheckinMapper checkinMapper, UserMapper userMapper,
                             M1ClassroomAccess classrooms, AttendanceService attendance) {
        this.checkinMapper = checkinMapper;
        this.userMapper = userMapper;
        this.classrooms = classrooms;
        this.attendance = attendance;
    }

    @Operation(summary = "课堂签到")
    @PreAuthorize("hasAnyRole('student','admin')")
    @PostMapping
    public Result add(HttpServletRequest request, @RequestBody(required = false) CheckinRequest body) {
        var student = M1Support.student(request);
        if (body == null) {
            return Result.error("请输入课堂口令");
        }
        return Result.ok("签到成功", attendance.sign(student, body.code(), body.classroomId()));
    }

    @Operation(summary = "查看我的签到记录")
    @PreAuthorize("hasAnyRole('student','admin')")
    @GetMapping("/my")
    public Result myHistory(HttpServletRequest request) {
        return Result.ok(checkinMapper.selectHistoryByStudentId(M1Support.student(request).userId()));
    }

    @Operation(summary = "查看我的签到统计")
    @PreAuthorize("hasAnyRole('student','admin')")
    @GetMapping("/my/stats")
    public Result myStats(HttpServletRequest request) {
        List<CheckinHistoryRow> records = checkinMapper.selectHistoryByStudentId(M1Support.student(request).userId());
        if (records.isEmpty()) {
            return Result.ok(new CheckinStats(0, 0, null, null));
        }

        YearMonth month = YearMonth.now(M1Support.ZONE);
        LocalDateTime monthStart = month.atDay(1).atStartOfDay();
        LocalDateTime nextMonthStart = month.plusMonths(1).atDay(1).atStartOfDay();
        long monthCount = records.stream()
            .map(CheckinHistoryRow::createTime)
            .filter(time -> !time.isBefore(monthStart) && time.isBefore(nextMonthStart))
            .count();

        CheckinHistoryRow latest = records.get(0);
        return Result.ok(new CheckinStats(records.size(), monthCount, latest.createTime(), latest.classroomName()));
    }

    @Operation(summary = "查询课堂签到记录")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/list")
    public Result list(HttpServletRequest request, @RequestParam(required = false) Long classroomId) {
        classrooms.owned(classroomId, M1Support.teacherId(request));
        List<Checkin> rows = checkinMapper.selectList(new QueryWrapper<Checkin>()
            .eq("classroom_id", classroomId).orderByAsc("create_time", "id"));
        if (rows.isEmpty()) {
            return Result.ok(rows);
        }

        List<Long> studentIds = rows.stream().map(Checkin::getStudentId).distinct().toList();
        Map<Long, String> names = new HashMap<>();
        for (User student : userMapper.selectBatchIds(studentIds)) {
            names.put(student.getId(), student.getRealName());
        }
        for (Checkin row : rows) {
            row.setStudentName(names.get(row.getStudentId()));
        }
        return Result.ok(rows);
    }

    public record CheckinRequest(Long classroomId, String code) {
    }

    public record CheckinStats(long total, long monthCount,
                               @JsonFormat(pattern = M1Support.DATE_TIME) LocalDateTime lastTime,
                               String lastClassroomName) {
    }
}
