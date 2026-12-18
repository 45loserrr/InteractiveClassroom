package com.classroom.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.classroom.common.AuthUtil;
import com.classroom.common.Result;
import com.classroom.entity.Classroom;
import com.classroom.entity.Exercise;
import com.classroom.entity.Homework;
import com.classroom.entity.HomeworkSubmit;
import com.classroom.mapper.ClassroomMapper;
import com.classroom.mapper.ExerciseMapper;
import com.classroom.mapper.HomeworkMapper;
import com.classroom.mapper.HomeworkSubmitMapper;
import com.classroom.session.LoginSessionRegistry;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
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
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 模块 26：作业发布与批改（M2 陈嘉）。
 *
 * 老师端
 *   POST   /api/homework                  发布作业（题目 + 截止时间 + 满分 + 附件要求）
 *   GET    /api/homework/list             作业列表：按课堂/状态/截止查询 + 排序，带提交率
 *   PUT    /api/homework/{id}             改标题/截止时间（往后改就是延长补交）/满分/附件要求
 *   POST   /api/homework/{id}/close       关闭作业（已提交的记录保留，不删除）
 *   POST   /api/homework/{id}/reopen      重新开放
 *   POST   /api/homework/{id}/reject      打回某学生重做
 *   POST   /api/homework/{id}/grade       批改打分 + 评语
 *   GET    /api/homework/{id}/detail      作业详情 + 全部提交与批注
 *   GET    /api/homework/stats            统计：提交率、按时率、均分、逐份明细
 *   GET    /api/homework/export           导出 CSV：type=ledger 台账 / type=score 成绩
 *
 * 学生端
 *   GET    /api/homework/student/list     我能看到的作业 + 我的提交状态
 *   POST   /api/homework/submit           提交作业，服务端自动判分
 */
@RestController
@RequestMapping("/api/homework")
@Tag(name = "作业管理", description = "作业发布、批改与学生提交")
@PreAuthorize("hasAnyRole('teacher','admin')")
public class HomeworkController {

    /** 前端可能传 "2026-12-15 23:59:59"、"2026-12-15 23:59"、"2026-12-15T23:59"、"2026-12-15" */
    private static final DateTimeFormatter OUT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final Set<String> SORT_KEYS = Set.of("id", "deadline", "createTime", "status", "submitRate");

    @Autowired
    private HomeworkMapper homeworkMapper;

    @Autowired
    private HomeworkSubmitMapper submitMapper;

    @Autowired
    private ClassroomMapper classroomMapper;

    @Autowired
    private ExerciseMapper exerciseMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // ================================================================ 老师端：发布

    @Operation(summary = "发布作业")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PostMapping
    public Result publish(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        Long me = AuthUtil.user(request).userId();

        Long classroomId = toLong(body.get("classroomId"));
        if (classroomId == null) {
            return Result.error("请选择课堂");
        }
        Classroom classroom = classroomMapper.selectById(classroomId);
        if (classroom == null) {
            return Result.error("课堂不存在，请刷新页面");
        }
        if (!me.equals(classroom.getTeacherId())) {
            return Result.error("只能在自己名下的课堂发布作业");
        }
        if (classroom.getStatus() != null && classroom.getStatus() == 0) {
            return Result.error("课堂已结课，请先重新开课再发布作业");
        }

        Long exerciseId = toLong(body.get("exerciseId"));
        if (exerciseId == null) {
            return Result.error("请选择作业题目");
        }
        Exercise exercise = exerciseMapper.selectById(exerciseId);
        if (exercise == null) {
            return Result.error("题目不存在，请刷新题库");
        }
        if (!classroomId.equals(exercise.getClassroomId())) {
            return Result.error("这道题不在当前课堂的题库里，请先到题库复制过来");
        }

        LocalDateTime deadline = parseTime(body.get("deadline"));
        if (deadline == null) {
            return Result.error("截止时间格式不对，例如 2026-12-15 23:59");
        }
        if (deadline.isBefore(LocalDateTime.now())) {
            return Result.error("截止时间不能早于现在");
        }

        int fullScore = (int) toLong(body.get("fullScore"));
        if (fullScore <= 0) {
            fullScore = 10;
        }
        if (fullScore > 100) {
            return Result.error("满分最多 100 分");
        }

        String title = trim(body.get("title"));
        if (title.isEmpty()) {
            title = exercise.getTitle();
            if (title.length() > 60) {
                title = title.substring(0, 60) + "…";
            }
        }
        if (title.length() > 200) {
            return Result.error("作业标题最多 200 个字");
        }

        String attachNote = trim(body.get("attachNote"));
        if (attachNote.length() > 500) {
            return Result.error("附件要求最多 500 个字");
        }

        Homework row = new Homework();
        row.setClassroomId(classroomId);
        row.setExerciseId(exerciseId);
        row.setTitle(title);
        row.setDeadline(deadline);
        row.setFullScore(fullScore);
        row.setAttachNote(attachNote.isEmpty() ? null : attachNote);
        row.setStatus(1);
        row.setCreateTime(LocalDateTime.now());
        homeworkMapper.insert(row);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", row.getId());
        data.put("classroomId", classroomId);
        data.put("deadline", deadline.format(OUT));
        data.put("fullScore", fullScore);
        return Result.ok("作业已发布", data);
    }

