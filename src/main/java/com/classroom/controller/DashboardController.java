package com.classroom.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.classroom.common.AuthUtil;
import com.classroom.common.Result;
import com.classroom.entity.Answer;
import com.classroom.entity.Checkin;
import com.classroom.entity.Classroom;
import com.classroom.entity.Exercise;
import com.classroom.entity.User;
import com.classroom.mapper.AnswerMapper;
import com.classroom.mapper.CheckinMapper;
import com.classroom.mapper.ClassroomMapper;
import com.classroom.mapper.ExerciseMapper;
import com.classroom.mapper.UserMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 模块 30：教学数据总览与学情分析。
 * 不新建表，把已有 5 张业务表的数据聚合起来。
 * - GET /api/dashboard/overview  指标卡 + 预警 + 趋势 + 各题正确率 + 选项分布
 * - GET /api/dashboard/students  学生画像（强弱项/活跃度/风险标记）
 * - GET /api/dashboard/export    看板数据导出 CSV
 *
 * 口径说明（答辩可以直接念）：
 *   签到率   = 本课堂已签到人数 / 系统学生总数
 *   参与度   = 本课堂答过题的人数 / 系统学生总数
 *   完成率   = 本课堂答过题的人数 / 本课堂已签到人数
 *   正确率   = 答对次数 / 答题总次数
 */
@RestController
@RequestMapping("/api/dashboard")
@Tag(name = "教学看板", description = "教学数据总览与学生学情分析")
@PreAuthorize("hasAnyRole('teacher','admin')")
public class DashboardController {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    @Autowired private ClassroomMapper classroomMapper;
    @Autowired private UserMapper       userMapper;
    @Autowired private CheckinMapper    checkinMapper;
    @Autowired private ExerciseMapper   exerciseMapper;
    @Autowired private AnswerMapper     answerMapper;

    /** 总览看板：一次请求把页面要画的东西全带上，前端不用拼来拼去 */
    @Operation(summary = "查看教学总览")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/overview")
    public Result overview(@RequestParam Long classroomId) {
        Classroom classroom = classroomMapper.selectById(classroomId);
        if (classroom == null) return Result.error("课堂不存在");

        List<User> students = userMapper.selectList(
            new LambdaQueryWrapper<User>().eq(User::getRole, "student"));
        List<Checkin> checkins = checkinMapper.selectList(
            new LambdaQueryWrapper<Checkin>().eq(Checkin::getClassroomId, classroomId));
        List<Exercise> exercises = exerciseMapper.selectList(
            new LambdaQueryWrapper<Exercise>().eq(Exercise::getClassroomId, classroomId));
        List<Answer> answers = answersOf(exercises);

        int studentCount = students.size();
        int checkinCount = (int) checkins.stream().map(Checkin::getStudentId).distinct().count();
        int answerStudentCount = (int) answers.stream().map(Answer::getStudentId).distinct().count();
        int correctCount = countCorrect(answers, exercises);

        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("classroomName", classroom.getName());
        metrics.put("classroomCode", classroom.getCode());
        metrics.put("studentCount", studentCount);
        metrics.put("checkinCount", checkinCount);
        metrics.put("answerCount", answers.size());
        metrics.put("correctCount", correctCount);
        metrics.put("checkinRate", percent(checkinCount, studentCount));
        metrics.put("participationRate", percent(answerStudentCount, studentCount));
        metrics.put("completionRate", percent(answerStudentCount, checkinCount));
        metrics.put("correctRate", percent(correctCount, answers.size()));
        metrics.put("exerciseCount", exercises.size());

        // 预警：低于阈值就提示，纯前端文案，不做短信邮件
        List<String> warnings = new ArrayList<>();
        int checkinRate = percent(checkinCount, studentCount);
        int correctRate = percent(correctCount, answers.size());
        if (studentCount == 0) warnings.add("系统还没有学生账号，先让学生注册。");
        if (checkinRate < 60) warnings.add("签到率 " + checkinRate + "% 低于 60%，记得提醒未签到同学。");
        if (correctRate < 60 && !answers.isEmpty()) {
            warnings.add("正确率 " + correctRate + "% 低于 60%，建议重讲错题。");
        }
        if (answerStudentCount < checkinCount) {
            warnings.add("已签到但没答题的有 " + (checkinCount - answerStudentCount) + " 人。");
        }
        if (exercises.isEmpty()) warnings.add("本课堂还没有发题，先去发题页发布题目。");

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("metrics", metrics);
        data.put("warnings", warnings);
        data.put("checkinTrend", checkinTrend(checkins));
        data.put("exerciseRates", exerciseRates(answers, exercises));
        data.put("optionCount", optionCount(answers));
        return Result.ok(data);
    }

