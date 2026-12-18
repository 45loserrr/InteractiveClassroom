package com.classroom.controller;

import com.classroom.common.AuthUtil;
import com.classroom.common.Result;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;

@RestController
@RequestMapping("/api/grade")
@Tag(name = "成绩公示", description = "成绩分析与公示管理")
@PreAuthorize("hasAnyRole('teacher','admin')")
public class GradeController {
    private static final DateTimeFormatter DISPLAY_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    // answer 目前只关联题目。选批次时，按该批次包含的题目及其分值统计。
    private static final String ATTEMPTS = """
            SELECT u.id AS student_id, u.username, COALESCE(u.real_name, u.username) AS real_name,
                   e.id AS exercise_id, e.title, a.choose_option, (a.choose_option = e.answer) AS correct,
                   COALESCE(item.points, 1) AS points, latest.attempt_count
            FROM (
                SELECT a.student_id, a.exercise_id, MAX(a.id) AS last_id, COUNT(*) AS attempt_count
                FROM answer a JOIN exercise e ON e.id = a.exercise_id
                WHERE e.classroom_id = ?
                  AND ((? = 0 AND a.batch_id IS NULL) OR (? <> 0 AND a.batch_id = ?))
                GROUP BY a.student_id, a.exercise_id
            ) latest
            JOIN answer a ON a.id = latest.last_id
            JOIN exercise e ON e.id = a.exercise_id
            JOIN `user` u ON u.id = a.student_id AND u.role = 'student'
            LEFT JOIN (
                SELECT exercise_id, MAX(score) AS points FROM answer_item WHERE batch_id = ?
                GROUP BY exercise_id
            ) item ON item.exercise_id = e.id
            WHERE (? = 0 OR item.exercise_id IS NOT NULL)
            ORDER BY u.id, e.id
            """;

    private final JdbcTemplate jdbc;

    public GradeController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Operation(summary = "查看成绩分析")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/analysis")
    public Result analysis(HttpServletRequest request, @RequestParam long classroomId,
                           @RequestParam(defaultValue = "0") long batchId,
                           @RequestParam(defaultValue = "") String keyword,
                           @RequestParam(defaultValue = "score") String sortBy) {
        Result denied = teacherClass(request, classroomId);
        if (denied != null) return denied;
        if (!validBatch(classroomId, batchId)) return Result.error("该课堂没有这个答题批次");
        String search = keyword.strip().toLowerCase(Locale.ROOT);
        List<Grade> grades = grades(classroomId, batchId);
        List<Grade> matches = grades.stream().filter(grade ->
                grade.account().toLowerCase(Locale.ROOT).contains(search)
                        || grade.name().toLowerCase(Locale.ROOT).contains(search)).toList();
        Comparator<Grade> order = switch (sortBy) {
            case "rate" -> Comparator.comparingDouble(Grade::correctRate).reversed();
            case "abnormal" -> Comparator.comparing(Grade::abnormal).reversed();
            default -> Comparator.comparingInt(Grade::score).reversed();
        };
        return Result.ok(Map.of("grades", matches.stream().sorted(order.thenComparingInt(Grade::rank)).toList(),
                "questions", questionStats(matches), "bands", scoreBands(matches),
                "batches", jdbc.queryForList("""
                        SELECT id, DATE_FORMAT(start_time, '%Y-%m-%d %H:%i:%s') AS startTime
                        FROM answer_batch WHERE classroom_id = ? ORDER BY id DESC
                        """, classroomId),
                "publication", publications(classroomId).stream().findFirst().map(Object.class::cast).orElse(Map.of())));
    }