    // ================================================================ 老师端：列表

    @Operation(summary = "查询作业列表")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/list")
    public Result list(@RequestParam(required = false) Long classroomId,
                       @RequestParam(required = false) String keyword,
                       @RequestParam(required = false) Integer status,
                       @RequestParam(required = false) String deadlineState,
                       @RequestParam(required = false) String sortBy,
                       @RequestParam(required = false) String order,
                       HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        Long me = AuthUtil.user(request).userId();

        List<Classroom> classrooms = myClassrooms(me);
        if (classrooms.isEmpty()) {
            return Result.ok(new ArrayList<Map<String, Object>>());
        }
        Map<Long, Classroom> classroomById = new HashMap<>();
        List<Long> ids = new ArrayList<>();
        for (Classroom c : classrooms) {
            classroomById.put(c.getId(), c);
            ids.add(c.getId());
        }
        if (classroomId != null && !classroomById.containsKey(classroomId)) {
            return Result.error("这节课不在你名下");
        }

        QueryWrapper<Homework> wrapper = new QueryWrapper<>();
        if (classroomId != null) {
            wrapper.eq("classroom_id", classroomId);
        } else {
            wrapper.in("classroom_id", ids);
        }
        String kw = trim(keyword);
        if (!kw.isEmpty()) {
            wrapper.like("title", kw);
        }
        if (status != null) {
            wrapper.eq("status", status);
        }

        LocalDateTime now = LocalDateTime.now();
        String state = trim(deadlineState).toLowerCase();
        if ("overdue".equals(state)) {
            wrapper.lt("deadline", now);
        } else if ("open".equals(state)) {
            wrapper.ge("deadline", now);
        } else if ("soon".equals(state)) {
            // 三天内截止
            wrapper.between("deadline", now, now.plusDays(3));
        }

        String column = switch (trim(sortBy)) {
            case "deadline" -> "deadline";
            case "createTime" -> "create_time";
            case "status" -> "status";
            default -> "id";
        };
        boolean asc = "asc".equalsIgnoreCase(trim(order));
        wrapper.orderBy(true, asc, column);

        List<Homework> rows = homeworkMapper.selectList(wrapper);
        List<Map<String, Object>> data = new ArrayList<>();
        for (Homework row : rows) {
            data.add(toView(row, classroomById));
        }

        if ("submitRate".equals(trim(sortBy))) {
            boolean asc2 = "asc".equalsIgnoreCase(trim(order));
            data.sort((a, b) -> {
                double x = a.get("submitRate") == null ? 0 : ((Number) a.get("submitRate")).doubleValue();
                double y = b.get("submitRate") == null ? 0 : ((Number) b.get("submitRate")).doubleValue();
                return asc2 ? Double.compare(x, y) : Double.compare(y, x);
            });
        }
        return Result.ok(data);
    }

    // ================================================================ 老师端：改作业

    /** 改标题/截止时间/满分/附件要求。截止时间往后改就是「延长补交」。 */
    @Operation(summary = "修改作业")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PutMapping("/{id}")
    public Result update(@PathVariable Long id, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        Homework row = homeworkMapper.selectById(id);
        if (row == null) {
            return Result.error("作业不存在，可能已经被删了");
        }
        Classroom classroom = classroomMapper.selectById(row.getClassroomId());
        if (classroom == null || !AuthUtil.user(request).userId().equals(classroom.getTeacherId())) {
            return Result.error("只能改自己课堂的作业");
        }

        String previousDeadline = row.getDeadline() == null ? "" : row.getDeadline().format(OUT);

        String title = trim(body.get("title"));
        if (!title.isEmpty()) {
            if (title.length() > 200) {
                return Result.error("作业标题最多 200 个字");
            }
            row.setTitle(title);
        }

        if (body.get("deadline") != null) {
            LocalDateTime deadline = parseTime(body.get("deadline"));
            if (deadline == null) {
                return Result.error("截止时间格式不对，例如 2026-12-15 23:59");
            }
            row.setDeadline(deadline);
        }

        if (body.get("fullScore") != null) {
            int fullScore = (int) toLong(body.get("fullScore"));
            if (fullScore <= 0 || fullScore > 100) {
                return Result.error("满分要在 1 到 100 之间");
            }
            row.setFullScore(fullScore);
        }

        if (body.get("attachNote") != null) {
            String attachNote = trim(body.get("attachNote"));
            if (attachNote.length() > 500) {
                return Result.error("附件要求最多 500 个字");
            }
            row.setAttachNote(attachNote.isEmpty() ? null : attachNote);
        }

        homeworkMapper.updateById(row);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", row.getId());
        data.put("deadline", row.getDeadline() == null ? "" : row.getDeadline().format(OUT));
        data.put("previousDeadline", previousDeadline);
        boolean extended = row.getDeadline() != null
                && !previousDeadline.isEmpty()
                && row.getDeadline().format(OUT).compareTo(previousDeadline) > 0;
        data.put("extended", extended);
        return Result.ok(extended ? "已延长截止时间，迟交的同学可以继续提交" : "修改成功", data);
    }

