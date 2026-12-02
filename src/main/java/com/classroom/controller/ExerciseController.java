package com.classroom.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.classroom.common.Result;
import com.classroom.entity.Classroom;
import com.classroom.entity.Exercise;
import com.classroom.mapper.ClassroomMapper;
import com.classroom.mapper.ExerciseMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 发题与题库相关接口（M2 负责）。
 *
 * POST /api/exercise              发布题目
 * GET  /api/exercise/list         题目列表（给 M4 答题页用，绝对不返回 answer）
 * GET  /api/exercise/bank         题库（老师端，可按课堂/关键词筛选，带 answer）
 * POST /api/exercise/copy         把一道题复制到另一个课堂
 */
@RestController
@RequestMapping("/api/exercise")
public class ExerciseController {

    /** 选项固定 4 个（A/B/C/D），前端和这里口径一致，统一按 4 个校验 */
    private static final int OPTION_COUNT = 4;

    /** 合法答案字母 */
    private static final String ANSWER_LETTERS = "ABCD";

    /** 题干最长 500 字，和前端 maxlength 一致 */
    private static final int MAX_TITLE_LENGTH = 500;

    @Autowired
    private ExerciseMapper exerciseMapper;

    /** 发题与题库要确认课堂真的存在、属于哪节课，只读不改别人的类 */
    @Autowired
    private ClassroomMapper classroomMapper;

    /**
     * 发布题目。
     * 请求：{ "classroomId": 1, "title": "...", "options": "A.80|B.443|C.8080|D.3306", "answer": "A" }
     * 返回：{ "id": 1 }
     */
    @PostMapping
    public Result publish(@RequestBody Exercise exercise) {
        Long classroomId = exercise.getClassroomId();
        if (classroomId == null) {
            return Result.error("课堂 id 不能为空，请先建课");
        }

        Classroom classroom = classroomMapper.selectById(classroomId);
        if (classroom == null) {
            return Result.error("课堂不存在，请刷新页面重新选课堂");
        }

        String title = trim(exercise.getTitle());
        if (title.isEmpty()) {
            return Result.error("题干不能为空");
        }
        if (title.length() > MAX_TITLE_LENGTH) {
            return Result.error("题干最多 500 个字");
        }

        String options = trim(exercise.getOptions());
        if (options.isEmpty()) {
            return Result.error("四个选项都要填");
        }

        // 契约规定选项用 | 分隔，这里按 | 拆开校验，顺带去掉空选项
        String[] parts = options.split("\\|");
        List<String> validOptions = new ArrayList<>();
        for (String part : parts) {
            String item = trim(part);
            if (!item.isEmpty()) {
                validOptions.add(item);
            }
        }
        // 前后端统一口径：必须正好 4 个选项
        if (validOptions.size() < OPTION_COUNT) {
            return Result.error("四个选项都要填，现在只填了 " + validOptions.size() + " 个");
        }
        if (validOptions.size() > OPTION_COUNT) {
            return Result.error("选项最多 4 个（A/B/C/D），现在是 " + validOptions.size() + " 个");
        }

        String answer = trim(exercise.getAnswer()).toUpperCase();
        if (answer.isEmpty()) {
            return Result.error("请选择正确答案");
        }
        int answerIndex = ANSWER_LETTERS.indexOf(answer);
        if (answer.length() != 1 || answerIndex < 0) {
            return Result.error("正确答案只能是 A、B、C、D");
        }
        if (answerIndex >= validOptions.size()) {
            return Result.error("正确答案超出了已填选项的数量");
        }

        Exercise row = new Exercise();
        row.setClassroomId(classroomId);
        row.setTitle(title);
        row.setOptions(String.join("|", validOptions));
        row.setAnswer(answer);
        exerciseMapper.insert(row);

        Map<String, Object> data = new HashMap<>();
        data.put("id", row.getId());
        return Result.ok("发布成功", data);
    }

    /**
     * 题目列表（M4 答题页用）。
     * 只返回 id / classroomId / title / options，answer 绝不能出现在这里，
     * 否则学生打开 F12 就能看到答案。
     */
    @GetMapping("/list")
    public Result list(@RequestParam(required = false) Long classroomId) {
        if (classroomId == null) {
            return Result.error("课堂 id 不能为空");
        }

        QueryWrapper<Exercise> wrapper = new QueryWrapper<>();
        wrapper.eq("classroom_id", classroomId);
        // 按发布顺序排，先发的在前
        wrapper.orderByAsc("id");

        List<Exercise> rows = exerciseMapper.selectList(wrapper);

        List<Map<String, Object>> data = new ArrayList<>();
        for (Exercise row : rows) {
            Map<String, Object> item = new HashMap<>();
            item.put("id", row.getId());
            item.put("classroomId", row.getClassroomId());
            item.put("title", row.getTitle());
            item.put("options", row.getOptions());
            // 这里故意不放 answer
            data.add(item);
        }
        return Result.ok(data);
    }