    /** 学生画像：强项/弱项按题目对错给，活跃度=签到次数+答题次数 */
    @Operation(summary = "查看学生学情画像")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/students")
    public Result students(@RequestParam Long classroomId) {
        if (classroomMapper.selectById(classroomId) == null) return Result.error("课堂不存在");

        List<User> users = userMapper.selectList(null);
        Map<Long, String> names = new HashMap<>();
        for (User u : users) {
            names.put(u.getId(), u.getRealName() == null ? u.getUsername() : u.getRealName());
        }

        List<Checkin> checkins = checkinMapper.selectList(
            new LambdaQueryWrapper<Checkin>().eq(Checkin::getClassroomId, classroomId));
        List<Exercise> exercises = exerciseMapper.selectList(
            new LambdaQueryWrapper<Exercise>().eq(Exercise::getClassroomId, classroomId));
        List<Answer> answers = answersOf(exercises);

        Map<Long, String> rightByExercise = new HashMap<>();
        Map<Long, String> titleByExercise = new HashMap<>();
        for (Exercise e : exercises) {
            rightByExercise.put(e.getId(), e.getAnswer() == null ? "" : e.getAnswer().trim().toUpperCase());
            titleByExercise.put(e.getId(), e.getTitle() == null ? "" : e.getTitle());
        }

        Map<Long, Integer> checkinTimes = new HashMap<>();
        Map<Long, LocalDate> lastCheckin = new HashMap<>();
        for (Checkin c : checkins) {
            checkinTimes.merge(c.getStudentId(), 1, Integer::sum);
            if (c.getCreateTime() != null) {
                LocalDate day = c.getCreateTime().toLocalDate();
                lastCheckin.merge(c.getStudentId(), day, (a, b) -> a.isAfter(b) ? a : b);
            }
        }

        Map<Long, Integer> answerTimes = new HashMap<>();
        Map<Long, Integer> correctTimes = new HashMap<>();
        Map<Long, List<String>> strong = new HashMap<>();
        Map<Long, List<String>> weak = new HashMap<>();
        for (Answer a : answers) {
            answerTimes.merge(a.getStudentId(), 1, Integer::sum);
            String right = rightByExercise.get(a.getExerciseId());
            String choose = a.getChooseOption() == null ? "" : a.getChooseOption().trim().toUpperCase();
            boolean ok = right != null && !right.isEmpty() && right.equals(choose);
            if (ok) {
                correctTimes.merge(a.getStudentId(), 1, Integer::sum);
                addTitle(strong, a.getStudentId(), titleByExercise.get(a.getExerciseId()));
            } else {
                addTitle(weak, a.getStudentId(), titleByExercise.get(a.getExerciseId()));
            }
        }

        // 有签到或有答题的学生才进画像，避免把没参与的人混进来
        Set<Long> ids = new HashSet<>();
        ids.addAll(checkinTimes.keySet());
        ids.addAll(answerTimes.keySet());

        List<Map<String, Object>> rows = new ArrayList<>();
        for (Long id : ids) {
            int ct = checkinTimes.getOrDefault(id, 0);
            int at = answerTimes.getOrDefault(id, 0);
            int rc = correctTimes.getOrDefault(id, 0);
            int correctRate = percent(rc, at);
            String risk = (ct == 0 || at == 0 || correctRate < 60) ? "需关注" : "正常";
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("studentId", id);
            row.put("name", names.getOrDefault(id, "学生" + id));
            row.put("checkinCount", ct);
            row.put("answerCount", at);
            row.put("correctCount", rc);
            row.put("correctRate", correctRate);
            row.put("activeScore", ct + at * 2);
            row.put("lastCheckin", lastCheckin.get(id) == null ? "" : lastCheckin.get(id).format(DAY));
            row.put("strongPoints", strong.getOrDefault(id, Collections.emptyList()));
            row.put("weakPoints", weak.getOrDefault(id, Collections.emptyList()));
            row.put("risk", risk);
            rows.add(row);
        }
        rows.sort(Comparator.comparingInt((Map<String, Object> m) -> (int) m.get("activeScore")).reversed());
        return Result.ok(rows);
    }

    /** 导出学情 CSV：账号姓名、签到、答题、正确、风险 */
    @Operation(summary = "导出学情分析")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping(value = "/export", produces = "text/csv;charset=UTF-8")
    public ResponseEntity<byte[]> export(@RequestParam Long classroomId, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            byte[] err = ("{\"code\":400,\"msg\":\"" + denied.getMsg() + "\",\"data\":null}")
                    .getBytes(StandardCharsets.UTF_8);
            return ResponseEntity.badRequest().contentType(MediaType.APPLICATION_JSON).body(err);
        }
        if (classroomMapper.selectById(classroomId) == null) {
            byte[] err = "{\"code\":400,\"msg\":\"课堂不存在\",\"data\":null}".getBytes(StandardCharsets.UTF_8);
            return ResponseEntity.badRequest().contentType(MediaType.APPLICATION_JSON).body(err);
        }

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> rows = (List<Map<String, Object>>) students(classroomId).getData();

