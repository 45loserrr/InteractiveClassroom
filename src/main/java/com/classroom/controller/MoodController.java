package com.classroom.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.classroom.common.AuthUtil;
import com.classroom.common.Result;
import com.classroom.entity.Classroom;
import com.classroom.entity.Mood;
import com.classroom.entity.MoodBatch;
import com.classroom.mapper.ClassroomMapper;
import com.classroom.mapper.MoodBatchMapper;
import com.classroom.mapper.MoodMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 模块 9：课堂心情反馈（匿名，不进成绩）。
 * - GET    /api/mood/batches  批次列表 + 情绪分布（可按日期过滤/排序）
 * - POST   /api/mood/batch    发起采集，默认限时 60 秒（老师）
 * - PUT    /api/mood/batch/{id} 改问题/表情/延长（老师）
 * - DELETE /api/mood/batch/{id} 删除误发批次（老师）
 * - GET    /api/mood/active   学生端取当前进行中的批次
 * - POST   /api/mood/submit   学生匿名提交表情
 * - GET    /api/mood/detail   表情墙与时间点详情
 * - GET    /api/mood/export   导出匿名明细 CSV
 */
@RestController
@RequestMapping("/api/mood")
@Tag(name = "课堂心情", description = "匿名心情采集、提交与统计")
@PreAuthorize("hasAnyRole('teacher','admin')")
public class MoodController {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final List<String> ALL_TYPES = List.of("happy", "calm", "confused", "tired");
    private static final Map<String, String> LABELS = Map.of(
            "happy", "开心", "calm", "平静", "confused", "困惑", "tired", "疲惫");

    @Autowired private MoodBatchMapper moodBatchMapper;
    @Autowired private MoodMapper       moodMapper;
    @Autowired private ClassroomMapper  classroomMapper;

    /** 批次列表：每个批次带上四种情绪的数量和占比 */
    @Operation(summary = "查询心情采集批次")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/batches")
    public Result batches(@RequestParam Long classroomId,
                          @RequestParam(required = false, defaultValue = "") String start,
                          @RequestParam(required = false, defaultValue = "") String end,
                          @RequestParam(required = false, defaultValue = "start") String sortBy) {
        LocalDate from = parseDay(start);
        LocalDate to = parseDay(end);
        if (start != null && !start.isBlank() && from == null) return Result.error("开始日期格式应为 yyyy-MM-dd");
        if (end != null && !end.isBlank() && to == null) return Result.error("结束日期格式应为 yyyy-MM-dd");
        if (from != null && to != null && from.isAfter(to)) return Result.error("开始日期不能晚于结束日期");

        LambdaQueryWrapper<MoodBatch> wrapper = new LambdaQueryWrapper<MoodBatch>()
                .eq(MoodBatch::getClassroomId, classroomId);
        if (from != null) wrapper.ge(MoodBatch::getStartTime, from.atStartOfDay());
        if (to != null) wrapper.le(MoodBatch::getStartTime, to.plusDays(1).atStartOfDay().minusSeconds(1));
        List<MoodBatch> batches = moodBatchMapper.selectList(wrapper);

        List<Map<String, Object>> rows = new ArrayList<>();
        for (MoodBatch batch : batches) {
            List<Mood> moods = moodsOf(batch.getId());
            Map<String, Object> row = batchRow(batch, moods);
            rows.add(row);
        }

        // 自写排序：start 按开始时间，total 按提交数，confused 按困惑数
        String key = sortBy == null ? "start" : sortBy;
        Comparator<Map<String, Object>> cmp;
        if ("total".equals(key)) {
            cmp = Comparator.comparingInt((Map<String, Object> m) -> (int) m.get("total")).reversed();
        } else if (ALL_TYPES.contains(key)) {
            @SuppressWarnings("unchecked")
            Comparator<Map<String, Object>> typeCmp = (a, b) -> Integer.compare(
                    ((Map<String, Integer>) a.get("counts")).getOrDefault(key, 0),
                    ((Map<String, Integer>) b.get("counts")).getOrDefault(key, 0));
            cmp = typeCmp.reversed();
        } else {
            cmp = Comparator.comparing((Map<String, Object> m) -> str(m.get("startTime"))).reversed();
        }
        rows.sort(cmp);
        return Result.ok(rows);
    }

