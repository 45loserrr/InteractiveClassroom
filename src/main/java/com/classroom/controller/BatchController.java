package com.classroom.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.classroom.common.AuthUtil;
import com.classroom.common.Result;
import com.classroom.entity.*;
import com.classroom.mapper.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.text.SimpleDateFormat;
import java.util.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;

/** 模块10 答题批次与出题：批次增删改查、抽题、导出、统计。 */
@RestController
@RequestMapping("/api/batch")
@Tag(name = "答题批次", description = "答题批次、题目、统计与导出")
@PreAuthorize("hasAnyRole('teacher','admin')")
public class BatchController {

    @Autowired private AnswerBatchMapper batchMapper;
    @Autowired private AnswerItemMapper itemMapper;
    @Autowired private ExerciseMapper exerciseMapper;
    @Autowired private AnswerMapper answerMapper;

    private static final SimpleDateFormat FMT = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");

    /** 新建批次：{classroomId,name,startTime,duration,exerciseIds:[1,2]} */
    @Operation(summary = "新建答题批次")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PostMapping
    public Result create(@RequestBody Map<String, Object> req, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) return denied;
        Long classroomId = num(req.get("classroomId"));
        String name = str(req.get("name"));
        if (classroomId == null || name.isEmpty()) return Result.error("课堂和名称必填");

        AnswerBatch b = new AnswerBatch();
        b.setClassroomId(classroomId);
        b.setName(name);
        b.setAnswerType("single");
        b.setStartTime(parse(req.get("startTime")));
        b.setDuration(num(req.get("duration")) == null ? 0 : num(req.get("duration")).intValue());
        b.setStatus(0);
        batchMapper.insert(b);

