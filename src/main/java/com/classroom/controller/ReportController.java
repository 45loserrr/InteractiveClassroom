package com.classroom.controller;

import com.classroom.common.AuthUtil;
import com.classroom.common.Result;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;

/** M3：统计、预览并导出课堂签到与答题数据。 */
@RestController
@RequestMapping("/api/report")
@Tag(name = "教学报表", description = "课堂数据汇总、明细、导出与自定义报表")
@PreAuthorize("hasAnyRole('teacher','admin')")
public class ReportController {

    private static final String[] CSV_HEADER = {
            "账号", "姓名", "签到时间", "题目", "选择", "是否正确"
    };

    private static final DateTimeFormatter REPORT_TIME = DateTimeFormatter
            .ofPattern("uuuu-MM-dd HH:mm:ss")
            .withResolverStyle(ResolverStyle.STRICT);

    private static final String ROW_COLUMNS = """
            SELECT account, real_name,
                   DATE_FORMAT(checkin_time, '%Y-%m-%d %H:%i:%s') AS checkin_time_text,
                   exercise_title, choose_option, correct
            """;

    private static final String SUMMARY_COLUMNS = """
            SELECT (SELECT COUNT(*) FROM `user` WHERE role = 'student') AS student_count,
                   COUNT(DISTINCT CASE WHEN checkin_time IS NOT NULL THEN student_id END) AS checkin_count,
                   COUNT(answer_id) AS answer_count,
                   COUNT(CASE WHEN correct = '是' THEN 1 END) AS correct_count,
                   COUNT(CASE WHEN choose_option = 'A' THEN 1 END) AS option_a,
                   COUNT(CASE WHEN choose_option = 'B' THEN 1 END) AS option_b,
                   COUNT(CASE WHEN choose_option = 'C' THEN 1 END) AS option_c,
                   COUNT(CASE WHEN choose_option = 'D' THEN 1 END) AS option_d
            """;

    private static final String REPORT_ROWS = """
            FROM (
                SELECT
                    u.username AS account,
                    u.real_name,
                    c.create_time AS checkin_time,
                    e.title AS exercise_title,
                    a.choose_option,
                    CASE WHEN a.choose_option = e.answer THEN '是' ELSE '否' END AS correct,
                    a.id AS answer_id,
                    c.id AS checkin_id,
                    u.id AS student_id
                FROM answer a
                JOIN exercise e ON e.id = a.exercise_id
                LEFT JOIN checkin c
                    ON c.classroom_id = e.classroom_id
                    AND c.student_id = a.student_id
                JOIN `user` u ON u.id = a.student_id
                WHERE e.classroom_id = ?
                  AND a.batch_id IS NULL

                UNION ALL

                SELECT
                    u.username,
                    u.real_name,
                    c.create_time,
                    NULL,
                    NULL,
                    NULL,
                    NULL,
                    c.id,
                    u.id
                FROM checkin c
                JOIN `user` u ON u.id = c.student_id
                WHERE c.classroom_id = ?
                  AND NOT EXISTS (
                      SELECT 1
                      FROM answer a
                      JOIN exercise e ON e.id = a.exercise_id
                      WHERE e.classroom_id = c.classroom_id
                        AND a.student_id = c.student_id
                        AND a.batch_id IS NULL
                  )
            ) AS report_rows
            WHERE 1 = 1
            """;

    private final JdbcTemplate jdbcTemplate;

    public ReportController(DataSource dataSource) {
        this.jdbcTemplate = new JdbcTemplate(dataSource);
    }

