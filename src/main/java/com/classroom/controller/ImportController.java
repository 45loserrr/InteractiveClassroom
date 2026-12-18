package com.classroom.controller;

import com.classroom.common.AuthUtil;
import com.classroom.common.Result;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;

@RestController
@RequestMapping("/api/import")
@Tag(name = "数据导入", description = "CSV 名单与题库导入任务")
@PreAuthorize("hasAnyRole('teacher','admin')")
public class ImportController {
    private static final List<String> MEMBER_HEADER = List.of("账号", "学号");
    private static final List<String> EXERCISE_HEADER = List.of("题干", "A", "B", "C", "D", "答案", "解析");
    private static final int MAX_ROWS = 200;
    private static final int MAX_BYTES = 256 * 1024;
    private static final String TASK_COLUMNS = """
            SELECT t.id, t.type, t.classroom_id AS classroomId, COALESCE(c.name, '') AS classroomName,
                   t.status, t.total, t.success, t.fail, t.elapsed_ms AS elapsedMs,
                   DATE_FORMAT(t.create_time, '%Y-%m-%d %H:%i:%s') AS createTime
            """;
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public ImportController(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Operation(summary = "上传并导入CSV数据")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PostMapping("/upload")
    @Transactional
    public Result upload(HttpServletRequest request, @RequestParam long classroomId,
                         @RequestParam String type, @RequestParam MultipartFile file) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) return denied;
        if (!type.equals("member") && !type.equals("exercise")) return Result.error("请选择名单或题库模板");
        if (file.isEmpty() || file.getSize() > MAX_BYTES || file.getOriginalFilename() == null
                || !file.getOriginalFilename().toLowerCase(Locale.ROOT).endsWith(".csv")) {
            return Result.error("请上传不超过 256 KB 的 UTF-8 CSV 文件");
        }

