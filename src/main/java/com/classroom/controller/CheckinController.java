package com.classroom.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.classroom.common.Result;
import com.classroom.entity.Checkin;
import com.classroom.entity.User;
import com.classroom.mapper.CheckinMapper;
import com.classroom.mapper.CheckinMapper.CheckinHistoryRow;
import com.classroom.mapper.UserMapper;
import com.fasterxml.jackson.annotation.JsonFormat;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/checkin")
public class CheckinController {
    private static final ZoneId CHECKIN_ZONE = ZoneId.of("Asia/Shanghai");

    private final CheckinMapper checkinMapper;
    private final UserMapper userMapper;

    public CheckinController(CheckinMapper checkinMapper, UserMapper userMapper) {
        this.checkinMapper = checkinMapper;
        this.userMapper = userMapper;
    }

    public record CheckinRequest(Long classroomId,Long studentId) {
    }    

    public record CheckinStats(
        long total,
        long monthCount,
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime lastTime,
        String lastClassroomName
    ) {
    }

    @PostMapping
    @Transactional
    public Result add(@RequestBody(required = false) CheckinRequest request) {
        if (request == null || request.classroomId() == null || request.studentId() == null){
            return Result.error("请提供课堂ID和学生ID");
        }
        
        Long classroomId = request.classroomId();
        Long studentId = request.studentId();
        if(classroomId <= 0 || studentId <= 0){
            return Result.error("课堂ID和学生ID必须为正数");
        }

        if (checkinMapper.lockClassroom(classroomId) == null){
            return Result.error("课堂不存在");
        }

        User student = userMapper.selectById(studentId);
        if (student == null || !"student".equals(student.getRole())){
            return Result.error("学生不存在或角色不正确");
        }

        long count = checkinMapper.selectCount(new QueryWrapper<Checkin>()
            .eq("classroom_id",classroomId)
            .eq("student_id",studentId));
        if (count > 0){
            return Result.error("你已经签到过了");
        }

        Checkin checkin = new Checkin();
        checkin.setClassroomId(classroomId);
        checkin.setStudentId(studentId);
        checkin.setCreateTime(LocalDateTime.now(CHECKIN_ZONE).withNano(0));
        checkinMapper.insert(checkin);

        checkin.setStudentName(student.getRealName());
        return Result.ok("签到成功",checkin);
    }

    @GetMapping("/my")
    public Result myHistory(@RequestParam(value = "studentId", required = false) String studentIdParam) {
        Long studentId = parsePositiveId(studentIdParam);
        if (studentId == null) {
            return Result.error("请提供有效的学生ID");
        }
        if (!isStudent(studentId)) {
            return Result.error("学生不存在或角色不正确");
        }

        return Result.ok(checkinMapper.selectHistoryByStudentId(studentId));
    }

    @GetMapping("/my/stats")
    public Result myStats(@RequestParam(value = "studentId", required = false) String studentIdParam) {
        Long studentId = parsePositiveId(studentIdParam);
        if (studentId == null) {
            return Result.error("请提供有效的学生ID");
        }
        if (!isStudent(studentId)) {
            return Result.error("学生不存在或角色不正确");
        }

        List<CheckinHistoryRow> records = checkinMapper.selectHistoryByStudentId(studentId);
        if (records.isEmpty()) {
            return Result.ok(new CheckinStats(0, 0, null, null));
        }

        YearMonth month = YearMonth.now(CHECKIN_ZONE);
        LocalDateTime monthStart = month.atDay(1).atStartOfDay();
        LocalDateTime nextMonthStart = month.plusMonths(1).atDay(1).atStartOfDay();
        long monthCount = records.stream()
            .map(CheckinHistoryRow::createTime)
            .filter(time -> !time.isBefore(monthStart) && time.isBefore(nextMonthStart))
            .count();

        CheckinHistoryRow latest = records.get(0);
        return Result.ok(new CheckinStats(records.size(), monthCount, latest.createTime(), latest.classroomName()));
    }

    @GetMapping("/list")
    public Result list(@RequestParam(value = "classroomId", required = false) String classroomIdParam) {
        Long classroomId = parsePositiveId(classroomIdParam);
        if (classroomId == null) {
            return Result.error("请提供有效的课堂ID");
        }
        List<Checkin> rows = checkinMapper.selectList(new QueryWrapper<Checkin>()
            .eq("classroom_id",classroomId)
            .orderByAsc("create_time","id"));

        if(rows.isEmpty()){
            return Result.ok(rows);
        }
        List<Long> studentIds = rows.stream()
         .map(Checkin::getStudentId)
         .distinct()
         .toList();
         
        Map<Long,String> names = new HashMap<>();
        for (User student : userMapper.selectBatchIds(studentIds)){
            names.put(student.getId(),student.getRealName());
        }

        for(Checkin row:rows){
            row.setStudentName(names.get(row.getStudentId()));
        }

        return Result.ok(rows);
    }

    private boolean isStudent(Long studentId) {
        User student = userMapper.selectById(studentId);
        return student != null && "student".equals(student.getRole());
    }

    private static Long parsePositiveId(String value) {
        if (value == null) {
            return null;
        }
        try {
            long id = Long.parseLong(value.trim());
            return id > 0 ? id : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