    @Operation(summary = "关闭作业")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PostMapping("/{id}/close")
    public Result close(@PathVariable Long id, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        Homework row = ownedHomework(id, request);
        if (row == null) {
            return Result.error("作业不存在，或者不是你课堂里的作业");
        }
        if (row.getStatus() != null && row.getStatus() == 2) {
            return Result.error("这份作业已经关闭了");
        }
        row.setStatus(2);
        homeworkMapper.updateById(row);
        return Result.ok("已关闭，已提交的作业和成绩都保留", Map.of("id", id, "status", 2));
    }

    @Operation(summary = "重新开放作业")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PostMapping("/{id}/reopen")
    public Result reopen(@PathVariable Long id, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        Homework row = ownedHomework(id, request);
        if (row == null) {
            return Result.error("作业不存在，或者不是你课堂里的作业");
        }
        row.setStatus(1);
        homeworkMapper.updateById(row);
        return Result.ok("已重新开放", Map.of("id", id, "status", 1));
    }

    /**
     * 删作业：只有「一个人都没提交」的作业才允许真删，有人交过只能关闭。
     */
    @Operation(summary = "删除作业")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @DeleteMapping("/{id}")
    public Result delete(@PathVariable Long id, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        Homework row = ownedHomework(id, request);
        if (row == null) {
            return Result.error("作业不存在，或者不是你课堂里的作业");
        }
        QueryWrapper<HomeworkSubmit> wrapper = new QueryWrapper<>();
        wrapper.eq("homework_id", id);
        Long submitCount = submitMapper.selectCount(wrapper);
        long count = submitCount == null ? 0 : submitCount;
        if (count > 0) {
            return Result.error("已经有 " + count + " 位同学提交，这份作业只能关闭，不能删除");
        }
        homeworkMapper.deleteById(id);
        return Result.ok("已删除", Map.of("id", id, "submitCount", 0));
    }

    // ================================================================ 老师端：打回 / 批改

    /** 打回重做：状态置 2，学生可以重新提交（成绩先清零，等重交后重新判分）。 */
    @Operation(summary = "打回作业提交")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PostMapping("/{id}/reject")
    public Result reject(@PathVariable Long id, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        Homework homework = ownedHomework(id, request);
        if (homework == null) {
            return Result.error("作业不存在，或者不是你课堂里的作业");
        }
        Long studentId = toLong(body.get("studentId"));
        if (studentId == null) {
            return Result.error("请指定要打回的同学");
        }
        HomeworkSubmit submit = findSubmit(id, studentId);
        if (submit == null) {
            return Result.error("这位同学还没有提交");
        }
        submit.setStatus(2);
        String reason = trim(body.get("comment"));
        submit.setComment(reason.isEmpty() ? "请重做后再提交" : reason);
        submitMapper.updateById(submit);
        return Result.ok("已打回，该同学可以重新提交", Map.of("homeworkId", id, "studentId", studentId));
    }

    /** 批改：老师给分 + 评语。分数为空时不改分，只写评语。 */
    @Operation(summary = "批改作业")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PostMapping("/{id}/grade")
    public Result grade(@PathVariable Long id, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        Homework homework = ownedHomework(id, request);
        if (homework == null) {
            return Result.error("作业不存在，或者不是你课堂里的作业");
        }
        Long studentId = toLong(body.get("studentId"));
        if (studentId == null) {
            return Result.error("请指定要批改的同学");
        }
        HomeworkSubmit submit = findSubmit(id, studentId);
        if (submit == null) {
            return Result.error("这位同学还没有提交");
        }
        if (submit.getStatus() != null && submit.getStatus() == 2) {
            return Result.error("这份提交已被打回，等同学重交后再批改");
        }

        if (body.get("score") != null && !trim(body.get("score")).isEmpty()) {
            int score = (int) toLong(body.get("score"));
            int full = homework.getFullScore() == null ? 10 : homework.getFullScore();
            if (score < 0 || score > full) {
                return Result.error("分数要在 0 到 " + full + " 之间");
            }
            submit.setScore(score);
        }
        if (body.get("comment") != null) {
            String comment = trim(body.get("comment"));
            if (comment.length() > 500) {
                return Result.error("评语最多 500 个字");
            }
            submit.setComment(comment.isEmpty() ? null : comment);
        }
        submit.setStatus(1);
        submitMapper.updateById(submit);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("homeworkId", id);
        data.put("studentId", studentId);
        data.put("score", submit.getScore());
        data.put("comment", submit.getComment());
        return Result.ok("批改完成", data);
    }