    @Operation(summary = "查看课堂报表汇总")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping(value = "/summary", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Result> summary(
            HttpServletRequest request,
            @RequestParam(name = "classroomId", required = false) String classroomId,
            @RequestParam(name = "keyword", defaultValue = "") String keyword,
            @RequestParam(name = "start", defaultValue = "") String start,
            @RequestParam(name = "end", defaultValue = "") String end) {
        try {
            long id = ownedClass(request, classroomId);
            ReportQuery query = reportQuery(id, keyword, start, end);
            ReportSummary summary = jdbcTemplate.queryForObject(SUMMARY_COLUMNS + query.sql(), (rs, rowNum) -> {
                long studentCount = rs.getLong("student_count");
                long checkinCount = rs.getLong("checkin_count");
                long answerCount = rs.getLong("answer_count");
                long correctCount = rs.getLong("correct_count");
                return new ReportSummary(studentCount, checkinCount, percent(checkinCount, studentCount),
                        answerCount, correctCount, percent(correctCount, answerCount),
                        Map.of("A", rs.getLong("option_a"), "B", rs.getLong("option_b"),
                               "C", rs.getLong("option_c"), "D", rs.getLong("option_d")));
            }, query.arguments());
            return reportResult(Result.ok(summary));
        } catch (IllegalArgumentException exception) {
            return reportResult(Result.error(exception.getMessage()));
        } catch (DataAccessException exception) {
            return reportResult(new Result(500, "报表统计读取失败", null));
        }
    }

    @Operation(summary = "查询课堂报表明细")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping(value = "/list", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Result> list(
            HttpServletRequest request,
            @RequestParam(name = "classroomId", required = false) String classroomId,
            @RequestParam(name = "keyword", defaultValue = "") String keyword,
            @RequestParam(name = "start", defaultValue = "") String start,
            @RequestParam(name = "end", defaultValue = "") String end) {
        try {
            return reportResult(Result.ok(queryRows(ownedClass(request, classroomId), keyword, start, end)));
        } catch (IllegalArgumentException exception) {
            return reportResult(Result.error(exception.getMessage()));
        } catch (DataAccessException exception) {
            return reportResult(new Result(500, "报表数据读取失败", null));
        }
    }

    @Operation(summary = "导出课堂报表")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping(value = "/export", produces = "text/csv;charset=UTF-8")
    public ResponseEntity<?> export(
            HttpServletRequest request,
            @RequestParam(name = "classroomId", required = false) String classroomId,
            @RequestParam(name = "keyword", defaultValue = "") String keyword,
            @RequestParam(name = "start", defaultValue = "") String start,
            @RequestParam(name = "end", defaultValue = "") String end) {
        try {
            long id = ownedClass(request, classroomId);
            List<ReportRow> rows = queryRows(id, keyword, start, end);
            byte[] csv = buildCsv(rows).getBytes(StandardCharsets.UTF_8);
            return ResponseEntity.ok()
                    .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"classroom_" + id + "_report.csv\"")
                    .header(HttpHeaders.CACHE_CONTROL, "no-store")
                    .body(csv);
        } catch (IllegalArgumentException exception) {
            return exportError(HttpStatus.BAD_REQUEST, exception.getMessage());
        } catch (DataAccessException exception) {
            return exportError(HttpStatus.INTERNAL_SERVER_ERROR, "报表数据读取失败");
        }
    }


    @Operation(summary = "查询自定义报表")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/custom")
    public Result custom(HttpServletRequest request,
                         @RequestParam(name = "classroomId", required = false) String classroomId,
                         @RequestParam(defaultValue = "checkin") String type,
                         @RequestParam(defaultValue = "") String fields,
                         @RequestParam(defaultValue = "") String keyword,
                         @RequestParam(defaultValue = "") String start,
                         @RequestParam(defaultValue = "") String end,
                         @RequestParam(defaultValue = "") String sortBy,
                         @RequestParam(defaultValue = "false") boolean descending) {
        try {
            long id = ownedClass(request, classroomId);
            CustomReport report = switch (type) {
                case "checkin" -> CustomReport.CHECKIN;
                case "answer" -> CustomReport.ANSWER;
                case "grade" -> CustomReport.GRADE;
                case "classroom" -> CustomReport.CLASSROOM;
                default -> throw new IllegalArgumentException("请选择一种报表");
            };
            List<String> selected = fields.isBlank() ? report.fields :
                    Arrays.stream(fields.split(",")).map(String::strip).distinct().toList();
            if (selected.isEmpty() || !report.fields.containsAll(selected)) {
                return Result.error("报表字段不正确");
            }
            String order = sortBy.isBlank() ? report.fields.get(0) : sortBy;
            if (!report.fields.contains(order)) return Result.error("排序字段不正确");

            LocalDateTime from = parseTime(start, "开始");
            LocalDateTime to = parseTime(end, "结束");
            if (from != null && to != null && from.isAfter(to)) return Result.error("开始时间不能晚于结束时间");

            long started = System.nanoTime();
            String sql = "SELECT " + String.join(", ", selected) + " FROM (" + report.sql + """
                    ) report
                    WHERE (? = '' OR LOCATE(?, search_text) > 0)
                      AND (? IS NULL OR activity_time >= ?)
                      AND (? IS NULL OR activity_time <= ?)
                    ORDER BY
                    """ + order + (descending ? " DESC" : " ASC") + ", row_id";
            List<Map<String, Object>> data = jdbcTemplate.queryForList(sql, id, keyword.strip(), keyword.strip(),
                    from, from, to, to);
            long elapsed = (System.nanoTime() - started) / 1_000_000;
            long teacherId = AuthUtil.user(request).userId();
            jdbcTemplate.update("""
                    INSERT INTO report_access (teacher_id, report_type, access_count, total_ms, last_time)
                    VALUES (?, ?, 1, ?, NOW()) ON DUPLICATE KEY UPDATE access_count = access_count + 1,
                    total_ms = total_ms + ?, last_time = NOW()
                    """, teacherId, type, elapsed, elapsed);
            List<Map<String, Object>> usage = jdbcTemplate.queryForList("""
                    SELECT report_type AS type, access_count AS accessCount,
                           ROUND(total_ms / access_count, 1) AS averageMs,
                           DATE_FORMAT(last_time, '%Y-%m-%d %H:%i:%s') AS lastTime
                    FROM report_access WHERE teacher_id = ? ORDER BY access_count DESC, report_type
                    """, teacherId);
            return Result.ok(Map.of("type", type, "fields", selected, "rows", data,
                    "elapsedMs", elapsed, "usage", usage));
        } catch (IllegalArgumentException exception) {
            return Result.error(exception.getMessage());
        } catch (DataAccessException exception) {
            return new Result(500, "报表查询失败", null);
        }
    }

    private long ownedClass(HttpServletRequest request, String value) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) throw new IllegalArgumentException(denied.getMsg());
        long id = parseClassroomId(value);
        if (jdbcTemplate.queryForList("SELECT id FROM classroom WHERE id = ? AND teacher_id = ?",
                Long.class, id, AuthUtil.user(request).userId()).isEmpty()) {
            throw new IllegalArgumentException("只能查看自己创建的课堂");
        }
        return id;
    }

    private enum CustomReport {
        CHECKIN(List.of("account", "realName", "checkinTime"), """
                SELECT c.id AS row_id, u.username AS account, u.real_name AS realName,
                       DATE_FORMAT(c.create_time, '%Y-%m-%d %H:%i:%s') AS checkinTime,
                       CONCAT_WS(' ', u.username, u.real_name) AS search_text, c.create_time AS activity_time
                FROM checkin c JOIN `user` u ON u.id = c.student_id
                WHERE c.classroom_id = ?
                """),
        ANSWER(List.of("account", "realName", "exerciseTitle", "chooseOption", "correct"), """
                SELECT a.id AS row_id, u.username AS account, u.real_name AS realName,
                       e.title AS exerciseTitle, a.choose_option AS chooseOption,
                       CASE WHEN a.choose_option = e.answer THEN '是' ELSE '否' END AS correct,
                       CONCAT_WS(' ', u.username, u.real_name, e.title) AS search_text,
                       (SELECT MIN(c.create_time) FROM checkin c
                        WHERE c.classroom_id = e.classroom_id AND c.student_id = u.id) AS activity_time
                FROM answer a JOIN exercise e ON e.id = a.exercise_id JOIN `user` u ON u.id = a.student_id
                WHERE e.classroom_id = ? AND a.batch_id IS NULL
                """),
        GRADE(List.of("account", "realName", "answerCount", "score", "correctRate"), """
                SELECT u.id AS row_id, u.username AS account, u.real_name AS realName, COUNT(*) AS answerCount,
                       SUM(a.choose_option = e.answer) AS score,
                       ROUND(AVG(a.choose_option = e.answer) * 100, 1) AS correctRate,
                       CONCAT_WS(' ', u.username, u.real_name) AS search_text,
                       (SELECT MIN(c.create_time) FROM checkin c
                        WHERE c.classroom_id = e.classroom_id AND c.student_id = u.id) AS activity_time
                FROM answer a JOIN exercise e ON e.id = a.exercise_id JOIN `user` u ON u.id = a.student_id
                WHERE e.classroom_id = ? AND u.role = 'student' AND a.batch_id IS NULL AND NOT EXISTS (
                    SELECT 1 FROM answer later WHERE later.exercise_id = a.exercise_id
                       AND later.student_id = a.student_id AND later.id > a.id
                       AND later.batch_id IS NULL
                )
                GROUP BY u.id, u.username, u.real_name, e.classroom_id
                """),
        CLASSROOM(List.of("classroomName", "classroomCode", "memberCount", "checkinCount", "exerciseCount", "answerCount"), """
                SELECT c.id AS row_id, c.name AS classroomName, c.code AS classroomCode,
                       (SELECT COUNT(DISTINCT user_id) FROM classroom_member WHERE classroom_id = c.id) AS memberCount,
                       (SELECT COUNT(DISTINCT student_id) FROM checkin WHERE classroom_id = c.id) AS checkinCount,
                       (SELECT COUNT(*) FROM exercise WHERE classroom_id = c.id) AS exerciseCount,
                       (SELECT COUNT(*) FROM answer a JOIN exercise e ON e.id = a.exercise_id
                        WHERE e.classroom_id = c.id AND a.batch_id IS NULL) AS answerCount,
                       CONCAT_WS(' ', c.name, c.code) AS search_text,
                       (SELECT MAX(create_time) FROM checkin WHERE classroom_id = c.id) AS activity_time
                FROM classroom c WHERE c.id = ?
                """);

        private final List<String> fields;
        private final String sql;

        CustomReport(List<String> fields, String sql) {
            this.fields = fields;
            this.sql = sql;
        }
    }

    private List<ReportRow> queryRows(long classroomId, String keyword, String start, String end) {
        ReportQuery query = reportQuery(classroomId, keyword, start, end);
        String sql = ROW_COLUMNS + query.sql()
                + " ORDER BY account, exercise_title, checkin_time, answer_id, checkin_id";
        return jdbcTemplate.query(sql, (resultSet, rowNum) -> new ReportRow(
                resultSet.getString("account"),
                resultSet.getString("real_name"),
                resultSet.getString("checkin_time_text"),
                resultSet.getString("exercise_title"),
                resultSet.getString("choose_option"),
                resultSet.getString("correct")
        ), query.arguments());
    }

    private ReportQuery reportQuery(long classroomId, String keyword, String start, String end) {
        LocalDateTime startTime = parseTime(start, "开始");
        LocalDateTime endTime = parseTime(end, "结束");
        if (startTime != null && endTime != null && startTime.isAfter(endTime)) {
            throw new IllegalArgumentException("签到开始时间不能晚于结束时间");
        }

        StringBuilder sql = new StringBuilder(REPORT_ROWS);
        List<Object> arguments = new ArrayList<>(List.of(classroomId, classroomId));
        String search = keyword.strip();
        if (!search.isEmpty()) {
            sql.append(" AND (LOCATE(?, account) > 0 OR LOCATE(?, real_name) > 0)");
            arguments.add(search);
            arguments.add(search);
        }
        if (startTime != null) {
            sql.append(" AND checkin_time >= ?");
            arguments.add(startTime);
        }
        if (endTime != null) {
            sql.append(" AND checkin_time <= ?");
            arguments.add(endTime);
        }
        return new ReportQuery(sql.toString(), arguments.toArray());
    }

    private static double percent(long count, long total) {
        return total == 0 ? 0 : Math.round(count * 1000.0 / total) / 10.0;
    }

    private static long parseClassroomId(String value) {
        if (value != null) {
            try {
                long id = Long.parseLong(value.strip());
                if (id > 0) {
                    return id;
                }
            } catch (NumberFormatException ignored) {
                // 统一按接口契约返回错误信息。
            }
        }
        throw new IllegalArgumentException("课堂 ID 不正确");
    }

    private static LocalDateTime parseTime(String value, String label) {
        if (value.isBlank()) {
            return null;
        }
        try {
            LocalDateTime time = LocalDateTime.parse(value.strip(), REPORT_TIME);
            if (time.getYear() >= 1000 && time.getYear() <= 9999) {
                return time;
            }
        } catch (DateTimeParseException ignored) {
            // 统一提示日期和时间格式。
        }
        throw new IllegalArgumentException("签到" + label + "时间不正确，请使用 yyyy-MM-dd HH:mm:ss");
    }

    private static ResponseEntity<Result> reportResult(Result result) {
        return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "no-store").body(result);
    }

    private static ResponseEntity<Result> exportError(HttpStatus status, String message) {
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(new Result(status.value(), message, null));
    }

    static String buildCsv(List<ReportRow> rows) {
        StringBuilder csv = new StringBuilder("\uFEFF");
        appendRow(csv, CSV_HEADER);

        for (ReportRow row : rows) {
            appendRow(
                    csv,
                    row.account(),
                    row.realName(),
                    row.checkinTime(),
                    row.exerciseTitle(),
                    row.chooseOption(),
                    row.correct()
            );
        }
        return csv.toString();
    }

    private static void appendRow(StringBuilder csv, String... values) {
        for (int index = 0; index < values.length; index++) {
            if (index > 0) {
                csv.append(',');
            }
            csv.append(csvCell(values[index]));
        }
        csv.append("\r\n");
    }

    private static String csvCell(String value) {
        if (value == null) {
            return "";
        }

        String safeValue = value;
        if (!safeValue.isEmpty() && "=+-@\t\r".indexOf(safeValue.charAt(0)) >= 0) {
            // 防止 Excel 把用户输入解释为公式。
            safeValue = "'" + safeValue;
        }

        if (safeValue.indexOf(',') >= 0
                || safeValue.indexOf('"') >= 0
                || safeValue.indexOf('\n') >= 0
                || safeValue.indexOf('\r') >= 0) {
            return "\"" + safeValue.replace("\"", "\"\"") + "\"";
        }
        return safeValue;
    }

    private record ReportQuery(String sql, Object[] arguments) {
    }

    public record ReportSummary(
            long studentCount, long checkinCount, double checkinRate,
            long answerCount, long correctCount, double correctRate,
            Map<String, Long> optionCount
    ) {
    }

    public record ReportRow(
            String account,
            String realName,
            String checkinTime,
            String exerciseTitle,
            String chooseOption,
            String correct
    ) {
    }
}
