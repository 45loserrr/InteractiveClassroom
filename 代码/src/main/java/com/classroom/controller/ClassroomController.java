package com.classroom.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.classroom.common.AuthUtil;
import com.classroom.common.Result;
import com.classroom.entity.Checkin;
import com.classroom.entity.Classroom;
import com.classroom.entity.Exercise;
import com.classroom.entity.User;
import com.classroom.mapper.CheckinMapper;
import com.classroom.mapper.ClassroomMapper;
import com.classroom.mapper.ExerciseMapper;
import com.classroom.mapper.UserMapper;
import com.classroom.session.LoginSessionRegistry;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.PrintWriter;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;

















@RestController
@RequestMapping("/api/classroom")
@Tag(name = "课堂管理", description = "课堂创建、维护、统计与点名册")
@PreAuthorize("hasAnyRole('teacher','admin')")
public class ClassroomController {

    
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private static final int CODE_LENGTH = 6;

    private static final int CODE_RETRY = 12;

    
    private static final Set<String> JOIN_MODES = Set.of("code", "free");

    
    private static final Map<String, String> SORT_COLUMNS = Map.of(
            "id", "id",
            "name", "name",
            "status", "status",
            "startDate", "start_date",
            "endDate", "end_date",
            "memberCount", "id"
    );

    @Autowired
    private ClassroomMapper classroomMapper;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private ExerciseMapper exerciseMapper;

    @Autowired
    private CheckinMapper checkinMapper;

    
    @Autowired
    private JdbcTemplate jdbcTemplate;

    

    



    @Operation(summary = "创建课堂")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PostMapping
    public Result create(@RequestBody Classroom body, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        LoginSessionRegistry.SessionUser me = AuthUtil.user(request);

        String name = trim(body.getName());
        if (name.isEmpty()) {
            return Result.error("课程名称不能为空");
        }
        if (name.length() > 100) {
            return Result.error("课程名称最多 100 个字");
        }

        String joinMode = normalizeJoinMode(body.getJoinMode());
        String term = trim(body.getTerm());
        if (term.length() > 50) {
            return Result.error("学期最多 50 个字");
        }

        String dateError = checkDateRange(body.getStartDate(), body.getEndDate());
        if (dateError != null) {
            return Result.error(dateError);
        }

        String code = generateUniqueCode();
        if (code == null) {
            return Result.error("课堂口令生成失败，请重试");
        }

        Classroom row = new Classroom();
        row.setName(name);
        row.setCode(code);
        row.setTeacherId(me.userId());
        row.setStatus(1);
        row.setStartDate(body.getStartDate());
        row.setEndDate(body.getEndDate());
        row.setTerm(term.isEmpty() ? null : term);
        row.setJoinMode(joinMode);
        classroomMapper.insert(row);

        row.setTeacherName(me.realName() == null || me.realName().isEmpty() ? me.username() : me.realName());
        return Result.ok("创建成功", row);
    }

    