    // ================================================================ 老师端：详情 / 统计

    @Operation(summary = "查看作业详情")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/{id}/detail")
    public Result detail(@PathVariable Long id, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        Homework row = ownedHomework(id, request);
        if (row == null) {
            return Result.error("作业不存在，或者不是你课堂里的作业");
        }

        Classroom classroom = classroomMapper.selectById(row.getClassroomId());
        Exercise exercise = exerciseMapper.selectById(row.getExerciseId());

        String sql = "select s.id as id, s.student_id as studentId, s.choose_option as chooseOption, " +
                "s.score as score, s.comment as comment, s.submit_time as submitTime, s.late as late, s.status as status, " +
                "u.real_name as realName, u.username as username, m.student_no as studentNo " +
                "from homework_submit s left join user u on u.id = s.student_id " +
                "left join classroom_member m on m.classroom_id = ? and m.user_id = s.student_id " +
                "where s.homework_id = ? order by s.submit_time";
        List<Map<String, Object>> submits = jdbcTemplate.queryForList(sql, row.getClassroomId(), id);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("homework", row);
        data.put("classroomName", classroom == null ? "" : classroom.getName());
        data.put("exerciseTitle", exercise == null ? "" : exercise.getTitle());
        data.put("exerciseOptions", exercise == null ? "" : exercise.getOptions());
        data.put("exerciseAnswer", exercise == null ? "" : exercise.getAnswer());
        data.put("exerciseAnalysis", exercise == null ? "" : exercise.getAnalysis());
        data.put("submits", submits);
        data.put("submitCount", submits.size());
        data.put("memberCount", countMembers(row.getClassroomId()));
        return Result.ok(data);
    }

    @Operation(summary = "查看作业统计")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/stats")
    public Result stats(@RequestParam(required = false) Long classroomId, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        Long me = AuthUtil.user(request).userId();

        List<Classroom> classrooms = myClassrooms(me);
        List<Long> ids = new ArrayList<>();
        Map<Long, Classroom> classroomById = new HashMap<>();
        for (Classroom c : classrooms) {
            ids.add(c.getId());
            classroomById.put(c.getId(), c);
        }
        if (ids.isEmpty()) {
            return Result.ok(new LinkedHashMap<String, Object>());
        }

        Long target = (classroomId != null && classroomById.containsKey(classroomId)) ? classroomId : null;
        QueryWrapper<Homework> wrapper = new QueryWrapper<>();
        if (target != null) {
            wrapper.eq("classroom_id", target);
        } else {
            wrapper.in("classroom_id", ids);
        }
        List<Homework> homeworks = homeworkMapper.selectList(wrapper);

        long total = homeworks.size();
        long open = 0;
        long closed = 0;
        long submitTotal = 0;
        long lateTotal = 0;
        double scoreSum = 0;
        long scoredCount = 0;
        double possibleTotal = 0;

        List<Map<String, Object>> items = new ArrayList<>();
        for (Homework homework : homeworks) {
            if (homework.getStatus() != null && homework.getStatus() == 2) {
                closed++;
            } else {
                open++;
            }
            int members = countMembers(homework.getClassroomId());
            String aggSql = "select count(*) as n, sum(late) as lateN, sum(score) as scoreSum, " +
                    "sum(case when score is not null then 1 else 0 end) as scoredN " +
                    "from homework_submit where homework_id = ?";
            Map<String, Object> agg = jdbcTemplate.queryForMap(aggSql, homework.getId());
            long submits = toLong(agg.get("n"));
            long lateN = toLong(agg.get("lateN"));
            double sum = toDouble(agg.get("scoreSum"));
            long scored = toLong(agg.get("scoredN"));

            submitTotal += submits;
            lateTotal += lateN;
            scoreSum += sum;
            scoredCount += scored;
            // 应提交份数 = 成员数 × 作业份数，提交率 = 实交 / 应交
            possibleTotal += members;

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", homework.getId());
            item.put("title", homework.getTitle());
            item.put("classroomName", classroomById.get(homework.getClassroomId()) == null ? ""
                    : classroomById.get(homework.getClassroomId()).getName());
            item.put("deadline", homework.getDeadline() == null ? "" : homework.getDeadline().format(OUT));
            item.put("status", homework.getStatus());
            item.put("fullScore", homework.getFullScore());
            item.put("memberCount", members);
            item.put("submitCount", submits);
            item.put("submitRate", members == 0 ? 0.0 : round1(submits * 100.0 / members));
            item.put("onTimeRate", submits == 0 ? 0.0 : round1((submits - lateN) * 100.0 / submits));
            item.put("avgScore", scored == 0 ? 0.0 : round1(sum / scored));
            items.add(item);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("scope", target == null ? "全部课堂" : classroomById.get(target).getName());
        data.put("homeworkTotal", total);
        data.put("openCount", open);
        data.put("closedCount", closed);
        data.put("submitTotal", submitTotal);
        data.put("lateTotal", lateTotal);
        data.put("submitRate", possibleTotal == 0 ? 0.0 : round1(submitTotal * 100.0 / possibleTotal));
        data.put("onTimeRate", submitTotal == 0 ? 0.0 : round1((submitTotal - lateTotal) * 100.0 / submitTotal));
        data.put("avgScore", scoredCount == 0 ? 0.0 : round1(scoreSum / scoredCount));
        data.put("items", items);
        return Result.ok(data);
    }

    // ================================================================ 导出 CSV

    /**
     * 导出作业数据。type=ledger 作业台账（一行一份作业）；type=score 成绩单（一行一位同学的提交）。
     */
    @Operation(summary = "导出作业数据")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping(value = "/export", produces = "text/csv;charset=UTF-8")
    public void export(@RequestParam(required = false) Long classroomId,
                       @RequestParam(required = false) Integer status,
                       @RequestParam(required = false, defaultValue = "ledger") String type,
                       HttpServletRequest request,
                       HttpServletResponse response) throws IOException {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"code\":400,\"msg\":\"" + denied.getMsg() + "\"}");
            return;
        }
        Long me = AuthUtil.user(request).userId();