    /** 发起采集：{ classroomId, question, emojis:"happy,calm", durationSec:60 } */
    @Operation(summary = "发起心情采集")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PostMapping("/batch")
    public Result create(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) return denied;

        Long classroomId = toLong(body.get("classroomId"));
        if (classroomId == null || classroomMapper.selectById(classroomId) == null) {
            return Result.error("课堂不存在");
        }
        String question = str(body.get("question")).trim();
        if (question.isEmpty()) question = "你现在的心情怎么样？";

        String emojis = normalizeEmojis(body.get("emojis"));
        int duration = duration(body.get("durationSec"), 60);
        var now = LocalDateTime.now();

        MoodBatch batch = new MoodBatch();
        batch.setClassroomId(classroomId);
        batch.setQuestion(question);
        batch.setEmojis(emojis);
        batch.setStartTime(now);
        batch.setEndTime(now.plusSeconds(duration));
        batch.setStatus(1);
        var user = AuthUtil.user(request);
        batch.setCreateBy(user == null ? null : user.userId());
        moodBatchMapper.insert(batch);
        return Result.ok(batch);
    }

    /** 修改问题/表情，或延长 endTime（分钟） */
    @Operation(summary = "修改心情采集批次")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PutMapping("/batch/{id}")
    public Result update(@PathVariable Long id, @RequestBody Map<String, Object> body,
                         HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) return denied;

        MoodBatch batch = moodBatchMapper.selectById(id);
        if (batch == null) return Result.error("采集批次不存在");
        if (body.containsKey("question")) {
            String question = str(body.get("question")).trim();
            batch.setQuestion(question.isEmpty() ? "你现在的心情怎么样？" : question);
        }
        if (body.containsKey("emojis")) batch.setEmojis(normalizeEmojis(body.get("emojis")));
        if (body.containsKey("addSec")) {
            int add = duration(body.get("addSec"), 60);
            LocalDateTime base = batch.getEndTime() == null || batch.getEndTime().isBefore(LocalDateTime.now())
                    ? LocalDateTime.now() : batch.getEndTime();
            batch.setEndTime(base.plusSeconds(add));
        }
        if (body.containsKey("status")) batch.setStatus(toLong(body.get("status")) == 1 ? 1 : 0);
        moodBatchMapper.updateById(batch);
        return Result.ok(batch);
    }

    @Operation(summary = "删除心情采集批次")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @DeleteMapping("/batch/{id}")
    public Result delete(@PathVariable Long id, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) return denied;
        if (moodBatchMapper.selectById(id) == null) return Result.error("采集批次不存在");
        // 明细一起删，避免留下孤儿数据
        moodMapper.delete(new LambdaQueryWrapper<Mood>().eq(Mood::getBatchId, id));
        moodBatchMapper.deleteById(id);
        return Result.ok(null);
    }

    /** 学生端：当前还在有效期内的批次 */
    @Operation(summary = "查看进行中的心情采集")
    @PreAuthorize("hasAnyRole('student','admin')")
    @GetMapping("/active")
    public Result active(@RequestParam Long classroomId) {
        LocalDateTime now = LocalDateTime.now();
        List<MoodBatch> list = moodBatchMapper.selectList(
            new LambdaQueryWrapper<MoodBatch>()
                .eq(MoodBatch::getClassroomId, classroomId)
                .eq(MoodBatch::getStatus, 1)
                .le(MoodBatch::getStartTime, now)
                .orderByDesc(MoodBatch::getStartTime));
        for (MoodBatch batch : list) {
            if (batch.getEndTime() == null || batch.getEndTime().isAfter(now)) {
                Map<String, Object> data = new LinkedHashMap<>();
                data.put("batchId", batch.getId());
                data.put("question", batch.getQuestion());
                data.put("emojis", splitTypes(batch.getEmojis()));
                data.put("endTime", batch.getEndTime() == null ? "" : batch.getEndTime().format(TIME));
                return Result.ok(data);
            }
        }
        return Result.ok(null);
    }

    /** 匿名提交：{ batchId, moodType, reason } */
    @Operation(summary = "提交心情反馈")
    @PreAuthorize("hasAnyRole('student','admin')")
    @PostMapping("/submit")
    public Result submit(@RequestBody Map<String, Object> body) {
        Long batchId = toLong(body.get("batchId"));
        if (batchId == null) return Result.error("参数不正确");
        MoodBatch batch = moodBatchMapper.selectById(batchId);
        if (batch == null || batch.getStatus() == null || batch.getStatus() != 1) {
            return Result.error("这次心情采集已结束");
        }
        LocalDateTime now = LocalDateTime.now();
        if (batch.getStartTime() != null && batch.getStartTime().isAfter(now)) {
            return Result.error("还没开始呢");
        }
        if (batch.getEndTime() == null || batch.getEndTime().isBefore(now)) {
            return Result.error("这次心情采集已超时");
        }
        String type = str(body.get("moodType")).trim().toLowerCase();
        if (!ALL_TYPES.contains(type)) return Result.error("表情不合法");
        if (!splitTypes(batch.getEmojis()).contains(type)) return Result.error("这次采集不支持该表情");

        String reason = str(body.get("reason")).trim();
        if (reason.length() > 200) return Result.error("理由最多 200 个字");

        Mood mood = new Mood();
        mood.setBatchId(batchId);
        mood.setMoodType(type);
        mood.setReason(reason);
        mood.setCreateTime(now);
        moodMapper.insert(mood);   // 不写 user_id，真正匿名
        return Result.ok(null);
    }

    /** 表情墙 / 时间点详情 */
    @Operation(summary = "查看心情反馈详情")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/detail")
    public Result detail(@RequestParam Long batchId) {
        MoodBatch batch = moodBatchMapper.selectById(batchId);
        if (batch == null) return Result.error("采集批次不存在");
        List<Mood> moods = moodMapper.selectList(
            new LambdaQueryWrapper<Mood>().eq(Mood::getBatchId, batchId).orderByAsc(Mood::getCreateTime));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Mood m : moods) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", m.getId());
            row.put("moodType", m.getMoodType());
            row.put("moodLabel", LABELS.getOrDefault(m.getMoodType(), m.getMoodType()));
            row.put("reason", m.getReason() == null ? "" : m.getReason());
            row.put("time", m.getCreateTime() == null ? "" : m.getCreateTime().format(TIME));
            rows.add(row);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("question", batch.getQuestion());
        data.put("startTime", batch.getStartTime() == null ? "" : batch.getStartTime().format(TIME));
        data.put("endTime", batch.getEndTime() == null ? "" : batch.getEndTime().format(TIME));
        data.put("rows", rows);
        return Result.ok(data);
    }

    /** 导出匿名明细 CSV */
    @Operation(summary = "导出心情反馈明细")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping(value = "/export", produces = "text/csv;charset=UTF-8")
    public ResponseEntity<byte[]> export(@RequestParam Long classroomId,
                                         @RequestParam(required = false, defaultValue = "") String start,
                                         @RequestParam(required = false, defaultValue = "") String end,
                                         HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return csvError(denied.getMsg());
        }
        LocalDate from = parseDay(start);
        LocalDate to = parseDay(end);
        if (from != null && to != null && from.isAfter(to)) return csvError("开始日期不能晚于结束日期");

        LambdaQueryWrapper<MoodBatch> wrapper = new LambdaQueryWrapper<MoodBatch>()
                .eq(MoodBatch::getClassroomId, classroomId);
        if (from != null) wrapper.ge(MoodBatch::getStartTime, from.atStartOfDay());
        if (to != null) wrapper.le(MoodBatch::getStartTime, to.plusDays(1).atStartOfDay().minusSeconds(1));
        List<MoodBatch> batches = moodBatchMapper.selectList(wrapper);

        StringBuilder csv = new StringBuilder("\uFEFF批次开始时间,心情,匿名理由,提交时间\r\n");
        for (MoodBatch b : batches) {
            for (Mood m : moodsOf(b.getId())) {
                csv.append(b.getStartTime() == null ? "" : b.getStartTime().format(TIME)).append(',')
                   .append(csvCell(LABELS.getOrDefault(m.getMoodType(), str(m.getMoodType())))).append(',')
                   .append(csvCell(m.getReason() == null ? "" : m.getReason())).append(',')
                   .append(m.getCreateTime() == null ? "" : m.getCreateTime().format(TIME)).append("\r\n");
            }
        }
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"mood_" + classroomId + ".csv\"")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    // ============================================================
    // 内部工具
    // ============================================================

    private List<Mood> moodsOf(Long batchId) {
        return moodMapper.selectList(
            new LambdaQueryWrapper<Mood>().eq(Mood::getBatchId, batchId).orderByAsc(Mood::getCreateTime));
    }

    /** 一批次一行：counts 四个键永远都在，前端不用判空 */
    private Map<String, Object> batchRow(MoodBatch batch, List<Mood> moods) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String t : ALL_TYPES) counts.put(t, 0);
        for (Mood m : moods) {
            if (m.getMoodType() != null && counts.containsKey(m.getMoodType())) {
                counts.put(m.getMoodType(), counts.get(m.getMoodType()) + 1);
            }
        }
        Map<String, Object> rates = new LinkedHashMap<>();
        for (String t : ALL_TYPES) rates.put(t, percent(counts.get(t), moods.size()));

        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", batch.getId());
        row.put("question", batch.getQuestion());
        row.put("emojis", splitTypes(batch.getEmojis()));
        row.put("startTime", batch.getStartTime() == null ? "" : batch.getStartTime().format(TIME));
        row.put("endTime", batch.getEndTime() == null ? "" : batch.getEndTime().format(TIME));
        row.put("status", batch.getStatus());
        row.put("counts", counts);
        row.put("rates", rates);
        row.put("total", moods.size());
        return row;
    }

    private List<String> splitTypes(String raw) {
        List<String> list = new ArrayList<>();
        if (raw == null || raw.isBlank()) return ALL_TYPES;
        for (String part : raw.split(",")) {
            String t = part.trim().toLowerCase();
            if (ALL_TYPES.contains(t) && !list.contains(t)) list.add(t);
        }
        return list.isEmpty() ? ALL_TYPES : list;
    }

    private String normalizeEmojis(Object raw) {
        List<String> types = raw instanceof List<?> list
                ? list.stream().map(String::valueOf).map(String::trim).map(String::toLowerCase)
                        .filter(ALL_TYPES::contains).distinct().collect(java.util.stream.Collectors.toList())
                : splitTypes(String.valueOf(raw == null ? "" : raw));
        return String.join(",", types);
    }

    private int duration(Object raw, int defaultValue) {
        Long n = toLong(raw);
        if (n == null) return defaultValue;
        return (int) Math.max(10, Math.min(3600, n));   // 10 秒 ~ 1 小时
    }

    private LocalDate parseDay(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return LocalDate.parse(value.trim(), DateTimeFormatter.ISO_LOCAL_DATE);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private int percent(int part, int total) {
        return total == 0 ? 0 : Math.round(part * 100f / total);
    }

    private Long toLong(Object value) {
        if (value == null) return null;
        try {
            return Long.parseLong(value.toString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String str(Object value) {
        return value == null ? "" : value.toString();
    }

    private ResponseEntity<byte[]> csvError(String msg) {
        byte[] err = ("{\"code\":400,\"msg\":\"" + msg + "\",\"data\":null}")
                .getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.badRequest().contentType(MediaType.APPLICATION_JSON).body(err);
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