    @Operation(summary = "查询课堂列表")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/list")
    public Result list(@RequestParam(required = false) String keyword,
                       @RequestParam(required = false) Integer status,
                       @RequestParam(required = false) String term,
                       @RequestParam(required = false) String sortBy,
                       @RequestParam(required = false) String order,
                       HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        Long me = AuthUtil.user(request).userId();

        List<Classroom> rows = classroomMapper.selectList(buildQuery(me, keyword, status, term, sortBy, order));
        fillTeacherNames(rows);
        fillStats(rows);

        
        if ("memberCount".equals(trim(sortBy))) {
            boolean asc = "asc".equalsIgnoreCase(trim(order));
            rows.sort((a, b) -> {
                int x = a.getMemberCount() == null ? 0 : a.getMemberCount();
                int y = b.getMemberCount() == null ? 0 : b.getMemberCount();
                return asc ? Integer.compare(x, y) : Integer.compare(y, x);
            });
        }
        return Result.ok(rows);
    }

    

    
    @Operation(summary = "修改课堂信息")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PutMapping("/{id}")
    public Result update(@PathVariable Long id, @RequestBody Classroom body, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        Classroom row = classroomMapper.selectById(id);
        if (row == null) {
            return Result.error("课堂不存在，可能已经被删了");
        }
        if (!AuthUtil.user(request).userId().equals(row.getTeacherId())) {
            return Result.error("只能改自己建的课堂");
        }

        String name = trim(body.getName());
        if (name.isEmpty()) {
            return Result.error("课程名称不能为空");
        }
        if (name.length() > 100) {
            return Result.error("课程名称最多 100 个字");
        }
        String dateError = checkDateRange(body.getStartDate(), body.getEndDate());
        if (dateError != null) {
            return Result.error(dateError);
        }

        row.setName(name);
        row.setStartDate(body.getStartDate());
        row.setEndDate(body.getEndDate());
        String term = trim(body.getTerm());
        row.setTerm(term.isEmpty() ? null : term);
        row.setJoinMode(normalizeJoinMode(body.getJoinMode()));
        classroomMapper.updateById(row);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", row.getId());
        data.put("name", row.getName());
        data.put("startDate", row.getStartDate());
        data.put("endDate", row.getEndDate());
        data.put("term", row.getTerm());
        data.put("joinMode", row.getJoinMode());
        return Result.ok("修改成功", data);
    }

    
    @Operation(summary = "结束课堂")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PostMapping("/{id}/close")
    public Result close(@PathVariable Long id, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        Classroom row = classroomMapper.selectById(id);
        if (row == null) {
            return Result.error("课堂不存在，可能已经被删了");
        }
        if (!AuthUtil.user(request).userId().equals(row.getTeacherId())) {
            return Result.error("只能结自己建的课");
        }
        if (row.getStatus() != null && row.getStatus() == 0) {
            return Result.error("这堂课已经结课了");
        }
        row.setStatus(0);
        
        if (row.getEndDate() == null) {
            row.setEndDate(LocalDate.now());
        }
        classroomMapper.updateById(row);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", row.getId());
        data.put("status", row.getStatus());
        data.put("endDate", row.getEndDate());
        return Result.ok("已结课，课堂数据全部保留", data);
    }

    
    @Operation(summary = "重新开放课堂")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PostMapping("/{id}/reopen")
    public Result reopen(@PathVariable Long id, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        Classroom row = classroomMapper.selectById(id);
        if (row == null) {
            return Result.error("课堂不存在，可能已经被删了");
        }
        if (!AuthUtil.user(request).userId().equals(row.getTeacherId())) {
            return Result.error("只能操作自己建的课堂");
        }
        row.setStatus(1);
        classroomMapper.updateById(row);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", row.getId());
        data.put("status", row.getStatus());
        return Result.ok("已重新开课", data);
    }

    

    