        List<Classroom> classrooms = myClassrooms(me);
        Map<Long, Classroom> classroomById = new HashMap<>();
        List<Long> ids = new ArrayList<>();
        for (Classroom c : classrooms) {
            classroomById.put(c.getId(), c);
            ids.add(c.getId());
        }

        response.setCharacterEncoding("UTF-8");
        response.setContentType("text/csv;charset=UTF-8");

        String mode = trim(type).toLowerCase();
        boolean scoreMode = "score".equals(mode);
        response.setHeader("Content-Disposition", "attachment;filename=homework-" +
                (scoreMode ? "score" : "ledger") + "-" + LocalDate.now() + ".csv");

        PrintWriter writer = response.getWriter();
        writer.write('\uFEFF');

        if (ids.isEmpty()) {
            writer.write(scoreMode ? "作业id,作业标题,学生,学号,选项,得分,是否迟交,提交时间,状态,评语\r\n"
                    : "作业id,课堂,作业标题,截止时间,满分,状态,成员数,提交数,提交率,均分\r\n");
            writer.flush();
            return;
        }

        QueryWrapper<Homework> wrapper = new QueryWrapper<>();
        if (classroomId != null && classroomById.containsKey(classroomId)) {
            wrapper.eq("classroom_id", classroomId);
        } else {
            wrapper.in("classroom_id", ids);
        }
        if (status != null) {
            wrapper.eq("status", status);
        }
        wrapper.orderByAsc("id");
        List<Homework> homeworks = homeworkMapper.selectList(wrapper);

        if (!scoreMode) {
            writer.write("作业id,课堂,作业标题,截止时间,满分,状态,成员数,提交数,提交率,均分\r\n");
            for (Homework homework : homeworks) {
                int members = countMembers(homework.getClassroomId());
                Map<String, Object> agg = jdbcTemplate.queryForMap(
                        "select count(*) as n, sum(score) as scoreSum, sum(case when score is not null then 1 else 0 end) as scoredN " +
                                "from homework_submit where homework_id = ?", homework.getId());
                long submits = toLong(agg.get("n"));
                long scored = toLong(agg.get("scoredN"));
                double sum = toDouble(agg.get("scoreSum"));
                List<String> cells = new ArrayList<>();
                cells.add(String.valueOf(homework.getId()));
                Classroom c = classroomById.get(homework.getClassroomId());
                cells.add(csv(c == null ? "" : c.getName()));
                cells.add(csv(homework.getTitle()));
                cells.add(homework.getDeadline() == null ? "" : homework.getDeadline().format(OUT));
                cells.add(String.valueOf(homework.getFullScore()));
                cells.add(homework.getStatus() != null && homework.getStatus() == 2 ? "已关闭" : "进行中");
                cells.add(String.valueOf(members));
                cells.add(String.valueOf(submits));
                cells.add(members == 0 ? "0" : String.valueOf(round1(submits * 100.0 / members)));
                cells.add(scored == 0 ? "0" : String.valueOf(round1(sum / scored)));
                writer.write(String.join(",", cells) + "\r\n");
            }
            writer.flush();
            return;
        }