        addItems(b.getId(), req.get("exerciseIds"));
        return Result.ok(b);
    }

    /** 从题库抽题入批次（也用于开考前增删题目） */
    @Operation(summary = "保存批次题目")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PostMapping("/{id}/items")
    public Result addItems(@PathVariable Long id, @RequestBody Map<String, Object> req, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) return denied;
        AnswerBatch b = batchMapper.selectById(id);
        if (b == null) return Result.error("批次不存在");
        if (b.getStatus() != null && b.getStatus() > 1) return Result.error("已结束或作废的批次不能改题目");
        itemMapper.delete(new QueryWrapper<AnswerItem>().eq("batch_id", id));
        addItems(id, req.get("exerciseIds"));
        return Result.ok("已保存题目");
    }

    private void addItems(Long batchId, Object raw) {
        if (!(raw instanceof List)) return;
        int sort = 0;
        for (Object o : (List<?>) raw) {
            Long eid = num(o);
            if (eid == null || exerciseMapper.selectById(eid) == null) continue;
            AnswerItem item = new AnswerItem();
            item.setBatchId(batchId);
            item.setExerciseId(eid);
            item.setScore(5);
            item.setSort(sort++);
            itemMapper.insert(item);
        }
    }

    /** 批次列表：?classroomId=1&sortBy=startTime|status */
    @Operation(summary = "查询答题批次列表")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/list")
    public Result list(@RequestParam(required = false) Long classroomId,
                       @RequestParam(required = false, defaultValue = "id") String sortBy) {
        QueryWrapper<AnswerBatch> w = new QueryWrapper<>();
        if (classroomId != null) w.eq("classroom_id", classroomId);
        if ("startTime".equals(sortBy)) w.orderByAsc("start_time");
        else if ("status".equals(sortBy)) w.orderByAsc("status");
        else w.orderByDesc("id");
        return Result.ok(batchMapper.selectList(w));
    }

    /** 批次详情：批次 + 题目（老师端带答案） */
    @Operation(summary = "查看答题批次详情")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/{id}")
    public Result detail(@PathVariable Long id) {
        AnswerBatch b = batchMapper.selectById(id);
        if (b == null) return Result.error("批次不存在");
        List<AnswerItem> items = itemMapper.selectList(
            new QueryWrapper<AnswerItem>().eq("batch_id", id).orderByAsc("sort"));
        List<Map<String, Object>> qs = new ArrayList<>();
        for (AnswerItem item : items) {
            Exercise e = exerciseMapper.selectById(item.getExerciseId());
            if (e == null) continue;
            Map<String, Object> m = new HashMap<>();
            m.put("itemId", item.getId());
            m.put("exerciseId", e.getId());
            m.put("title", e.getTitle());
            m.put("options", e.getOptions());
            m.put("answer", e.getAnswer());
            m.put("analysis", e.getAnalysis());
            m.put("score", item.getScore());
            qs.add(m);
        }
        Map<String, Object> data = new HashMap<>();
        data.put("batch", b);
        data.put("questions", qs);
        return Result.ok(data);
    }

    /** 学生端拉题（不含答案） */
    @Operation(summary = "获取批次题目")
    @PreAuthorize("hasAnyRole('teacher','student','admin')")
    @GetMapping("/{id}/questions")
    public Result questions(@PathVariable Long id) {
        List<AnswerItem> items = itemMapper.selectList(
            new QueryWrapper<AnswerItem>().eq("batch_id", id).orderByAsc("sort"));
        List<Map<String, Object>> qs = new ArrayList<>();
        for (AnswerItem item : items) {
            Exercise e = exerciseMapper.selectById(item.getExerciseId());
            if (e == null) continue;
            Map<String, Object> m = new HashMap<>();
            m.put("exerciseId", e.getId());
            m.put("title", e.getTitle());
            m.put("options", e.getOptions());
            qs.add(m);
        }
        return Result.ok(qs);
    }

    /** 延长时限 / 改状态：{duration:600,status:1} */
    @Operation(summary = "修改答题批次")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PutMapping("/{id}")
    public Result update(@PathVariable Long id, @RequestBody Map<String, Object> req, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) return denied;
        AnswerBatch b = batchMapper.selectById(id);
        if (b == null) return Result.error("批次不存在");
        if (num(req.get("duration")) != null) b.setDuration(num(req.get("duration")).intValue());
        if (num(req.get("status")) != null) b.setStatus(num(req.get("status")).intValue());
        if (!str(req.get("name")).isEmpty()) b.setName(str(req.get("name")));
        batchMapper.updateById(b);
        return Result.ok("已保存");
    }

    /** 删除未开始批次（status=0），连带删题目 */
    @Transactional
    @Operation(summary = "删除答题批次")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @DeleteMapping("/{id}")
    public Result delete(@PathVariable Long id, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) return denied;
        AnswerBatch b = batchMapper.selectById(id);
        if (b == null) return Result.error("批次不存在");
        if (b.getStatus() != null && b.getStatus() != 0 && b.getStatus() != 3)
            return Result.error("已开始的批次不能删除，请改用作废");
        itemMapper.delete(new QueryWrapper<AnswerItem>().eq("batch_id", id));
        batchMapper.deleteById(id);
        return Result.ok("已删除");
    }

    /** 统计：参与人数、平均分、逐题正确率 */
    @Operation(summary = "查看批次答题统计")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/{id}/stats")
    public Result stats(@PathVariable Long id) {
        List<Answer> answers = answerMapper.selectList(new QueryWrapper<Answer>().eq("batch_id", id));
        Set<Long> students = new HashSet<>();
        int total = 0, correct = 0, score = 0;
        for (Answer a : answers) {
            students.add(a.getStudentId());
            Exercise e = exerciseMapper.selectById(a.getExerciseId());
            if (e == null) continue;
            total++;
            boolean ok = e.getAnswer() != null && e.getAnswer().equalsIgnoreCase(a.getChooseOption());
            if (ok) correct++;
            AnswerItem item = itemMapper.selectOne(new QueryWrapper<AnswerItem>()
                .eq("batch_id", id).eq("exercise_id", a.getExerciseId()).last("limit 1"));
            if (ok && item != null) score += item.getScore();
        }
        Map<String, Object> data = new HashMap<>();
        data.put("joinCount", students.size());
        data.put("answerCount", total);
        data.put("avgScore", total == 0 ? 0 : Math.round(score * 10.0 / students.size()) / 10.0);
        data.put("correctRate", total == 0 ? 0 : Math.round(correct * 1000.0 / total) / 10.0);
        return Result.ok(data);
    }

    /** 导出批次题目与答案 CSV（老师端） */
    @Operation(summary = "导出批次题目")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/{id}/export")
    public String export(@PathVariable Long id, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) return "";
        AnswerBatch b = batchMapper.selectById(id);
        if (b == null) return "";
        StringBuilder sb = new StringBuilder("题号,题干,选项,正确答案,分值\n");
        List<AnswerItem> items = itemMapper.selectList(
            new QueryWrapper<AnswerItem>().eq("batch_id", id).orderByAsc("sort"));
        int i = 1;
        for (AnswerItem item : items) {
            Exercise e = exerciseMapper.selectById(item.getExerciseId());
            if (e == null) continue;
            sb.append(i++).append(',').append(csv(e.getTitle())).append(',')
              .append(csv(e.getOptions())).append(',').append(csv(e.getAnswer())).append(',')
              .append(item.getScore()).append('\n');
        }
        return sb.toString();
    }

    private static String csv(String s) {
        if (s == null) return "";
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    private static Long num(Object o) {
        if (o == null) return null;
        try { return Long.valueOf(String.valueOf(o)); } catch (Exception e) { return null; }
    }

    private static String str(Object o) { return o == null ? "" : String.valueOf(o).trim(); }

    private static java.util.Date parse(Object o) {
        if (o == null) return new Date();
        try { return FMT.parse(String.valueOf(o)); } catch (Exception e) { return new Date(); }
    }
}
