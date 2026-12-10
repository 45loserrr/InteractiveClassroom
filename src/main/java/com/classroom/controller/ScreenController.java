package com.classroom.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * 大屏数据接口：GET /api/screen/stats?classroomId=1
 * 返回课堂信息、签到/答题人数、班级正确率、每道题的选项分布。
 */
@RestController
@RequestMapping("/api/screen")
public class ScreenController {
    @Autowired private ClassroomMapper classroomMapper;  // M2 课堂
    @Autowired private UserMapper       userMapper;       // PM 用户
    @Autowired private CheckinMapper    checkinMapper;    // M1 签到
    @Autowired private ExerciseMapper   exerciseMapper;   // M2 题目
    @Autowired private AnswerMapper     answerMapper;     // M4 答题

    @GetMapping("/stats")
    public Result stats(@RequestParam Long classroomId) {
        Classroom classroom = classroomMapper.selectById(classroomId);
        if (classroom == null) {
            return Result.error("课堂不存在");
        }

        // 学生总数
        Long studentCount = userMapper.selectCount(
            new LambdaQueryWrapper<User>().eq(User::getRole, "student"));

        // 本课堂签到人数
        Long checkinCount = checkinMapper.selectCount(
            new LambdaQueryWrapper<Checkin>().eq(Checkin::getClassroomId, classroomId));

        // 本课堂题目，按发题顺序
        List<Exercise> exercises = exerciseMapper.selectList(
            new LambdaQueryWrapper<Exercise>()
                .eq(Exercise::getClassroomId, classroomId)
                .orderByAsc(Exercise::getId));

        // 答题表没有 classroom_id，先拿题目 id 再 in 查
        Map<Long, List<Answer>> answersByExercise = new HashMap<>();
        if (!exercises.isEmpty()) {
            List<Long> exerciseIds = new ArrayList<>();
            for (Exercise e : exercises) {
                exerciseIds.add(e.getId());
            }
            List<Answer> answers = answerMapper.selectList(
                new LambdaQueryWrapper<Answer>().in(Answer::getExerciseId, exerciseIds));
            for (Answer a : answers) {
                answersByExercise.computeIfAbsent(a.getExerciseId(), k -> new ArrayList<>()).add(a);
            }
        }

        // 逐题统计 ABCD 人数和正确率
        List<Map<String, Object>> exerciseList = new ArrayList<>();
        int allAnswerCount = 0;
        int allCorrectCount = 0;

        for (int i = 0; i < exercises.size(); i++) {
            Exercise exercise = exercises.get(i);
            List<Answer> answers = answersByExercise.getOrDefault(exercise.getId(), Collections.emptyList());

            // 四个选项先占位，前端不用判空
            Map<String, Integer> optionCount = new LinkedHashMap<>();
            optionCount.put("A", 0);
            optionCount.put("B", 0);
            optionCount.put("C", 0);
            optionCount.put("D", 0);

            int correctCount = 0;
            for (Answer answer : answers) {
                String choose = answer.getChooseOption() == null
                        ? "" : answer.getChooseOption().trim().toUpperCase();
                if (optionCount.containsKey(choose)) {
                    optionCount.put(choose, optionCount.get(choose) + 1);
                }
                // 和 M4 判分一致
                if (exercise.getAnswer() != null && exercise.getAnswer().equalsIgnoreCase(choose)) {
                    correctCount++;
                }
            }

            int total = answers.size();
            allAnswerCount += total;
            allCorrectCount += correctCount;

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("index", i + 1);
            item.put("exerciseId", exercise.getId());
            item.put("title", exercise.getTitle());
            item.put("options", splitOptions(exercise.getOptions()));
            item.put("optionCount", optionCount);
            item.put("total", total);
            item.put("correctOption", exercise.getAnswer());
            item.put("analysis", exercise.getAnalysis());  // 可能为空
            item.put("correctCount", correctCount);
            item.put("correctRate", rate(correctCount, total));
            exerciseList.add(item);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("classroomName", classroom.getName());
        data.put("classroomCode", classroom.getCode());
        data.put("studentCount", studentCount);
        data.put("checkinCount", checkinCount);
        data.put("answerCount", allAnswerCount);
        data.put("correctCount", allCorrectCount);
        data.put("correctRate", rate(allCorrectCount, allAnswerCount));
        data.put("exercises", exerciseList);

        return Result.ok(data);
    }

    /** 选项按 | 拆开："A.80|B.443" → ["A.80","B.443"] */
    private List<String> splitOptions(String options) {
        List<String> list = new ArrayList<>();
        if (options == null || options.trim().isEmpty()) {
            return list;
        }
        for (String part : options.split("\\|")) {
            if (!part.trim().isEmpty()) {
                list.add(part.trim());
            }
        }
        return list;
    }

    /** 整数百分比，没人作答返回 0 */
    private int rate(int correct, int total) {
        return total == 0 ? 0 : Math.round(correct * 100f / total);
    }
}