    @Operation(summary = "发布成绩公示")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PutMapping("/publication")
    public Result publish(HttpServletRequest request, @RequestBody Publication publication) {
        Result denied = teacherClass(request, publication.classroomId());
        if (denied != null) return denied;
        if (!validBatch(publication.classroomId(), publication.batchId())) return Result.error("该课堂没有这个答题批次");
        if (!publication.showScore() && !publication.showRank() && !publication.showDetail()) {
            return Result.error("至少选一个公示范围");
        }

        LocalDateTime start;
        LocalDateTime end;
        try {
            start = LocalDateTime.parse(publication.startTime().replace(' ', 'T'), DateTimeFormatter.ISO_LOCAL_DATE_TIME);
            end = LocalDateTime.parse(publication.endTime().replace(' ', 'T'), DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        } catch (DateTimeParseException | NullPointerException exception) {
            return Result.error("请填写有效的公示起止时间");
        }
        if (!end.isAfter(start) || start.getYear() < 1000 || end.getYear() > 9999) {
            return Result.error("公示结束时间必须晚于开始时间");
        }

        jdbc.update("""
                INSERT INTO grade_publication (classroom_id, batch_id, start_time, end_time, show_score, show_rank, show_detail)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE batch_id = ?, start_time = ?, end_time = ?,
                    show_score = ?, show_rank = ?, show_detail = ?
                """, publication.classroomId(), publication.batchId(), start, end,
                publication.showScore(), publication.showRank(), publication.showDetail(),
                publication.batchId(), start, end, publication.showScore(), publication.showRank(), publication.showDetail());
        return Result.ok("公示已保存", null);
    }

    @Operation(summary = "撤回成绩公示")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @DeleteMapping("/publication")
    public Result withdraw(HttpServletRequest request, @RequestParam long classroomId) {
        Result denied = teacherClass(request, classroomId);
        if (denied != null) return denied;
        jdbc.update("DELETE FROM grade_publication WHERE classroom_id = ?", classroomId);
        return Result.ok("公示已撤回", null);
    }

    @Operation(summary = "查看我的公示成绩")
    @PreAuthorize("hasAnyRole('student','admin')")
    @GetMapping("/my")
    public Result myGrades(HttpServletRequest request) {
        var user = AuthUtil.user(request);
        if (user == null || !"student".equals(user.role())) return Result.error("只有学生能查看自己的公示成绩");

        List<Map<String, Object>> result = new ArrayList<>();
        for (Publication publication : jdbc.query("""
                SELECT p.* FROM grade_publication p JOIN classroom c ON c.id = p.classroom_id
                WHERE p.start_time <= NOW() AND p.end_time > NOW() AND EXISTS (
                    SELECT 1 FROM answer a JOIN exercise e ON e.id = a.exercise_id
                    WHERE a.student_id = ? AND e.classroom_id = p.classroom_id
                )
                """, (rs, row) -> readPublication(rs), user.userId())) {
            if (!validBatch(publication.classroomId(), publication.batchId())) continue;
            Grade mine = grades(publication.classroomId(), publication.batchId()).stream()
                    .filter(grade -> grade.studentId() == user.userId().longValue()).findFirst().orElse(null);
            if (mine == null) continue;

            String name = jdbc.queryForObject("SELECT name FROM classroom WHERE id = ?", String.class,
                    publication.classroomId());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("classroomName", name);
            row.put("endTime", publication.endTime());
            if (publication.showScore()) {
                row.put("score", mine.score());
                row.put("maxScore", mine.maxScore());
            }
            if (publication.showRank()) row.put("rank", mine.rank());
            if (publication.showDetail()) row.put("details", mine.details());
            result.add(row);
        }
        return Result.ok(result);
    }

    private Result teacherClass(HttpServletRequest request, long classroomId) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) return denied;
        if (jdbc.queryForList("SELECT id FROM classroom WHERE id = ? AND teacher_id = ?", Long.class,
                classroomId, AuthUtil.user(request).userId()).isEmpty()) return Result.error("请选择自己创建的课堂");
        return null;
    }

    private boolean validBatch(long classroomId, long batchId) {
        return batchId == 0 || !jdbc.queryForList("SELECT id FROM answer_batch WHERE id = ? AND classroom_id = ?",
                Long.class, batchId, classroomId).isEmpty();
    }

    private List<Publication> publications(long classroomId) {
        return jdbc.query("SELECT * FROM grade_publication WHERE classroom_id = ?",
                (rs, row) -> readPublication(rs), classroomId);
    }

    private Publication readPublication(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new Publication(rs.getLong("classroom_id"), rs.getLong("batch_id"),
                rs.getObject("start_time", LocalDateTime.class).format(DISPLAY_TIME),
                rs.getObject("end_time", LocalDateTime.class).format(DISPLAY_TIME),
                rs.getBoolean("show_score"), rs.getBoolean("show_rank"), rs.getBoolean("show_detail"));
    }

    private List<Grade> grades(long classroomId, long batchId) {
        List<Attempt> attempts = jdbc.query(ATTEMPTS, (rs, row) -> {
            int max = rs.getInt("points");
            Detail detail = new Detail(rs.getLong("exercise_id"), rs.getString("title"), rs.getString("choose_option"),
                    rs.getBoolean("correct") ? max : 0, max, rs.getBoolean("correct"), rs.getInt("attempt_count") > 1);
            return new Attempt(rs.getLong("student_id"), rs.getString("username"), rs.getString("real_name"), detail);
        }, classroomId, batchId, batchId, batchId, batchId, batchId);

        Map<Long, List<Attempt>> byStudent = new LinkedHashMap<>();
        for (Attempt attempt : attempts) {
            byStudent.computeIfAbsent(attempt.studentId(), key -> new ArrayList<>()).add(attempt);
        }
        int maxScore = batchId == 0
                ? jdbc.queryForObject("SELECT COUNT(*) FROM exercise WHERE classroom_id = ?", Integer.class, classroomId)
                : jdbc.queryForObject("""
                        SELECT COALESCE(SUM(points), 0) FROM (
                            SELECT MAX(i.score) AS points FROM answer_item i JOIN exercise e ON e.id = i.exercise_id
                            WHERE i.batch_id = ? AND e.classroom_id = ? GROUP BY i.exercise_id
                        ) questions
                        """, Integer.class, batchId, classroomId);
        List<Grade> rows = new ArrayList<>();
        for (List<Attempt> group : byStudent.values()) {
            Attempt student = group.get(0);
            List<Detail> details = group.stream().map(Attempt::detail).toList();
            int score = details.stream().mapToInt(Detail::score).sum();
            long correct = details.stream().filter(Detail::correct).count();
            rows.add(new Grade(student.studentId(), student.account(), student.name(), score, maxScore,
                    percent(correct, details.size()), details.stream().anyMatch(Detail::duplicate), 0, details));
        }
        rows.sort(Comparator.comparingInt(Grade::score).reversed().thenComparing(Grade::account)
                .thenComparingLong(Grade::studentId));
        int rank = 1;
        for (int i = 0; i < rows.size(); i++) {
            Grade grade = rows.get(i);
            if (i > 0 && grade.score() != rows.get(i - 1).score()) rank = i + 1;
            rows.set(i, new Grade(grade.studentId(), grade.account(), grade.name(), grade.score(), grade.maxScore(),
                    grade.correctRate(), grade.abnormal(), rank, grade.details()));
        }
        return rows;
    }

    private List<Question> questionStats(List<Grade> grades) {
        Map<Long, List<Detail>> byQuestion = new LinkedHashMap<>();
        for (Grade grade : grades) {
            for (Detail detail : grade.details()) {
                byQuestion.computeIfAbsent(detail.exerciseId(), key -> new ArrayList<>()).add(detail);
            }
        }
        return byQuestion.values().stream().map(details -> new Question(details.get(0).title(), details.size(),
                percent(details.stream().filter(Detail::correct).count(), details.size()))).toList();
    }

    private Map<String, Long> scoreBands(List<Grade> grades) {
        Map<String, Long> result = new LinkedHashMap<>();
        result.put("低于 60%", grades.stream().filter(grade -> grade.correctRate() < 60).count());
        result.put("60%–79.9%", grades.stream().filter(grade -> grade.correctRate() >= 60 && grade.correctRate() < 80).count());
        result.put("80% 及以上", grades.stream().filter(grade -> grade.correctRate() >= 80).count());
        return result;
    }

    private double percent(long count, int total) {
        return total == 0 ? 0 : Math.round(1000.0 * count / total) / 10.0;
    }

    public record Publication(long classroomId, long batchId, String startTime, String endTime,
                              boolean showScore, boolean showRank, boolean showDetail) {}
    private record Attempt(long studentId, String account, String name, Detail detail) {}
    public record Detail(long exerciseId, String title, String choice, int score, int maxScore,
                         boolean correct, boolean duplicate) {}
    public record Grade(long studentId, String account, String name, int score, int maxScore, double correctRate,
                        boolean abnormal, int rank, List<Detail> details) {}
    public record Question(String title, int answerCount, double correctRate) {}
}