        StringBuilder csv = new StringBuilder("\uFEFF姓名,签到次数,答题数,答对数,正确率,活跃度,最近签到,风险标记\r\n");
        for (Map<String, Object> row : rows) {
            csv.append(csvCell(str(row.get("name")))).append(',')
               .append(row.get("checkinCount")).append(',')
               .append(row.get("answerCount")).append(',')
               .append(row.get("correctCount")).append(',')
               .append(row.get("correctRate")).append("%,")
               .append(row.get("activeScore")).append(',')
               .append(csvCell(str(row.get("lastCheckin")))).append(',')
               .append(csvCell(str(row.get("risk")))).append("\r\n");
        }
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"dashboard_" + classroomId + ".csv\"")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    // ============================================================
    // 内部工具
    // ============================================================

    private List<Answer> answersOf(List<Exercise> exercises) {
        if (exercises.isEmpty()) return Collections.emptyList();
        List<Long> ids = exercises.stream().map(Exercise::getId).collect(Collectors.toList());
        return answerMapper.selectList(new LambdaQueryWrapper<Answer>().in(Answer::getExerciseId, ids)
                .isNull(Answer::getBatchId));
    }

    private int countCorrect(List<Answer> answers, List<Exercise> exercises) {
        Map<Long, String> right = new HashMap<>();
        for (Exercise e : exercises) {
            right.put(e.getId(), e.getAnswer() == null ? "" : e.getAnswer().trim().toUpperCase());
        }
        int count = 0;
        for (Answer a : answers) {
            String r = right.get(a.getExerciseId());
            String c = a.getChooseOption() == null ? "" : a.getChooseOption().trim().toUpperCase();
            if (r != null && !r.isEmpty() && r.equals(c)) count++;
        }
        return count;
    }

    /** 折线用：按日期统计签到人数 */
    private List<Map<String, Object>> checkinTrend(List<Checkin> checkins) {
        Map<String, Set<Long>> byDay = new TreeMap<>();
        for (Checkin c : checkins) {
            if (c.getCreateTime() == null) continue;
            String day = c.getCreateTime().toLocalDate().format(DAY);
            byDay.computeIfAbsent(day, k -> new HashSet<>()).add(c.getStudentId());
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map.Entry<String, Set<Long>> e : byDay.entrySet()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("day", e.getKey());
            row.put("count", e.getValue().size());
            rows.add(row);
        }
        return rows;
    }

    /** 柱状用：逐题正确率 */
    private List<Map<String, Object>> exerciseRates(List<Answer> answers, List<Exercise> exercises) {
        Map<Long, List<Answer>> grouped = new HashMap<>();
        for (Answer a : answers) {
            grouped.computeIfAbsent(a.getExerciseId(), k -> new ArrayList<>()).add(a);
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Exercise e : exercises) {
            List<Answer> list = grouped.getOrDefault(e.getId(), Collections.emptyList());
            int correct = 0;
            String right = e.getAnswer() == null ? "" : e.getAnswer().trim().toUpperCase();
            for (Answer a : list) {
                String c = a.getChooseOption() == null ? "" : a.getChooseOption().trim().toUpperCase();
                if (!right.isEmpty() && right.equals(c)) correct++;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("exerciseId", e.getId());
            row.put("title", e.getTitle() == null ? "" : e.getTitle());
            row.put("total", list.size());
            row.put("correct", correct);
            row.put("rate", percent(correct, list.size()));
            rows.add(row);
        }
        return rows;
    }

    /** 饼图用：ABCD 各被选多少次 */
    private Map<String, Integer> optionCount(List<Answer> answers) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        counts.put("A", 0);
        counts.put("B", 0);
        counts.put("C", 0);
        counts.put("D", 0);
        for (Answer a : answers) {
            String c = a.getChooseOption() == null ? "" : a.getChooseOption().trim().toUpperCase();
            if (counts.containsKey(c)) counts.put(c, counts.get(c) + 1);
        }
        return counts;
    }

    private void addTitle(Map<Long, List<String>> map, Long studentId, String title) {
        if (title == null || title.trim().isEmpty()) return;
        List<String> list = map.computeIfAbsent(studentId, k -> new ArrayList<>());
        if (list.size() < 3 && !list.contains(title)) list.add(title);
    }

    private int percent(int part, int total) {
        return total == 0 ? 0 : Math.round(part * 100f / total);
    }

    private String str(Object value) {
        return value == null ? "" : value.toString();
    }

    private String csvCell(String value) {
        if (value == null) return "";
        String safe = value;
        if (!safe.isEmpty() && "=+-@\t\r".indexOf(safe.charAt(0)) >= 0) safe = "'" + safe;
        if (safe.contains(",") || safe.contains("\"") || safe.contains("\n") || safe.contains("\r")) {
            return "\"" + safe.replace("\"", "\"\"") + "\"";
        }
        return safe;
    }
}
