package com.classroom.controller;

import org.springframework.security.access.prepost.PreAuthorize;

import com.classroom.common.Result;
import com.classroom.m1.AttendanceService;
import com.classroom.m1.AttendanceService.AttendanceFilter;
import com.classroom.m1.AttendanceService.CreateBatch;
import com.classroom.m1.AttendanceService.EditBatch;
import com.classroom.m1.AttendanceService.MarkRequest;
import com.classroom.m1.M1Support;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@PreAuthorize("@ss.hasPermi('biz:attendance:access')")
@RequestMapping("/biz/attendance")
public class AttendanceController {
    private final AttendanceService attendance;

    public AttendanceController(AttendanceService attendance) {
        this.attendance = attendance;
    }

    @GetMapping("/batch")
    public Result batches(HttpServletRequest request, @RequestParam Long classroomId) {
        return Result.ok(attendance.listBatches(M1Support.teacherId(request), classroomId));
    }

    @PostMapping("/batch")
    public Result create(HttpServletRequest request, @RequestBody CreateBatch body) {
        return Result.ok("已新建考勤批次", attendance.create(M1Support.teacherId(request), body));
    }

    @PutMapping("/batch/{id}")
    public Result edit(HttpServletRequest request, @PathVariable Long id, @RequestBody EditBatch body) {
        attendance.editBatch(M1Support.teacherId(request), id, body);
        return Result.ok("已更新考勤批次", null);
    }

    @DeleteMapping("/batch/{id}")
    public Result remove(HttpServletRequest request, @PathVariable Long id) {
        var removed = attendance.removeBatch(M1Support.teacherId(request), id);
        return Result.ok(removed.voided() ? "已有考勤明细，批次已作废" : "已删除空批次", removed);
    }

    @GetMapping("/records")
    public Result list(HttpServletRequest request, @RequestParam Long classroomId,
                       @RequestParam(required = false) Long batchId,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                       @RequestParam(defaultValue = "") String student, @RequestParam(defaultValue = "") String status,
                       @RequestParam(defaultValue = "date") String sortBy,
                       @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int pageSize) {
        return Result.ok(attendance.list(M1Support.teacherId(request),
            new AttendanceFilter(classroomId, batchId, from, to, student, status), sortBy, page, pageSize));
    }

    @GetMapping("/stats")
    public Result stats(HttpServletRequest request, @RequestParam Long classroomId,
                        @RequestParam(required = false) Long batchId,
                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                        @RequestParam(defaultValue = "") String student, @RequestParam(defaultValue = "") String status) {
        return Result.ok(attendance.stats(M1Support.teacherId(request),
            new AttendanceFilter(classroomId, batchId, from, to, student, status)));
    }

    @PutMapping("/record")
    public Result mark(HttpServletRequest request, @RequestBody MarkRequest body) {
        attendance.mark(M1Support.teacherId(request), body);
        return Result.ok("已登记考勤", null);
    }

    @GetMapping("/wall")
    public Result wall(HttpServletRequest request, @RequestParam Long batchId) {
        return Result.ok(attendance.wall(M1Support.teacherId(request), batchId));
    }
}
