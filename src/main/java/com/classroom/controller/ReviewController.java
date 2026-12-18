package com.classroom.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.classroom.common.AuthUtil;
import com.classroom.common.Result;
import com.classroom.entity.Answer;
import com.classroom.entity.Exercise;
import com.classroom.mapper.AnswerMapper;
import com.classroom.mapper.ExerciseMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;

/** 模块11 答题监控与批改：答卷查询、自动判分、人工改判/评语/雷同、统计、批注详情。 */
@RestController
@RequestMapping("/api/review")
@Tag(name = "答卷批阅", description = "答卷查询、人工批改与雷同分析")
@PreAuthorize("hasAnyRole('teacher','admin')")
public class ReviewController {

    @Autowired private AnswerMapper answerMapper;
    @Autowired private ExerciseMapper exerciseMapper;

    /** 答卷列表：?batchId=1&studentId=2&status=right|wrong，支持老师监控 */
    @Operation(summary = "查询答卷列表")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/list")
    public Result list(@RequestParam(required = false) Long batchId,
                       @RequestParam(required = false) Long studentId,
                       @RequestParam(required = false) String status) {
        QueryWrapper<Answer> w = new QueryWrapper<>();
        if (batchId != null) w.eq("batch_id", batchId);
        if (studentId != null) w.eq("student_id", studentId);
        w.orderByDesc("id");
        List<Map<String, Object>> list = new ArrayList<>();
        for (Answer a : answerMapper.selectList(w)) {
            Exercise e = exerciseMapper.selectById(a.getExerciseId());
            boolean right = e != null && e.getAnswer() != null && e.getAnswer().equalsIgnoreCase(a.getChooseOption());
            if ("right".equals(status) && !right) continue;
            if ("wrong".equals(status) && right) continue;
            Map<String, Object> m = new HashMap<>();
            m.put("id", a.getId());
            m.put("studentId", a.getStudentId());
            m.put("exerciseId", a.getExerciseId());
            m.put("title", e == null ? "" : e.getTitle());
            m.put("chooseOption", a.getChooseOption());
            m.put("rightAnswer", e == null ? "" : e.getAnswer());
            m.put("correct", right);
            m.put("teacherScore", a.getTeacherScore());
            m.put("comment", a.getComment());
            m.put("similarFlag", a.getSimilarFlag());
            list.add(m);
        }
        return Result.ok(list);
    }

    /** 人工改判/评语/雷同标记：{teacherScore:3,comment:"...",similarFlag:1} */
    @Operation(summary = "人工批改答卷")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PutMapping("/{id}")
    public Result review(@PathVariable Long id, @RequestBody Map<String, Object> req,
                         HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) return denied;
        Answer a = answerMapper.selectById(id);
        if (a == null) return Result.error("答卷不存在");
        if (num(req.get("teacherScore")) != null) a.setTeacherScore(num(req.get("teacherScore")).intValue());
        if (req.get("comment") != null) a.setComment(str(req.get("comment")));
        if (num(req.get("similarFlag")) != null) a.setSimilarFlag(num(req.get("similarFlag")).intValue());
        answerMapper.updateById(a);
        return Result.ok("已保存");
    }

    /** 批改统计：总答卷、已批改、正确率、雷同数 */
    @Operation(summary = "查看批阅统计")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/stats")
    public Result stats(@RequestParam(required = false) Long batchId) {
        QueryWrapper<Answer> w = new QueryWrapper<>();
        if (batchId != null) w.eq("batch_id", batchId);
        List<Answer> answers = answerMapper.selectList(w);
        int graded = 0, correct = 0, similar = 0;
        for (Answer a : answers) {
            if (a.getTeacherScore() != null) graded++;
            if (a.getSimilarFlag() != null && a.getSimilarFlag() == 1) similar++;
            Exercise e = exerciseMapper.selectById(a.getExerciseId());
            if (e != null && e.getAnswer() != null && e.getAnswer().equalsIgnoreCase(a.getChooseOption())) correct++;
        }
        int total = answers.size();
        Map<String, Object> data = new HashMap<>();
        data.put("total", total);
        data.put("graded", graded);
        data.put("correctRate", total == 0 ? 0 : Math.round(correct * 1000.0 / total) / 10.0);
        data.put("similar", similar);
        return Result.ok(data);
    }

    /** 雷同提示：相同答案比例超过一半的两份答卷（简化版） */
    @Operation(summary = "查看雷同答卷提示")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/similar")
    public Result similar(@RequestParam(required = false) Long batchId) {
        QueryWrapper<Answer> w = new QueryWrapper<>();
        if (batchId != null) w.eq("batch_id", batchId);
        List<Answer> answers = answerMapper.selectList(w);
        Map<String, Long> count = new HashMap<>();
        for (Answer a : answers) {
            String key = a.getExerciseId() + ":" + a.getChooseOption();
            count.put(key, count.getOrDefault(key, 0L) + 1);
        }
        List<Map<String, Object>> data = new ArrayList<>();
        for (Map.Entry<String, Long> e : count.entrySet()) {
            if (e.getValue() > 1) {
                Map<String, Object> m = new HashMap<>();
                m.put("key", e.getKey());
                m.put("count", e.getValue());
                data.add(m);
            }
        }
        return Result.ok(data);
    }

    /** 逐题批注详情 */
    @Operation(summary = "查看答卷批注详情")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/{id}")
    public Result detail(@PathVariable Long id) {
        Answer a = answerMapper.selectById(id);
        if (a == null) return Result.error("答卷不存在");
        Exercise e = exerciseMapper.selectById(a.getExerciseId());
        Map<String, Object> m = new HashMap<>();
        m.put("answer", a);
        m.put("title", e == null ? "" : e.getTitle());
        m.put("analysis", e == null ? "" : e.getAnalysis());
        m.put("rightAnswer", e == null ? "" : e.getAnswer());
        return Result.ok(m);
    }

    private static String str(Object o) { return o == null ? "" : o.toString().trim(); }
    private static Long num(Object o) {
        if (o == null) return null;
        try { return Long.valueOf(String.valueOf(o)); } catch (Exception e) { return null; }
    }
}