        long started = System.nanoTime();
        boolean members = type.equals("member");
        List<String> header = members ? MEMBER_HEADER : EXERCISE_HEADER;
        List<CsvRow> rows;
        try {
            String source = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(file.getBytes())).toString();
            if (source.startsWith("\uFEFF")) source = source.substring(1);
            rows = readCsv(source);
        } catch (IllegalArgumentException exception) {
            return Result.error(exception.getMessage());
        } catch (IOException exception) {
            return Result.error("无法读取文件，请保存为 UTF-8 CSV");
        }
        if (rows.isEmpty() || !rows.remove(0).cells().equals(header)) {
            return Result.error("表头与模板不一致，应为 " + String.join(",", header));
        }
        if (rows.isEmpty() || rows.size() > MAX_ROWS) return Result.error("每次导入需包含 1 到 200 条数据");

        long teacherId = AuthUtil.user(request).userId();
        List<Long> classroom = jdbc.queryForList("SELECT id FROM classroom WHERE id = ? AND teacher_id = ? FOR UPDATE",
                Long.class, classroomId, teacherId);
        if (classroom.isEmpty()) return Result.error("请选择自己创建的课堂");

        Set<Long> seenStudents = new HashSet<>();
        Map<Integer, Long> memberIds = new HashMap<>();
        Set<String> seenNumbers = new HashSet<>();
        List<RowResult> success = new ArrayList<>();
        List<RowResult> failures = new ArrayList<>();
        for (CsvRow row : rows) {
            List<String> values = row.cells().stream().map(String::strip).toList();
            String field = "";
            String reason = "";
            if (values.size() != header.size()) {
                field = "整行";
                reason = "列数与模板不一致";
            } else if (members) {
                String account = values.get(0);
                String number = values.get(1);
                String numberKey = number.toLowerCase(Locale.ROOT);
                if (account.isEmpty() || account.length() > 50) {
                    field = "账号";
                    reason = "账号需填写且不超过 50 个字符";
                } else if (number.isEmpty() || number.length() > 50) {
                    field = "学号";
                    reason = "学号需填写且不超过 50 个字符";
                } else {
                    List<Long> students = jdbc.queryForList("SELECT id FROM `user` WHERE username = ? AND role = 'student' LIMIT 2",
                            Long.class, account);
                    if (students.size() != 1) {
                        field = "账号";
                        reason = "找不到唯一的已注册学生";
                    } else if (seenStudents.contains(students.get(0)) || !jdbc.queryForList(
                            "SELECT id FROM classroom_member WHERE classroom_id = ? AND user_id = ? LIMIT 1",
                            Long.class, classroomId, students.get(0)).isEmpty()) {
                        field = "账号";
                        reason = "学生已在课堂名单中或文件内重复";
                    } else if (seenNumbers.contains(numberKey) || !jdbc.queryForList(
                            "SELECT id FROM classroom_member WHERE classroom_id = ? AND student_no = ? LIMIT 1",
                            Long.class, classroomId, number).isEmpty()) {
                        field = "学号";
                        reason = "学号在课堂内或文件内重复";
                    } else {
                        seenStudents.add(students.get(0));
                        memberIds.put(row.line(), students.get(0));
                        seenNumbers.add(numberKey);
                    }
                }
            } else {
                if (values.get(0).isEmpty() || values.get(0).length() > 500) {
                    field = "题干";
                    reason = "题干需填写且不超过 500 个字符";
                } else if (values.subList(1, 5).stream().anyMatch(value ->
                        value.isEmpty() || value.length() > 200 || value.contains("|"))) {
                    field = "A–D";
                    reason = "四个选项都要填，每项最多 200 字且不能含竖线";
                } else if (!values.get(5).matches("[A-Da-d]")) {
                    field = "答案";
                    reason = "答案必须为 A、B、C 或 D";
                } else if (values.get(6).length() > 2000) {
                    field = "解析";
                    reason = "解析最多 2000 个字符";
                }
            }
            RowResult rowResult = new RowResult(row.line(), values, field, reason);
            if (reason.isEmpty()) success.add(rowResult);
            else failures.add(rowResult);
        }

        for (RowResult row : success) {
            List<String> values = row.values();
            if (members) {
                jdbc.update("""
                        INSERT INTO classroom_member (classroom_id, user_id, student_no, role, source, join_time)
                        VALUES (?, ?, ?, 'student', 'import', NOW())
                        """, classroomId, memberIds.get(row.line()), values.get(1));
            } else {
                List<String> options = new ArrayList<>();
                for (int i = 0; i < 4; i++) options.add("ABCD".charAt(i) + "." + values.get(i + 1));
                jdbc.update("INSERT INTO exercise (classroom_id, title, options, answer, analysis) VALUES (?, ?, ?, ?, ?)",
                        classroomId, values.get(0), String.join("|", options), values.get(5).toUpperCase(Locale.ROOT), values.get(6));
            }
        }

        long elapsedMs = (System.nanoTime() - started) / 1_000_000;
        jdbc.update("""
                INSERT INTO import_task (type, submitter_id, classroom_id, status, total, success, fail,
                    fail_detail, success_detail, create_time, elapsed_ms)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, NOW(), ?)
                """, type, teacherId, classroomId, failures.isEmpty() ? 1 : 2, rows.size(),
                success.size(), failures.size(), writeResults(failures), writeResults(success), elapsedMs);
        Long id = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        return Result.ok(Map.of("id", id, "total", rows.size(), "success", success.size(), "fail", failures.size()));
    }

    @Operation(summary = "查询导入任务")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/tasks")
    public Result tasks(HttpServletRequest request,
                        @RequestParam(defaultValue = "") String type,
                        @RequestParam(defaultValue = "-1") int status,
                        @RequestParam(defaultValue = "0") long classroomId,
                        @RequestParam(defaultValue = "time") String sortBy) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) return denied;
        String order = switch (sortBy) {
            case "rows" -> "t.total DESC, t.id DESC";
            case "status" -> "t.status DESC, t.id DESC";
            default -> "t.id DESC";
        };
        return Result.ok(jdbc.queryForList(TASK_COLUMNS + """
                FROM import_task t LEFT JOIN classroom c ON c.id = t.classroom_id
                WHERE t.submitter_id = ? AND (? = '' OR t.type = ?)
                  AND (? = -1 OR t.status = ?) AND (? = 0 OR t.classroom_id = ?) ORDER BY
                """ + order, AuthUtil.user(request).userId(), type, type, status, status, classroomId, classroomId));
    }

    @Operation(summary = "查看导入任务详情")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/detail")
    public Result detail(HttpServletRequest request, @RequestParam long id) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) return denied;
        List<Map<String, Object>> tasks = jdbc.queryForList(TASK_COLUMNS.stripTrailing() + """
                , t.success_detail AS successJson, t.fail_detail AS failJson
                FROM import_task t LEFT JOIN classroom c ON c.id = t.classroom_id
                WHERE t.id = ? AND t.submitter_id = ?
                """, id, AuthUtil.user(request).userId());
        if (tasks.isEmpty()) return Result.error("导入任务不存在");
        Map<String, Object> task = tasks.get(0);
        List<RowResult> success = readResults((String) task.remove("successJson"));
        List<RowResult> failures = readResults((String) task.remove("failJson"));
        task.put("columns", "member".equals(task.get("type")) ? MEMBER_HEADER : EXERCISE_HEADER);
        task.put("successRows", success);
        task.put("failRows", failures);
        Map<String, Long> reasons = new LinkedHashMap<>();
        for (RowResult failure : failures) reasons.merge(failure.reason(), 1L, Long::sum);
        task.put("failureReasons", reasons);
        return Result.ok(task);
    }

    private String writeResults(List<RowResult> rows) {
        try {
            return json.writeValueAsString(rows);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("导入结果保存失败", exception);
        }
    }

    private List<RowResult> readResults(String value) {
        if (value == null || value.isBlank()) return List.of();
        try {
            return json.readValue(value, new TypeReference<List<RowResult>>() {});
        } catch (JsonProcessingException exception) {
            return List.of(new RowResult(0, List.of(), "整行", value));
        }
    }

    // 支持 Excel 保存的双引号字段、逗号、换行和 UTF-8 BOM。
    private List<CsvRow> readCsv(String text) {
        List<CsvRow> rows = new ArrayList<>();
        List<String> cells = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        int line = 1;
        int rowLine = 1;
        boolean quoted = false;
        boolean closed = false;
        for (int i = 0; i <= text.length(); i++) {
            boolean end = i == text.length();
            char ch = end ? '\n' : text.charAt(i);
            if (ch == '\r') {
                if (i + 1 < text.length() && text.charAt(i + 1) == '\n') i++;
                ch = '\n';
            }
            if (quoted) {
                if (end) throw new IllegalArgumentException("第 " + rowLine + " 行的双引号未闭合");
                if (ch == '"' && i + 1 < text.length() && text.charAt(i + 1) == '"') {
                    cell.append('"');
                    i++;
                } else if (ch == '"') {
                    quoted = false;
                    closed = true;
                } else {
                    cell.append(ch);
                    if (ch == '\n') line++;
                }
            } else if (ch == ',' || ch == '\n') {
                cells.add(cell.toString());
                cell.setLength(0);
                closed = false;
                if (ch == '\n') {
                    if (cells.size() != 1 || !cells.get(0).isBlank()) rows.add(new CsvRow(rowLine, cells));
                    cells = new ArrayList<>();
                    rowLine = ++line;
                }
            } else if (ch == '"' && cell.isEmpty() && !closed) {
                quoted = true;
            } else if (ch == '"' || closed) {
                throw new IllegalArgumentException("第 " + line + " 行 CSV 引号格式不正确");
            } else {
                cell.append(ch);
            }
        }
        return rows;
    }

    private record CsvRow(int line, List<String> cells) {}
    public record RowResult(int line, List<String> values, String field, String reason) {}
}
