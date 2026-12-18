package com.classroom.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.classroom.common.AuthUtil;
import com.classroom.common.Result;
import com.classroom.entity.*;
import com.classroom.mapper.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;

/** 模块22 在线练习：练习=不记分批次，即时判对错+解析；复用 answer 表，错题自动进错题本。 */
@RestController
@RequestMapping("/api/practice")
@Tag(name = "在线练习", description = "练习创建、作答与统计")
@PreAuthorize("hasAnyRole('teacher','admin')")
public class PracticeController {

    @Autowired private AnswerBatchMapper batchMapper;
    @Autowired private AnswerItemMapper itemMapper;
    @Autowired private ExerciseMapper exerciseMapper;
    @Autowired private AnswerMapper answerMapper;

    /** 新建练习：{classroomId,name,exerciseIds:[1,2],endTime} */
    @Operation(summary = "创建在线练习")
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
        b.setAnswerType("practice");
        b.setStartTime(new Date());
        b.setStatus(1);
        batchMapper.insert(b);

        if (req.get("exerciseIds") instanceof List) {
            int sort = 0;
            for (Object o : (List<?>) req.get("exerciseIds")) {
                Long eid = num(o);
                if (eid == null || exerciseMapper.selectById(eid) == null) continue;
                AnswerItem item = new AnswerItem();
                item.setBatchId(b.getId());
                item.setExerciseId(eid);
                item.setScore(0);   // 练习不记分
                item.setSort(sort++);
                itemMapper.insert(item);
            }
        }
        return Result.ok(b);
    }

    /** 练习列表：?classroomId=1&sortBy=id|name */
    @Operation(summary = "查询在线练习列表")
    @PreAuthorize("hasAnyRole('teacher','student','admin')")
    @GetMapping("/list")
    public Result list(@RequestParam(required = false) Long classroomId,
                       @RequestParam(required = false, defaultValue = "id") String sortBy) {
        QueryWrapper<AnswerBatch> w = new QueryWrapper<>();
        w.eq("answer_type", "practice");
        if (classroomId != null) w.eq("classroom_id", classroomId);
        if ("name".equals(sortBy)) w.orderByAsc("name");
        else w.orderByDesc("id");
        return Result.ok(batchMapper.selectList(w));
    }

    /** 练习详情 + 题目（学生端不返回答案） */
    @Operation(summary = "查看练习详情")
    @PreAuthorize("hasAnyRole('teacher','student','admin')")
    @GetMapping("/{id}")
    public Result detail(@PathVariable Long id) {
        AnswerBatch b = batchMapper.selectById(id);
        if (b == null) return Result.error("练习不存在");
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
        Map<String, Object> data = new HashMap<>();
        data.put("practice", b);
        data.put("questions", qs);
        return Result.ok(data);
    }

    /** 提交一题：即时判对错 + 解析，错题自动进错题本（answer 表存在即错题本可见） */
    @Operation(summary = "提交练习答案")
    @PreAuthorize("hasAnyRole('student','admin')")
    @PostMapping("/{id}/answer")
    public Result answer(@PathVariable Long id, @RequestBody Map<String, Object> req) {
        Long exerciseId = num(req.get("exerciseId"));
        Long studentId = num(req.get("studentId"));
        String choose = str(req.get("chooseOption")).toUpperCase();
        if (exerciseId == null || studentId == null || choose.isEmpty()) return Result.error("参数不完整");

        Exercise e = exerciseMapper.selectById(exerciseId);
        if (e == null) return Result.error("题目不存在");
        // 同一练习同一题只能答一次
        Long count = answerMapper.selectCount(new QueryWrapper<Answer>()
            .eq("batch_id", id).eq("exercise_id", exerciseId).eq("student_id", studentId));
        if (count != null && count > 0) return Result.error("你这题已经练过了");

        boolean correct = e.getAnswer() != null && e.getAnswer().equalsIgnoreCase(choose);
        Answer a = new Answer();
        a.setBatchId(id);
        a.setExerciseId(exerciseId);
        a.setStudentId(studentId);
        a.setChooseOption(choose);
        answerMapper.insert(a);

        Map<String, Object> data = new HashMap<>();
        data.put("correct", correct);
        data.put("rightAnswer", e.getAnswer());
        data.put("analysis", e.getAnalysis());
        return Result.ok(data);
    }

    /** 改名称/开放时间/状态：{name,status} */
    @Operation(summary = "修改在线练习")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PutMapping("/{id}")
    public Result update(@PathVariable Long id, @RequestBody Map<String, Object> req, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) return denied;
        AnswerBatch b = batchMapper.selectById(id);
        if (b == null) return Result.error("练习不存在");
        if (!str(req.get("name")).isEmpty()) b.setName(str(req.get("name")));
        if (num(req.get("status")) != null) b.setStatus(num(req.get("status")).intValue());
        batchMapper.updateById(b);
        return Result.ok("已保存");
    }

    /** 删除练习（有作答的改为归档 status=3） */
    @Operation(summary = "删除在线练习")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @DeleteMapping("/{id}")
    public Result delete(@PathVariable Long id, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) return denied;
        AnswerBatch b = batchMapper.selectById(id);
        if (b == null) return Result.error("练习不存在");
        Long count = answerMapper.selectCount(new QueryWrapper<Answer>().eq("batch_id", id));
        if (count != null && count > 0) {
            b.setStatus(3);   // 归档，保留作答
            batchMapper.updateById(b);
            return Result.ok("已有作答，已归档");
        }
        itemMapper.delete(new QueryWrapper<AnswerItem>().eq("batch_id", id));
        batchMapper.deleteById(id);
        return Result.ok("已删除");
    }

    /** 批量导题进练习 */
    @Operation(summary = "向练习导入题目")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PostMapping("/{id}/import")
    public Result importQuestions(@PathVariable Long id, @RequestBody Map<String, Object> req,
                                  HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) return denied;
        if (!(req.get("exerciseIds") instanceof List)) return Result.error("没有题目");
        int n = 0;
        for (Object o : (List<?>) req.get("exerciseIds")) {
            Long eid = num(o);
            if (eid == null || exerciseMapper.selectById(eid) == null) continue;
            Long count = itemMapper.selectCount(new QueryWrapper<AnswerItem>()
                .eq("batch_id", id).eq("exercise_id", eid));
            if (count != null && count > 0) continue;
            AnswerItem item = new AnswerItem();
            item.setBatchId(id);
            item.setExerciseId(eid);
            item.setScore(0);
            item.setSort(n);
            itemMapper.insert(item);
            n++;
        }
        return Result.ok("导入 " + n + " 题");
    }

    /** 练习统计：人次、正确率、薄弱题目（正确率最低的题） */
    @Operation(summary = "查看练习统计")
    @PreAuthorize("hasAnyRole('teacher','student','admin')")
    @GetMapping("/{id}/stats")
    public Result stats(@PathVariable Long id) {
        List<Answer> answers = answerMapper.selectList(new QueryWrapper<Answer>().eq("batch_id", id));
        Set<Long> students = new HashSet<>();
        Map<Long, int[]> byExercise = new HashMap<>();   // 题号 -> [答对数, 总数]
        int correct = 0;
        for (Answer a : answers) {
            students.add(a.getStudentId());
            Exercise e = exerciseMapper.selectById(a.getExerciseId());
            if (e == null) continue;
            boolean ok = e.getAnswer() != null && e.getAnswer().equalsIgnoreCase(a.getChooseOption());
            if (ok) correct++;
            int[] c = byExercise.computeIfAbsent(a.getExerciseId(), k -> new int[2]);
            c[1]++;
            if (ok) c[0]++;
        }
        List<Map<String, Object>> weak = new ArrayList<>();
        for (Map.Entry<Long, int[]> e : byExercise.entrySet()) {
            Exercise ex = exerciseMapper.selectById(e.getKey());
            Map<String, Object> m = new HashMap<>();
            m.put("title", ex == null ? "" : ex.getTitle());
            m.put("rate", Math.round(e.getValue()[0] * 1000.0 / e.getValue()[1]) / 10.0);
            weak.add(m);
        }
        weak.sort((a, b) -> Double.compare((Double) a.get("rate"), (Double) b.get("rate")));
        Map<String, Object> data = new HashMap<>();
        data.put("personCount", students.size());
        data.put("answerCount", answers.size());
        data.put("correctRate", answers.isEmpty() ? 0 : Math.round(correct * 1000.0 / answers.size()) / 10.0);
        data.put("weak", weak);
        return Result.ok(data);
    }

    private static String str(Object o) { return o == null ? "" : o.toString().trim(); }
    private static Long num(Object o) {
        if (o == null) return null;
        try { return Long.valueOf(String.valueOf(o)); } catch (Exception e) { return null; }
    }
}