        writer.write("作业id,作业标题,学生,学号,选项,得分,是否迟交,提交时间,状态,评语\r\n");
        for (Homework homework : homeworks) {
            String sql = "select s.student_id as studentId, s.choose_option as chooseOption, s.score as score, " +
                    "s.late as late, s.submit_time as submitTime, s.status as status, s.comment as comment, " +
                    "u.real_name as realName, u.username as username, m.student_no as studentNo " +
                    "from homework_submit s left join user u on u.id = s.student_id " +
                    "left join classroom_member m on m.classroom_id = ? and m.user_id = s.student_id " +
                    "where s.homework_id = ? order by s.submit_time";
            List<Map<String, Object>> submits = jdbcTemplate.queryForList(sql, homework.getClassroomId(), homework.getId());
            for (Map<String, Object> submit : submits) {
                List<String> cells = new ArrayList<>();
                cells.add(String.valueOf(homework.getId()));
                cells.add(csv(homework.getTitle()));
                Object realName = submit.get("realName");
                Object username = submit.get("username");
                cells.add(csv(realName == null ? String.valueOf(username) : String.valueOf(realName)));
                cells.add(csv(String.valueOf(submit.get("studentNo") == null ? "" : submit.get("studentNo"))));
                cells.add(csv(String.valueOf(submit.get("chooseOption"))));
                cells.add(String.valueOf(submit.get("score") == null ? "" : submit.get("score")));
                cells.add(toLong(submit.get("late")) == 1 ? "迟交" : "按时");
                cells.add(String.valueOf(submit.get("submitTime")).replace('T', ' '));
                long st = toLong(submit.get("status"));
                cells.add(st == 2 ? "已打回" : (st == 1 ? "已批改" : "待批改"));
                cells.add(csv(String.valueOf(submit.get("comment") == null ? "" : submit.get("comment"))));
                writer.write(String.join(",", cells) + "\r\n");
            }
        }
        writer.flush();
    }

    // ================================================================ 学生端

    /** 学生能看到自己课堂的作业，以及自己的提交状态。 */
    @Operation(summary = "查看学生作业列表")
    @PreAuthorize("hasAnyRole('student','admin')")
    @GetMapping("/student/list")
    public Result studentList(@RequestParam(required = false) Long classroomId, HttpServletRequest request) {
        LoginSessionRegistry.SessionUser me = AuthUtil.user(request);
        if (me == null) {
            return Result.error("请先登录");
        }

        QueryWrapper<Classroom> cw = new QueryWrapper<>();
        cw.eq("status", 1);
        if (classroomId != null) {
            cw.eq("id", classroomId);
        }
        List<Classroom> classrooms = classroomMapper.selectList(cw);

        List<Map<String, Object>> data = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();
        for (Classroom classroom : classrooms) {
            if (!isMember(classroom, me.userId())) {
                continue;
            }
            QueryWrapper<Homework> wrapper = new QueryWrapper<>();
            wrapper.eq("classroom_id", classroom.getId());
            wrapper.orderByAsc("deadline");
            List<Homework> homeworks = homeworkMapper.selectList(wrapper);
            for (Homework homework : homeworks) {
                HomeworkSubmit submit = findSubmit(homework.getId(), me.userId());
                Exercise homeworkExercise = homework.getExerciseId() == null ? null
                        : exerciseMapper.selectById(homework.getExerciseId());
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", homework.getId());
                item.put("classroomId", classroom.getId());
                item.put("classroomName", classroom.getName());
                item.put("title", homework.getTitle());
                // 给微信小程序学生端展示题干与选项（作业本质是一道 A-D 客观题）
                item.put("exerciseId", homework.getExerciseId());
                item.put("questionTitle", homeworkExercise == null ? "" : homeworkExercise.getTitle());
                item.put("options", homeworkExercise == null ? "" : homeworkExercise.getOptions());
                item.put("deadline", homework.getDeadline() == null ? "" : homework.getDeadline().format(OUT));
                item.put("fullScore", homework.getFullScore());
                item.put("attachNote", homework.getAttachNote());
                item.put("status", homework.getStatus());
                item.put("overdue", homework.getDeadline() != null && homework.getDeadline().isBefore(now));
                item.put("submitted", submit != null);
                if (submit != null) {
                    Map<String, Object> mine = new LinkedHashMap<>();
                    mine.put("chooseOption", submit.getChooseOption());
                    mine.put("score", submit.getScore());
                    mine.put("comment", submit.getComment());
                    mine.put("late", submit.getLate());
                    mine.put("status", submit.getStatus());
                    mine.put("submitTime", submit.getSubmitTime() == null ? "" : submit.getSubmitTime().format(OUT));
                    mine.put("canResubmit", submit.getStatus() != null && submit.getStatus() == 2);
                    item.put("mine", mine);
                }
                data.add(item);
            }
        }
        return Result.ok(data);
    }

    /**
     * 学生提交作业。服务端自动判分：与题目 answer 比对，对了给满分，错了给 0 分。
     * 被打回（status=2）的记录允许覆盖重交。
     */
    @Operation(summary = "提交作业")
    @PreAuthorize("hasAnyRole('student','admin')")
    @PostMapping("/submit")
    @Transactional(rollbackFor = Exception.class)
    public Result submit(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        LoginSessionRegistry.SessionUser me = AuthUtil.user(request);
        if (me == null) {
            return Result.error("请先登录");
        }

        Long homeworkId = toLong(body.get("homeworkId"));
        if (homeworkId == null) {
            return Result.error("请指定作业");
        }
        String option = trim(body.get("chooseOption")).toUpperCase();
        if (option.isEmpty()) {
            return Result.error("请选择答案");
        }
        if (!"ABCD".contains(option) || option.length() != 1) {
            return Result.error("答案只能是 A、B、C、D");
        }

        Homework homework = homeworkMapper.selectById(homeworkId);
        if (homework == null) {
            return Result.error("作业不存在");
        }
        if (homework.getStatus() != null && homework.getStatus() == 2) {
            return Result.error("老师已关闭这份作业，不能再提交");
        }
        Classroom classroom = classroomMapper.selectById(homework.getClassroomId());
        if (classroom == null) {
            return Result.error("作业所属课堂已不存在");
        }
        if (!isMember(classroom, me.userId())) {
            return Result.error("你还没有加入「" + classroom.getName() + "」，请先用课堂口令加入");
        }

        Exercise exercise = exerciseMapper.selectById(homework.getExerciseId());
        if (exercise == null) {
            return Result.error("作业题目已被删除，请联系老师");
        }

        HomeworkSubmit existing = findSubmit(homeworkId, me.userId());
        LocalDateTime now = LocalDateTime.now();
        boolean late = homework.getDeadline() != null && now.isAfter(homework.getDeadline());
        boolean right = option.equalsIgnoreCase(trim(exercise.getAnswer()));
        int full = homework.getFullScore() == null ? 10 : homework.getFullScore();
        int score = right ? full : 0;

        HomeworkSubmit row = existing == null ? new HomeworkSubmit() : existing;
        if (existing != null) {
            if (existing.getStatus() == null || existing.getStatus() != 2) {
                return Result.error("你已经提交过这份作业了，老师打回后可以重交");
            }
        }
        row.setHomeworkId(homeworkId);
        row.setStudentId(me.userId());
        row.setChooseOption(option);
        row.setScore(score);
        row.setComment(null);
        row.setSubmitTime(now);
        row.setLate(late ? 1 : 0);
        row.setStatus(1);

        if (existing == null) {
            submitMapper.insert(row);
        } else {
            submitMapper.updateById(row);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("homeworkId", homeworkId);
        data.put("chooseOption", option);
        data.put("score", score);
        data.put("fullScore", full);
        data.put("right", right);
        data.put("late", late);
        return Result.ok(late ? "已提交（迟交，已记录）" : "提交成功，得分 " + score + " 分", data);
    }

    // ================================================================ 私有工具

    private List<Classroom> myClassrooms(Long teacherId) {
        QueryWrapper<Classroom> wrapper = new QueryWrapper<>();
        wrapper.eq("teacher_id", teacherId);
        wrapper.orderByAsc("id");
        return classroomMapper.selectList(wrapper);
    }

    /** 取自己名下的作业，不是自己的返回 null */
    private Homework ownedHomework(Long id, HttpServletRequest request) {
        Homework homework = homeworkMapper.selectById(id);
        if (homework == null) {
            return null;
        }
        Classroom classroom = classroomMapper.selectById(homework.getClassroomId());
        if (classroom == null) {
            return null;
        }
        LoginSessionRegistry.SessionUser me = AuthUtil.user(request);
        if (me == null || !me.userId().equals(classroom.getTeacherId())) {
            return null;
        }
        return homework;
    }

    private HomeworkSubmit findSubmit(Long homeworkId, Long studentId) {
        QueryWrapper<HomeworkSubmit> wrapper = new QueryWrapper<>();
        wrapper.eq("homework_id", homeworkId);
        wrapper.eq("student_id", studentId);
        List<HomeworkSubmit> rows = submitMapper.selectList(wrapper);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private int countMembers(Long classroomId) {
        try {
            Map<String, Object> row = jdbcTemplate.queryForMap(
                    "select count(*) from classroom_member where classroom_id = ?", classroomId);
            return (int) toLong(row.values().iterator().next());
        } catch (Exception e) {
            return 0;
        }
    }

    /** 成员判定：在 classroom_member 里，或者课堂允许自由加入 */
    private boolean isMember(Classroom classroom, Long userId) {
        try {
            Map<String, Object> row = jdbcTemplate.queryForMap(
                    "select count(*) from classroom_member where classroom_id = ? and user_id = ?",
                    classroom.getId(), userId);
            if (toLong(row.values().iterator().next()) > 0) {
                return true;
            }
        } catch (Exception e) {
            // 表还没建好时按自由加入处理，避免演示时直接报错
        }
        return "free".equalsIgnoreCase(classroom.getJoinMode());
    }

    /** 列表里的展示对象：作业本体 + 课堂名 + 提交统计 */
    private Map<String, Object> toView(Homework row, Map<Long, Classroom> classroomById) {
        Classroom classroom = classroomById.get(row.getClassroomId());
        Exercise exercise = exerciseMapper.selectById(row.getExerciseId());
        int members = countMembers(row.getClassroomId());

        Map<String, Object> agg;
        try {
            agg = jdbcTemplate.queryForMap("select count(*) as n, sum(late) as lateN, sum(score) as scoreSum, " +
                    "sum(case when score is not null then 1 else 0 end) as scoredN " +
                    "from homework_submit where homework_id = ?", row.getId());
        } catch (Exception e) {
            agg = new HashMap<>();
        }
        long submits = toLong(agg.get("n"));
        long lateN = toLong(agg.get("lateN"));
        double sum = toDouble(agg.get("scoreSum"));
        long scored = toLong(agg.get("scoredN"));

        Map<String, Object> item = new LinkedHashMap<>();        item.put("id", row.getId());
        item.put("classroomId", row.getClassroomId());
        item.put("classroomName", classroom == null ? "" : classroom.getName());
        item.put("exerciseId", row.getExerciseId());
        item.put("exerciseTitle", exercise == null ? "" : exercise.getTitle());
        item.put("title", row.getTitle());
        item.put("deadline", row.getDeadline() == null ? "" : row.getDeadline().format(OUT));
        item.put("fullScore", row.getFullScore());
        item.put("attachNote", row.getAttachNote());
        item.put("status", row.getStatus());
        item.put("createTime", row.getCreateTime() == null ? "" : row.getCreateTime().format(OUT));
        item.put("memberCount", members);
        item.put("submitCount", submits);
        item.put("submitRate", members == 0 ? 0.0 : round1(submits * 100.0 / members));
        item.put("onTimeRate", submits == 0 ? 0.0 : round1((submits - lateN) * 100.0 / submits));
        item.put("avgScore", scored == 0 ? 0.0 : round1(sum / scored));
        item.put("overdue", row.getDeadline() != null && row.getDeadline().isBefore(LocalDateTime.now()));
        return item;
    }

    /**
     * 把前端传来的时间字符串解析成 LocalDateTime。
     * 支持的写法：2026-12-15 23:59:59 / 2026-12-15 23:59 / 2026-12-15T23:59 / 2026-12-15（按当天 0 点）。
     */
    private LocalDateTime parseTime(Object value) {
        String text = trim(value).replace('T', ' ');
        if (text.isEmpty()) {
            return null;
        }
        Matcher matcher = Pattern.compile(
                "(\\d{4})-(\\d{1,2})-(\\d{1,2})(?:\\s+(\\d{1,2}):(\\d{1,2})(?::(\\d{1,2}))?)?").matcher(text);
        if (!matcher.find()) {
            return null;
        }
        try {
            int year = Integer.parseInt(matcher.group(1));
            int month = Integer.parseInt(matcher.group(2));
            int day = Integer.parseInt(matcher.group(3));
            int hour = matcher.group(4) == null ? 0 : Integer.parseInt(matcher.group(4));
            int minute = matcher.group(5) == null ? 0 : Integer.parseInt(matcher.group(5));
            int second = matcher.group(6) == null ? 0 : Integer.parseInt(matcher.group(6));
            return LocalDateTime.of(year, month, day, hour, minute, second);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private String trim(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }

    private long toLong(Object value) {
        if (value == null) {
            return 0;
        }
        if (value instanceof Number n) {
            return n.longValue();
        }
        String text = String.valueOf(value).trim();
        if (text.isEmpty()) {
            return 0;
        }
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private double toDouble(Object value) {
        if (value == null) {
            return 0.0;
        }
        if (value instanceof Number n) {
            return n.doubleValue();
        }
        try {
            return Double.parseDouble(String.valueOf(value));
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    private double round1(double value) {
        return Math.round(value * 10) / 10.0;
    }

    private String csv(String value) {
        String text = value == null ? "" : value;
        if (text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }
}