    /**
     * 题库（老师端专用）。
     * GET /api/exercise/bank?teacherId=1&classroomId=&keyword=
     * classroomId 为空表示该老师的全部课堂；keyword 按题干模糊匹配。
     * 老师端可以看答案，所以这里返回 answer。
     */
    @GetMapping("/bank")
    public Result bank(@RequestParam(required = false) Long teacherId,
                       @RequestParam(required = false) Long classroomId,
                       @RequestParam(required = false) String keyword) {
        if (teacherId == null) {
            return Result.error("teacherId 不能为空");
        }

        // 先拿到这个老师名下的课堂，题库范围限定在自己的课堂内
        QueryWrapper<Classroom> cw = new QueryWrapper<>();
        cw.eq("teacher_id", teacherId);
        List<Classroom> classrooms = classroomMapper.selectList(cw);

        Map<Long, String> nameById = new HashMap<>();
        List<Long> ids = new ArrayList<>();
        for (Classroom c : classrooms) {
            nameById.put(c.getId(), c.getName());
            ids.add(c.getId());
        }

        if (ids.isEmpty()) {
            // 一节课都没有，返回空数组而不是报错，页面显示"暂无题目"即可
            return Result.ok(new ArrayList<Map<String, Object>>());
        }

        if (classroomId != null && !nameById.containsKey(classroomId)) {
            return Result.error("这节课不在你名下，换一节课再查");
        }

        QueryWrapper<Exercise> wrapper = new QueryWrapper<>();
        if (classroomId != null) {
            wrapper.eq("classroom_id", classroomId);
        } else {
            wrapper.in("classroom_id", ids);
        }
        String kw = trim(keyword);
        if (!kw.isEmpty()) {
            wrapper.like("title", kw);
        }
        // 新发的题排在前面，老师找刚出的题不用往下翻
        wrapper.orderByDesc("id");

        List<Exercise> rows = exerciseMapper.selectList(wrapper);

        List<Map<String, Object>> data = new ArrayList<>();
        for (Exercise row : rows) {
            Map<String, Object> item = new HashMap<>();
            item.put("id", row.getId());
            item.put("classroomId", row.getClassroomId());
            item.put("classroomName", nameById.get(row.getClassroomId()));
            item.put("title", row.getTitle());
            item.put("options", row.getOptions());
            item.put("answer", row.getAnswer());
            data.add(item);
        }
        return Result.ok(data);
    }

    /**
     * 复制题目到另一个课堂。
     * 请求：{ "exerciseId": 3, "targetClassroomId": 2 }
     * 返回：{ "id": 8, "classroomId": 2, "classroomName": "数据结构" }
     *
     * 只允许在自己的课堂之间复制：源题所在课堂和目标课堂的 teacherId 必须一致，
     * 否则一个老师可以往别人课堂里塞题。
     */
    @PostMapping("/copy")
    public Result copy(@RequestBody Map<String, Object> body) {
        Long exerciseId = toLong(body.get("exerciseId"));
        Long targetClassroomId = toLong(body.get("targetClassroomId"));

        if (exerciseId == null) {
            return Result.error("请先选一道要复制的题");
        }
        if (targetClassroomId == null) {
            return Result.error("请选择要复制到哪节课");
        }

        Exercise source = exerciseMapper.selectById(exerciseId);
        if (source == null) {
            return Result.error("这道题不存在，刷新一下题库再试");
        }

        Classroom sourceClassroom = classroomMapper.selectById(source.getClassroomId());
        Classroom targetClassroom = classroomMapper.selectById(targetClassroomId);
        if (sourceClassroom == null) {
            return Result.error("原题所在的课堂已不存在");
        }
        if (targetClassroom == null) {
            return Result.error("目标课堂不存在，请刷新页面重新选课堂");
        }
        if (source.getClassroomId().equals(targetClassroomId)) {
            return Result.error("目标课堂就是原课堂，换一节课再复制");
        }
        if (!sourceClassroom.getTeacherId().equals(targetClassroom.getTeacherId())) {
            return Result.error("只能把题复制到自己名下的课堂");
        }

        Exercise row = new Exercise();
        row.setClassroomId(targetClassroomId);
        row.setTitle(source.getTitle());
        row.setOptions(source.getOptions());
        row.setAnswer(source.getAnswer());
        exerciseMapper.insert(row);

        Map<String, Object> data = new HashMap<>();
        data.put("id", row.getId());
        data.put("classroomId", row.getClassroomId());
        data.put("classroomName", targetClassroom.getName());
        return Result.ok("复制成功", data);
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }

    /** 请求体里的 id 可能是数字也可能是字符串，这里统一转成 Long，避免前端传 "2" 就判错 */
    private Long toLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        String text = String.valueOf(value).trim();
        if (text.isEmpty()) {
            return null;
        }
        try {
            return Long.valueOf(text);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 仅供参考：把选项字符串拆成数组，前端也可以直接 split('|') */
    static List<String> splitOptions(String options) {
        if (options == null || options.trim().isEmpty()) {
            return new ArrayList<>();
        }
        return Arrays.asList(options.split("\\|"));
    }
}