    @Operation(summary = "删除课堂")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @DeleteMapping("/{id}")
    public Result delete(@PathVariable Long id, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        Classroom row = classroomMapper.selectById(id);
        if (row == null) {
            return Result.error("课堂不存在，可能已经被删了");
        }
        if (!AuthUtil.user(request).userId().equals(row.getTeacherId())) {
            return Result.error("只能删自己建的课堂");
        }

        long members = countMembers(id);
        long exercises = countExercises(id);
        long checkins = countCheckins(id);
        long answers = countAnswers(id);
        if (members + exercises + checkins + answers > 0) {
            return Result.error("这堂课已经有数据（成员 " + members + "、题目 " + exercises +
                    "、签到 " + checkins + "、答题 " + answers + "），只能结课，不能删除");
        }

        classroomMapper.deleteById(id);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", id);
        data.put("mode", "delete");
        return Result.ok("已删除", data);
    }

    

    
    @Operation(summary = "查看课堂统计")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/{id}/stats")
    public Result stats(@PathVariable Long id, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        Classroom row = classroomMapper.selectById(id);
        if (row == null) {
            return Result.error("课堂不存在，可能已经被删了");
        }
        if (!AuthUtil.user(request).userId().equals(row.getTeacherId())) {
            return Result.error("这不是你名下的课堂");
        }

        long members = countMembers(id);
        long exercises = countExercises(id);
        long checkins = countCheckins(id);
        long answers = countAnswers(id);
        double accuracy = accuracy(id);
        long homeworkCount = safeCount("select count(*) from homework where classroom_id = ?", id);
        long submitCount = safeCount("select count(*) from homework_submit s join homework h on s.homework_id = h.id where h.classroom_id = ?", id);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("classroomId", id);
        data.put("name", row.getName());
        data.put("code", row.getCode());
        data.put("status", row.getStatus());
        data.put("startDate", row.getStartDate());
        data.put("endDate", row.getEndDate());
        data.put("term", row.getTerm());
        data.put("joinMode", row.getJoinMode());
        data.put("memberCount", members);
        data.put("exerciseCount", exercises);
        data.put("checkinCount", checkins);
        data.put("answerCount", answers);
        
        data.put("interactCount", checkins + answers);
        data.put("accuracy", round1(accuracy));
        
        data.put("avgScore", round1(accuracy));
        
        data.put("checkinRate", members == 0 ? 0.0 : round1(Math.min(100.0, checkins * 100.0 / members)));
        data.put("homeworkCount", homeworkCount);
        data.put("homeworkSubmitCount", submitCount);
        return Result.ok(data);
    }

    
    @Operation(summary = "查看课堂点名册")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/{id}/roster")
    public Result roster(@PathVariable Long id, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        Classroom row = classroomMapper.selectById(id);
        if (row == null) {
            return Result.error("课堂不存在，可能已经被删了");
        }
        if (!AuthUtil.user(request).userId().equals(row.getTeacherId())) {
            return Result.error("这不是你名下的课堂");
        }

        String sql = "select m.user_id as userId, m.student_no as studentNo, m.role as role, " +
                "m.source as source, m.join_time as joinTime, u.real_name as realName, u.username as username, " +
                "(select count(*) from checkin c where c.classroom_id = m.classroom_id and c.student_id = m.user_id) as checkinCount " +
                "from classroom_member m left join user u on u.id = m.user_id " +
                "where m.classroom_id = ? order by m.id";
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql, id);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("classroomId", id);
        data.put("classroomName", row.getName());
        data.put("joinMode", row.getJoinMode());
        data.put("rows", rows);
        data.put("total", rows.size());
        return Result.ok(data);
    }

    

    
    @Operation(summary = "导出课堂台账")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping(value = "/export", produces = "text/csv;charset=UTF-8")
    public void export(@RequestParam(required = false) String keyword,
                       @RequestParam(required = false) Integer status,
                       @RequestParam(required = false) String term,
                       HttpServletRequest request,
                       HttpServletResponse response) throws IOException {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            response.setStatus(200);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"code\":400,\"msg\":\"" + denied.getMsg() + "\"}");
            return;
        }
        Long me = AuthUtil.user(request).userId();

        List<Classroom> rows = classroomMapper.selectList(buildQuery(me, keyword, status, term, "id", "desc"));
        fillTeacherNames(rows);
        fillStats(rows);

        response.setCharacterEncoding("UTF-8");
        response.setContentType("text/csv;charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment;filename=classroom-ledger-" + LocalDate.now() + ".csv");

        PrintWriter writer = response.getWriter();
        writer.write('\uFEFF');
        writer.write("课堂编号,课程名称,课堂口令,学期,开课日期,结课日期,状态,入课方式,成员数,题目数,签到人次,答题条数,平均分\r\n");
        for (Classroom row : rows) {
            List<String> cells = new ArrayList<>();
            cells.add(String.valueOf(row.getId()));
            cells.add(csv(row.getName()));
            cells.add(csv(row.getCode()));
            cells.add(csv(row.getTerm()));
            cells.add(row.getStartDate() == null ? "" : row.getStartDate().toString());
            cells.add(row.getEndDate() == null ? "" : row.getEndDate().toString());
            cells.add(row.getStatus() != null && row.getStatus() == 0 ? "已结课" : "进行中");
            cells.add(csv("free".equals(row.getJoinMode()) ? "自由加入" : "口令入课"));
            cells.add(String.valueOf(row.getMemberCount()));
            cells.add(String.valueOf(row.getExerciseCount()));
            cells.add(String.valueOf(row.getCheckinCount()));
            cells.add(String.valueOf(row.getAnswerCount()));
            cells.add(row.getAvgScore() == null ? "0" : String.valueOf(row.getAvgScore()));
            writer.write(String.join(",", cells) + "\r\n");
        }
        writer.flush();
    }

    

    @Operation(summary = "按口令查询课堂")
    @PreAuthorize("hasAnyRole('teacher','student','admin')")
    @GetMapping("/byCode")
    public Result byCode(@RequestParam(required = false) String code) {
        String normalized = trim(code).toUpperCase();
        if (normalized.isEmpty()) {
            return Result.error("课堂口令不能为空");
        }

        QueryWrapper<Classroom> wrapper = new QueryWrapper<>();
        wrapper.eq("code", normalized);
        List<Classroom> rows = classroomMapper.selectList(wrapper);

        if (rows.isEmpty()) {
            return Result.error("课堂口令不存在，检查一下再试");
        }

        Classroom row = rows.get(0);
        fillTeacherNames(rows);
        if (row.getStatus() != null && row.getStatus() == 0) {
            return Result.error("这堂课老师已经结课了，暂时不能签到");
        }
        return Result.ok(row);
    }

    

    
    private QueryWrapper<Classroom> buildQuery(Long teacherId, String keyword, Integer status,
                                               String term, String sortBy, String order) {
        QueryWrapper<Classroom> wrapper = new QueryWrapper<>();
        wrapper.eq("teacher_id", teacherId);
        String kw = trim(keyword);
        if (!kw.isEmpty()) {
            wrapper.and(w -> w.like("name", kw).or().like("code", kw));
        }
        if (status != null) {
            wrapper.eq("status", status);
        }
        String tm = trim(term);
        if (!tm.isEmpty()) {
            wrapper.like("term", tm);
        }
        String column = SORT_COLUMNS.getOrDefault(trim(sortBy), "id");
        boolean asc = "asc".equalsIgnoreCase(trim(order));
        wrapper.orderBy(true, asc, column);
        return wrapper;
    }

    private String checkDateRange(LocalDate start, LocalDate end) {
        if (start != null && end != null && end.isBefore(start)) {
            return "结课日期不能早于开课日期";
        }
        return null;
    }

    private String normalizeJoinMode(String raw) {
        String mode = trim(raw).toLowerCase();
        return JOIN_MODES.contains(mode) ? mode : "code";
    }

    private long countMembers(Long classroomId) {
        return safeCount("select count(*) from classroom_member where classroom_id = ?", classroomId);
    }

    private long countExercises(Long classroomId) {
        QueryWrapper<Exercise> wrapper = new QueryWrapper<>();
        wrapper.eq("classroom_id", classroomId);
        Long count = exerciseMapper.selectCount(wrapper);
        return count == null ? 0 : count;
    }

    private long countCheckins(Long classroomId) {
        QueryWrapper<Checkin> wrapper = new QueryWrapper<>();
        wrapper.eq("classroom_id", classroomId);
        Long count = checkinMapper.selectCount(wrapper);
        return count == null ? 0 : count;
    }

    
    private long countAnswers(Long classroomId) {
        return safeCount("select count(*) from answer a join exercise e on a.exercise_id = e.id " +
                "where e.classroom_id = ? and a.batch_id is null", classroomId);
    }

    private double accuracy(Long classroomId) {
        try {
            Map<String, Object> row = jdbcTemplate.queryForMap(
                    "select count(*) as total, sum(case when a.choose_option = e.answer then 1 else 0 end) as rightCount " +
                            "from answer a join exercise e on a.exercise_id = e.id where e.classroom_id = ? and a.batch_id is null", classroomId);
            long total = toLong(row.get("total"));
            long right = toLong(row.get("rightCount"));
            if (total <= 0) {
                return 0.0;
            }
            return right * 100.0 / total;
        } catch (Exception e) {
            return 0.0;
        }
    }

    private long safeCount(String sql, Long arg) {
        try {
            Map<String, Object> row = jdbcTemplate.queryForMap(sql, arg);
            if (row.isEmpty()) {
                return 0;
            }
            return toLong(row.values().iterator().next());
        } catch (Exception e) {
            return 0;
        }
    }

    private long toLong(Object value) {
        if (value == null) {
            return 0;
        }
        if (value instanceof Number n) {
            return n.longValue();
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private double round1(double value) {
        return Math.round(value * 10) / 10.0;
    }

    
    private void fillStats(List<Classroom> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        for (Classroom row : rows) {
            row.setMemberCount((int) countMembers(row.getId()));
            row.setExerciseCount((int) countExercises(row.getId()));
            row.setCheckinCount((int) countCheckins(row.getId()));
            row.setAnswerCount((int) countAnswers(row.getId()));
            row.setAvgScore(round1(accuracy(row.getId())));
        }
    }

    private String generateUniqueCode() {
        for (int i = 0; i < CODE_RETRY; i++) {
            String candidate = randomCode();
            QueryWrapper<Classroom> wrapper = new QueryWrapper<>();
            wrapper.eq("code", candidate);
            Long count = classroomMapper.selectCount(wrapper);
            if (count == null || count == 0) {
                return candidate;
            }
        }
        return null;
    }

    private String randomCode() {
        StringBuilder builder = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            int index = ThreadLocalRandom.current().nextInt(CODE_CHARS.length());
            builder.append(CODE_CHARS.charAt(index));
        }
        return builder.toString();
    }

    private void fillTeacherNames(List<Classroom> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        Set<Long> teacherIds = rows.stream()
                .map(Classroom::getTeacherId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (teacherIds.isEmpty()) {
            return;
        }

        Map<Long, String> names = new HashMap<>();
        for (User user : userMapper.selectBatchIds(teacherIds)) {
            names.put(user.getId(), displayName(user));
        }
        for (Classroom row : rows) {
            row.setTeacherName(names.getOrDefault(row.getTeacherId(), ""));
        }
    }

    private String displayName(User user) {
        if (user == null) {
            return "";
        }
        String realName = user.getRealName();
        return (realName == null || realName.trim().isEmpty()) ? user.getUsername() : realName.trim();
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }

    
    private String csv(String value) {
        String text = value == null ? "" : value;
        if (text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }
}
