package com.classroom.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.classroom.common.Result;
import com.classroom.entity.Answer;
import com.classroom.entity.Exercise;
import com.classroom.mapper.AnswerMapper;
import com.classroom.mapper.ExerciseMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;

@RestController
@RequestMapping("/api/answer")
@Tag(name = "课堂答题", description = "提交答案、查看答题记录与错题本")
@PreAuthorize("hasAnyRole('student','admin')")
public class AnswerController {

    @Autowired
    private AnswerMapper answerMapper;

    // M2 的题目 Mapper，只读不改
    @Autowired
    private ExerciseMapper exerciseMapper;

    @Operation(summary = "提交课堂答题")
    @PreAuthorize("hasAnyRole('student','admin')")
    @PostMapping
    public Result submit(@RequestBody Answer req) {
        Long exerciseId = req.getExerciseId();
        Long studentId = req.getStudentId();
        String choose = req.getChooseOption() == null ? "" : req.getChooseOption().trim().toUpperCase();

        if (exerciseId == null || studentId == null || choose.isEmpty()) {
            return Result.error("参数不完整");
        }
        // 选项只能是 A/B/C/D，挡掉乱传的脏数据
        if (!choose.matches("[ABCD]")) {
            return Result.error("选项只能是 A/B/C/D");
        }

        // 1. 题目必须存在
        Exercise exercise = exerciseMapper.selectById(exerciseId);
        if (exercise == null) {
            return Result.error("题目不存在");
        }

        // 同一学生同一题/同一批次只允许答一次；课堂正式答题只与 batch_id 为空的行判重
        QueryWrapper<Answer> wrapper = new QueryWrapper<>();
        wrapper.eq("exercise_id", exerciseId).eq("student_id", studentId);
        if (req.getBatchId() != null) {
            wrapper.eq("batch_id", req.getBatchId());
        } else {
            wrapper.isNull("batch_id");
        }
        Long count = answerMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            return Result.error("你已经答过这题了");
        }

        // 3. 后端判对错：拿题目的 answer 比对学生选的
        String right = exercise.getAnswer();
        boolean correct = right != null && right.equalsIgnoreCase(choose);

        // 4. 存答题记录
        Answer answer = new Answer();
        answer.setBatchId(req.getBatchId());
        answer.setExerciseId(exerciseId);
        answer.setStudentId(studentId);
        answer.setChooseOption(choose);
        answerMapper.insert(answer);

        // 5. 返回结果
        Map<String, Object> data = new HashMap<>();
        data.put("correct", correct);
        data.put("rightAnswer", right);
        data.put("analysis", exercise.getAnalysis());
        return Result.ok("提交成功", data);
    }

    @Operation(summary = "查看我的答题记录")
    @PreAuthorize("hasAnyRole('student','admin')")
    @GetMapping("/my")
    public Result my(@RequestParam Long studentId) {
        if (studentId == null || studentId <= 0) {
            return Result.error("参数错误");
        }

        // 1. 查这个学生的所有答题记录
        QueryWrapper<Answer> wrapper = new QueryWrapper<>();
        wrapper.eq("student_id", studentId).orderByAsc("id");
        List<Answer> answers = answerMapper.selectList(wrapper);

        // 2. 逐条关联题目，取出题干/选项/正确答案，并判断对错
        List<Map<String, Object>> list = new ArrayList<>();
        int correctCount = 0;
        for (Answer answer : answers) {
            Exercise exercise = exerciseMapper.selectById(answer.getExerciseId());
            if (exercise == null) {
                continue; // 题目被删了就跳过
            }
            String right = exercise.getAnswer();
            boolean correct = right != null && right.equalsIgnoreCase(answer.getChooseOption());
            if (correct) {
                correctCount++;
            }

            Map<String, Object> item = new HashMap<>();
            item.put("exerciseId", exercise.getId());
            item.put("title", exercise.getTitle());
            item.put("options", exercise.getOptions());
            item.put("chooseOption", answer.getChooseOption());
            item.put("rightAnswer", right);
            item.put("correct", correct);
            list.add(item);
        }

        // 3. 正确率：答对数 / 总题数，保留 1 位小数（2/3 -> 66.7）
        double rate = list.isEmpty() ? 0 : Math.round(correctCount * 1000.0 / list.size()) / 10.0;

        Map<String, Object> data = new HashMap<>();
        data.put("list", list);
        data.put("total", list.size());
        data.put("correctCount", correctCount);
        data.put("rate", rate);
        return Result.ok(data);
    }

    @Operation(summary = "查看我的错题本")
    @PreAuthorize("hasAnyRole('student','admin')")
    @GetMapping("/wrong")
    public Result wrong(@RequestParam Long studentId, @RequestParam Long classroomId) {
        if (studentId == null || studentId <= 0 || classroomId == null || classroomId <= 0) {
            return Result.error("参数错误");
        }

        // 1. 查这个学生的所有答题记录
        QueryWrapper<Answer> wrapper = new QueryWrapper<>();
        wrapper.eq("student_id", studentId).orderByAsc("id");
        List<Answer> answers = answerMapper.selectList(wrapper);

        // 2. 逐条查题目：只留当前课堂、答错的；题目被删就跳过
        List<Map<String, Object>> list = new ArrayList<>();
        for (Answer answer : answers) {
            Exercise exercise = exerciseMapper.selectById(answer.getExerciseId());
            if (exercise == null) {
                continue;
            }
            if (!classroomId.equals(exercise.getClassroomId())) {
                continue; // 只看当前课堂
            }
            String right = exercise.getAnswer();
            boolean correct = right != null && right.equalsIgnoreCase(answer.getChooseOption());
            if (correct) {
                continue; // 答对的不进错题本
            }

            Map<String, Object> item = new HashMap<>();
            item.put("exerciseId", exercise.getId());
            item.put("title", exercise.getTitle());
            item.put("options", exercise.getOptions());
            item.put("chooseOption", answer.getChooseOption());
            item.put("rightAnswer", right);
            list.add(item);
        }
        return Result.ok(list);
    }
}
