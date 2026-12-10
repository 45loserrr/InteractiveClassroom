package com.classroom.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.classroom.common.AuthUtil;
import com.classroom.common.Result;
import com.classroom.entity.Answer;
import com.classroom.entity.Classroom;
import com.classroom.entity.Exercise;
import com.classroom.mapper.AnswerMapper;
import com.classroom.mapper.ClassroomMapper;
import com.classroom.mapper.ExerciseMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.PrintWriter;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 模块 21：题库管理（M2 陈嘉）。
 *
 * POST   /api/exercise          发布题目（题型/题干/选项/答案/解析/难度/知识点）
 * GET    /api/exercise/list     学生端题目列表：绝对不返回 answer 和 analysis
 * GET    /api/exercise/bank     题库（老师端）：按课堂/关键词/题型/难度/知识点查询 + 排序
 * PUT    /api/exercise/{id}     编辑题目
 * DELETE /api/exercise/{id}     删除题目，连带删答题记录
 * POST   /api/exercise/copy     批量复制到另一个课堂
 * GET    /api/exercise/export   导出题库 CSV：mode=answer 答案版 / mode=student 学生版
 * GET    /api/exercise/stats    题库统计：题量、题型分布、正确率、题目详情
 */
@RestController
@RequestMapping("/api/exercise")
public class ExerciseController {

    /** 选项固定 4 个（A/B/C/D），前端和这里口径一致 */
    private static final int OPTION_COUNT = 4;

    private static final String ANSWER_LETTERS = "ABCD";

    private static final int MAX_TITLE_LENGTH = 500;

    private static final int MAX_ANALYSIS_LENGTH = 500;

    /** 题型：single 单选 / judge 判断 */
    private static final Set<String> TYPES = Set.of("single", "judge");

    /** 难度：easy / normal / hard */
    private static final Set<String> DIFFICULTIES = Set.of("easy", "normal", "hard");

    @Autowired
    private ExerciseMapper exerciseMapper;

    @Autowired
    private ClassroomMapper classroomMapper;

    /** 删题要先清这道题的答题记录，AnswerMapper 属 M4，只注入调用，不改那个文件 */
    @Autowired
    private AnswerMapper answerMapper;

    /** 题库统计用 SQL 直接算正确率 */
    @Autowired
    private JdbcTemplate jdbcTemplate;

    // ---------------------------------------------------------------- 发布题目

    @PostMapping
    public Result publish(@RequestBody Exercise exercise, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }

        Long classroomId = exercise.getClassroomId();
        if (classroomId == null) {
            return Result.error("课堂 id 不能为空，请先建课");
        }
        Classroom classroom = classroomMapper.selectById(classroomId);
        if (classroom == null) {
            return Result.error("课堂不存在，请刷新页面重新选课堂");
        }
        if (!AuthUtil.user(request).userId().equals(classroom.getTeacherId())) {
            return Result.error("只能往自己建的课堂发题");
        }

        Exercise row = new Exercise();
        row.setClassroomId(classroomId);
        String error = fillContent(row, exercise.getTitle(), exercise.getOptions(), exercise.getAnswer(),
                exercise.getAnalysis(), exercise.getType(), exercise.getDifficulty(), exercise.getKnowledge());
        if (error != null) {
            return Result.error(error);
        }
        exerciseMapper.insert(row);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", row.getId());
        data.put("type", row.getType());
        data.put("difficulty", row.getDifficulty());
        data.put("knowledge", row.getKnowledge());
        return Result.ok("发布成功", data);
    }

    // ---------------------------------------------------------------- 学生端列表

    /**
     * 学生端题目列表。只返回 id / classroomId / title / options / type / difficulty，
     * answer 和 analysis 绝不能出现在这里，否则学生打开 F12 就能看到答案。
     */
    @GetMapping("/list")
    public Result list(@RequestParam(required = false) Long classroomId) {
        if (classroomId == null) {
            return Result.error("课堂 id 不能为空");
        }

        QueryWrapper<Exercise> wrapper = new QueryWrapper<>();
        wrapper.eq("classroom_id", classroomId);
        wrapper.orderByAsc("id");

        List<Exercise> rows = exerciseMapper.selectList(wrapper);

        List<Map<String, Object>> data = new ArrayList<>();
        for (Exercise row : rows) {
            Map<String, Object> item = new HashMap<>();
            item.put("id", row.getId());
            item.put("classroomId", row.getClassroomId());
            item.put("title", row.getTitle());
            item.put("options", row.getOptions());
            item.put("type", row.getType());
            item.put("difficulty", row.getDifficulty());
            // 这里故意不放 answer 和 analysis
            data.add(item);
        }
        return Result.ok(data);
    }

    // ---------------------------------------------------------------- 老师端题库

    /**
     * 题库（老师端）。参数都可空：
     * classroomId 限定课堂，keyword 匹配题干，type 题型，difficulty 难度，knowledge 知识点，
     * sortBy + order 排序（id / title / type / difficulty / knowledge）。
     */
    @GetMapping("/bank")
    public Result bank(@RequestParam(required = false) Long teacherId,
                       @RequestParam(required = false) Long classroomId,
                       @RequestParam(required = false) String keyword,
                       @RequestParam(required = false) String type,
                       @RequestParam(required = false) String difficulty,
                       @RequestParam(required = false) String knowledge,
                       @RequestParam(required = false) String sortBy,
                       @RequestParam(required = false) String order,
                       HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        Long me = AuthUtil.user(request).userId();

        QueryWrapper<Classroom> cw = new QueryWrapper<>();
        cw.eq("teacher_id", me);
        List<Classroom> classrooms = classroomMapper.selectList(cw);

        Map<Long, String> nameById = new HashMap<>();
        List<Long> ids = new ArrayList<>();
        for (Classroom c : classrooms) {
            nameById.put(c.getId(), c.getName());
            ids.add(c.getId());
        }

        if (ids.isEmpty()) {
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
        String tp = trim(type);
        if (!tp.isEmpty()) {
            wrapper.eq("type", tp);
        }
        String diff = trim(difficulty);
        if (!diff.isEmpty()) {
            wrapper.eq("difficulty", diff);
        }
        String know = trim(knowledge);
        if (!know.isEmpty()) {
            wrapper.like("knowledge", know);
        }

        applyExerciseSort(wrapper, sortBy, order);

        List<Exercise> rows = exerciseMapper.selectList(wrapper);

        List<Map<String, Object>> data = new ArrayList<>();
        for (Exercise row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", row.getId());
            item.put("classroomId", row.getClassroomId());
            item.put("classroomName", nameById.get(row.getClassroomId()));
            item.put("title", row.getTitle());
            item.put("options", row.getOptions());
            item.put("answer", row.getAnswer());
            item.put("analysis", row.getAnalysis());
            item.put("type", row.getType());
            item.put("difficulty", row.getDifficulty());
            item.put("knowledge", row.getKnowledge());
            data.add(item);
        }
        return Result.ok(data);
    }

    // ---------------------------------------------------------------- 编辑题目

    @PutMapping("/{id}")
    public Result update(@PathVariable Long id,
                         @RequestParam(required = false) Long teacherId,
                         @RequestBody Exercise body,
                         HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }

        Exercise row = exerciseMapper.selectById(id);
        if (row == null) {
            return Result.error("这道题不存在，可能已经被删了");
        }
        Classroom classroom = classroomMapper.selectById(row.getClassroomId());
        if (classroom == null) {
            return Result.error("这道题所属的课堂已不存在");
        }
        if (!AuthUtil.user(request).userId().equals(classroom.getTeacherId())) {
            return Result.error("只能改自己课堂里的题");
        }

        String error = fillContent(row, body.getTitle(), body.getOptions(), body.getAnswer(),
                body.getAnalysis(), body.getType(), body.getDifficulty(), body.getKnowledge());
        if (error != null) {
            return Result.error(error);
        }
        exerciseMapper.updateById(row);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", row.getId());
        data.put("classroomId", row.getClassroomId());
        data.put("classroomName", classroom.getName());
        return Result.ok("修改成功", data);
    }

    // ---------------------------------------------------------------- 删除题目

    @DeleteMapping("/{id}")
    @Transactional(rollbackFor = Exception.class)
    public Result delete(@PathVariable Long id,
                         @RequestParam(required = false) Long teacherId,
                         HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }

        Exercise row = exerciseMapper.selectById(id);
        if (row == null) {
            return Result.error("这道题不存在，可能已经被删了");
        }
        Classroom classroom = classroomMapper.selectById(row.getClassroomId());
        if (classroom == null) {
            return Result.error("这道题所属的课堂已不存在");
        }
        if (!AuthUtil.user(request).userId().equals(classroom.getTeacherId())) {
            return Result.error("只能删自己课堂里的题");
        }

        QueryWrapper<Answer> answerQuery = new QueryWrapper<>();
        answerQuery.eq("exercise_id", id);
        Long answerCount = answerMapper.selectCount(answerQuery);
        long deletedAnswers = answerCount == null ? 0 : answerCount;
        answerMapper.delete(answerQuery);

        exerciseMapper.deleteById(id);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", id);
        data.put("deletedAnswers", deletedAnswers);
        return Result.ok("删除成功", data);
    }

    // ---------------------------------------------------------------- 批量复制

    @PostMapping("/copy")
    @Transactional(rollbackFor = Exception.class)
    public Result copy(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        Long me = AuthUtil.user(request).userId();
        Long targetClassroomId = toLongOrNull(body.get("targetClassroomId"));
        Long singleId = toLongOrNull(body.get("exerciseId"));

        List<Long> exerciseIds = toLongList(body.get("exerciseIds"));
        if (exerciseIds.isEmpty() && singleId != null) {
            exerciseIds.add(singleId);
        }

        if (exerciseIds.isEmpty()) {
            return Result.error("请先勾选要复制的题");
        }
        if (targetClassroomId == null) {
            return Result.error("请选择要复制到哪节课");
        }

        Classroom targetClassroom = classroomMapper.selectById(targetClassroomId);
        if (targetClassroom == null) {
            return Result.error("目标课堂不存在，请刷新页面重新选课堂");
        }
        if (!me.equals(targetClassroom.getTeacherId())) {
            return Result.error("只能把题复制到自己名下的课堂");
        }

        List<Exercise> sources = new ArrayList<>();
        for (Long exerciseId : exerciseIds) {
            Exercise source = exerciseMapper.selectById(exerciseId);
            if (source == null) {
                return Result.error("有一道题不存在了（id " + exerciseId + "），刷新题库再试");
            }
            Classroom sourceClassroom = classroomMapper.selectById(source.getClassroomId());
            if (sourceClassroom == null) {
                return Result.error("原题所在的课堂已不存在");
            }
            if (!me.equals(sourceClassroom.getTeacherId())) {
                return Result.error("只能把题复制到自己名下的课堂");
            }
            if (source.getClassroomId().equals(targetClassroomId)) {
                return Result.error("有题目本来就在「" + targetClassroom.getName() + "」里，换一节课再复制");
            }
            sources.add(source);
        }

        List<Long> newIds = new ArrayList<>();
        for (Exercise source : sources) {
            Exercise row = new Exercise();
            row.setClassroomId(targetClassroomId);
            row.setTitle(source.getTitle());
            row.setOptions(source.getOptions());
            row.setAnswer(source.getAnswer());
            row.setAnalysis(source.getAnalysis());
            row.setType(source.getType());
            row.setDifficulty(source.getDifficulty());
            row.setKnowledge(source.getKnowledge());
            exerciseMapper.insert(row);
            newIds.add(row.getId());
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("copied", newIds.size());
        data.put("ids", newIds);
        data.put("classroomId", targetClassroomId);
        data.put("classroomName", targetClassroom.getName());
        if (newIds.size() == 1) {
            data.put("id", newIds.get(0));
        }
        return Result.ok("复制成功", data);
    }

    // ---------------------------------------------------------------- 导出题库

    /**
     * 导出题库 CSV。mode=answer 答案版（带答案和解析）；mode=student 学生版（不带）。
     */
    @GetMapping(value = "/export", produces = "text/csv;charset=UTF-8")
    public void export(@RequestParam(required = false) Long classroomId,
                       @RequestParam(required = false) String keyword,
                       @RequestParam(required = false) String type,
                       @RequestParam(required = false) String difficulty,
                       @RequestParam(required = false) String knowledge,
                       @RequestParam(required = false, defaultValue = "answer") String mode,
                       HttpServletRequest request,
                       HttpServletResponse response) throws IOException {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"code\":400,\"msg\":\"" + denied.getMsg() + "\"}");
            return;
        }
        Long me = AuthUtil.user(request).userId();

        QueryWrapper<Classroom> cw = new QueryWrapper<>();
        cw.eq("teacher_id", me);
        List<Classroom> classrooms = classroomMapper.selectList(cw);
        Map<Long, String> nameById = new HashMap<>();
        List<Long> ids = new ArrayList<>();
        for (Classroom c : classrooms) {
            nameById.put(c.getId(), c.getName());
            ids.add(c.getId());
        }
        if (ids.isEmpty()) {
            response.setContentType("text/csv;charset=UTF-8");
            response.getWriter().write('\uFEFF');
            return;
        }

        QueryWrapper<Exercise> wrapper = new QueryWrapper<>();
        if (classroomId != null && nameById.containsKey(classroomId)) {
            wrapper.eq("classroom_id", classroomId);
        } else {
            wrapper.in("classroom_id", ids);
        }
        String kw = trim(keyword);
        if (!kw.isEmpty()) {
            wrapper.like("title", kw);
        }
        String tp = trim(type);
        if (!tp.isEmpty()) {
            wrapper.eq("type", tp);
        }
        String diff = trim(difficulty);
        if (!diff.isEmpty()) {
            wrapper.eq("difficulty", diff);
        }
        String know = trim(knowledge);
        if (!know.isEmpty()) {
            wrapper.like("knowledge", know);
        }
        wrapper.orderByAsc("id");

        List<Exercise> rows = exerciseMapper.selectList(wrapper);
        boolean withAnswer = !"student".equalsIgnoreCase(trim(mode));

        response.setCharacterEncoding("UTF-8");
        response.setContentType("text/csv;charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment;filename=exercise-bank-" +
                (withAnswer ? "answer" : "student") + "-" + LocalDate.now() + ".csv");

        PrintWriter writer = response.getWriter();
        writer.write('\uFEFF');
        if (withAnswer) {
            writer.write("编号,课堂,题型,难度,知识点,题干,选项A,选项B,选项C,选项D,答案,解析\r\n");
        } else {
            writer.write("编号,课堂,题型,难度,知识点,题干,选项A,选项B,选项C,选项D\r\n");
        }
        for (Exercise row : rows) {
            String[] parts = splitOptions(row.getOptions());
            List<String> cells = new ArrayList<>();
            cells.add(String.valueOf(row.getId()));
            cells.add(csv(nameById.getOrDefault(row.getClassroomId(), "")));
            cells.add(csv(typeText(row.getType())));
            cells.add(csv(difficultyText(row.getDifficulty())));
            cells.add(csv(row.getKnowledge()));
            cells.add(csv(row.getTitle()));
            for (int i = 0; i < OPTION_COUNT; i++) {
                cells.add(csv(i < parts.length ? parts[i] : ""));
            }
            if (withAnswer) {
                cells.add(csv(row.getAnswer()));
                cells.add(csv(row.getAnalysis()));
            }
            writer.write(String.join(",", cells) + "\r\n");
        }
        writer.flush();
    }

    // ---------------------------------------------------------------- 题库统计

    /** 题量、题型分布、难度分布、知识点分布、正确率、逐题详情。 */
    @GetMapping("/stats")
    public Result stats(@RequestParam(required = false) Long classroomId, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        Long me = AuthUtil.user(request).userId();

        QueryWrapper<Classroom> cw = new QueryWrapper<>();
        cw.eq("teacher_id", me);
        List<Classroom> classrooms = classroomMapper.selectList(cw);
        List<Long> ids = new ArrayList<>();
        for (Classroom c : classrooms) {
            ids.add(c.getId());
        }
        if (ids.isEmpty()) {
            return Result.ok(new LinkedHashMap<String, Object>());
        }

        Long target = (classroomId != null && ids.contains(classroomId)) ? classroomId : null;
        String scope = "全部课堂";
        if (target != null) {
            for (Classroom c : classrooms) {
                if (c.getId().equals(target)) {
                    scope = c.getName();
                }
            }
        }

        long total = countExercise(target, ids);
        long answers = countAnswers(target, ids);
        long right = countRight(target, ids);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("scope", scope);
        data.put("total", total);
        data.put("answerCount", answers);
        data.put("rightCount", right);
        data.put("accuracy", answers == 0 ? 0.0 : round1(right * 100.0 / answers));
        data.put("typeCount", countBy("type", target, ids));
        data.put("difficultyCount", countBy("difficulty", target, ids));
        data.put("knowledgeCount", knowledgeTop(target, ids));
        data.put("details", details(target, ids));
        return Result.ok(data);
    }

    // ---------------------------------------------------------------- 私有工具

    /**
     * 题干、四个选项、答案、解析、题型、难度、知识点的统一校验。
     * 返回 null 表示通过并把规范化结果写进 target；否则返回给老师看的错误文案。
     */
    private String fillContent(Exercise target, String rawTitle, String rawOptions, String rawAnswer,
                               String rawAnalysis, String rawType, String rawDifficulty, String rawKnowledge) {
        String title = trim(rawTitle);
        if (title.isEmpty()) {
            return "题干不能为空";
        }
        if (title.length() > MAX_TITLE_LENGTH) {
            return "题干最多 500 个字";
        }

        String options = trim(rawOptions);
        if (options.isEmpty()) {
            return "四个选项都要填";
        }

        String[] parts = options.split("\\|");
        List<String> validOptions = new ArrayList<>();
        for (String part : parts) {
            String item = trim(part);
            if (!item.isEmpty()) {
                validOptions.add(item);
            }
        }
        if (validOptions.size() < 2) {
            return "至少要填 2 个选项（单选一般 4 个，判断 2 个）";
        }
        if (validOptions.size() > OPTION_COUNT) {
            return "选项最多 4 个（A/B/C/D），现在是 " + validOptions.size() + " 个";
        }

        String answer = trim(rawAnswer).toUpperCase();
        if (answer.isEmpty()) {
            return "请选择正确答案";
        }
        int answerIndex = ANSWER_LETTERS.indexOf(answer);
        if (answer.length() != 1 || answerIndex < 0) {
            return "正确答案只能是 A、B、C、D";
        }
        if (answerIndex >= validOptions.size()) {
            return "正确答案超了：现在只填了 " + validOptions.size() + " 个选项";
        }

        String analysis = rawAnalysis == null ? "" : rawAnalysis.trim();
        if (analysis.length() > MAX_ANALYSIS_LENGTH) {
            return "解析最多 500 个字";
        }

        String type = trim(rawType).toLowerCase();
        if (type.isEmpty()) {
            type = "single";
        }
        if (!TYPES.contains(type)) {
            return "题型只能是单选（single）或判断（judge）";
        }

        String difficulty = trim(rawDifficulty).toLowerCase();
        if (difficulty.isEmpty()) {
            difficulty = "normal";
        }
        if (!DIFFICULTIES.contains(difficulty)) {
            return "难度只能是 easy、normal、hard";
        }

        String knowledge = trim(rawKnowledge);
        if (knowledge.length() > 100) {
            return "知识点最多 100 个字";
        }

        target.setTitle(title);
        target.setOptions(String.join("|", validOptions));
        target.setAnswer(answer);
        target.setAnalysis(analysis.isEmpty() ? null : analysis);
        target.setType(type);
        target.setDifficulty(difficulty);
        target.setKnowledge(knowledge.isEmpty() ? null : knowledge);
        return null;
    }

    private void applyExerciseSort(QueryWrapper<Exercise> wrapper, String sortBy, String order) {
        String column = "id";
        String key = trim(sortBy);
        if ("title".equals(key)) {
            column = "title";
        } else if ("type".equals(key)) {
            column = "type";
        } else if ("difficulty".equals(key)) {
            column = "difficulty";
        } else if ("knowledge".equals(key)) {
            column = "knowledge";
        }
        boolean asc = "asc".equalsIgnoreCase(trim(order));
        wrapper.orderBy(true, asc, column);
    }

    private long countExercise(Long classroomId, List<Long> ids) {
        QueryWrapper<Exercise> wrapper = new QueryWrapper<>();
        if (classroomId != null) {
            wrapper.eq("classroom_id", classroomId);
        } else {
            wrapper.in("classroom_id", ids);
        }
        Long count = exerciseMapper.selectCount(wrapper);
        return count == null ? 0 : count;
    }

    private long countAnswers(Long classroomId, List<Long> ids) {
        String sql = classroomId != null
                ? "select count(*) from answer a join exercise e on a.exercise_id = e.id where e.classroom_id = ?"
                : "select count(*) from answer a join exercise e on a.exercise_id = e.id where e.classroom_id in (" + joinIds(ids) + ")";
        return classroomId != null ? jdbcCount(sql, classroomId) : jdbcCount(sql, null);
    }

    private long countRight(Long classroomId, List<Long> ids) {
        String sql = classroomId != null
                ? "select count(*) from answer a join exercise e on a.exercise_id = e.id where e.classroom_id = ? and a.choose_option = e.answer"
                : "select count(*) from answer a join exercise e on a.exercise_id = e.id where e.classroom_id in (" + joinIds(ids) + ") and a.choose_option = e.answer";
        return classroomId != null ? jdbcCount(sql, classroomId) : jdbcCount(sql, null);
    }

    /**
     * 按字段统计分布。ids 是我自己拼的课堂 id（数字，来自数据库），不涉及用户输入，不存在注入。
     */
    private Map<String, Long> countBy(String field, Long classroomId, List<Long> ids) {
        String where = classroomId != null
                ? "classroom_id = " + classroomId
                : "classroom_id in (" + joinIds(ids) + ")";
        String sql = "select " + field + " as k, count(*) as n from exercise where " + where + " group by " + field;
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql);
        Map<String, Long> result = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            Object key = row.get("k");
            result.put(key == null ? "未设置" : String.valueOf(key), toLong(row.get("n")));
        }
        return result;
    }

    private List<Map<String, Object>> knowledgeTop(Long classroomId, List<Long> ids) {
        String where = classroomId != null
                ? "classroom_id = " + classroomId
                : "classroom_id in (" + joinIds(ids) + ")";
        String sql = "select ifnull(knowledge,'未设置') as k, count(*) as n from exercise where " + where +
                " group by ifnull(knowledge,'未设置') order by n desc limit 10";
        return jdbcTemplate.queryForList(sql);
    }

    private List<Map<String, Object>> details(Long classroomId, List<Long> ids) {
        String where = classroomId != null
                ? "e.classroom_id = " + classroomId
                : "e.classroom_id in (" + joinIds(ids) + ")";
        String sql = "select e.id as id, e.title as title, e.type as type, e.difficulty as difficulty, " +
                "count(a.id) as answerCount, " +
                "sum(case when a.choose_option = e.answer then 1 else 0 end) as rightCount " +
                "from exercise e left join answer a on a.exercise_id = e.id where " + where +
                " group by e.id, e.title, e.type, e.difficulty order by e.id";
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql);
        List<Map<String, Object>> result = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            long answerCount = toLong(row.get("answerCount"));
            long rightCount = toLong(row.get("rightCount"));
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", row.get("id"));
            item.put("title", row.get("title"));
            item.put("type", row.get("type"));
            item.put("difficulty", row.get("difficulty"));
            item.put("answerCount", answerCount);
            item.put("rightCount", rightCount);
            item.put("accuracy", answerCount == 0 ? 0.0 : round1(rightCount * 100.0 / answerCount));
            result.add(item);
        }
        return result;
    }

    private long jdbcCount(String sql, Long arg) {
        try {
            Map<String, Object> row = arg == null ? jdbcTemplate.queryForMap(sql) : jdbcTemplate.queryForMap(sql, arg);
            return row.isEmpty() ? 0 : toLong(row.values().iterator().next());
        } catch (Exception e) {
            return 0;
        }
    }

    private String joinIds(List<Long> ids) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) {
                builder.append(',');
            }
            builder.append(ids.get(i));
        }
        return builder.toString();
    }

    private String[] splitOptions(String options) {
        String text = options == null ? "" : options;
        String[] parts = text.split("\\|");
        List<String> result = new ArrayList<>();
        for (String part : parts) {
            String item = part.trim();
            if (!item.isEmpty()) {
                result.add(item);
            }
        }
        return result.toArray(new String[0]);
    }

    private String typeText(String type) {
        return "judge".equals(type) ? "判断题" : "单选题";
    }

    private String difficultyText(String difficulty) {
        if ("easy".equals(difficulty)) {
            return "简单";
        }
        if ("hard".equals(difficulty)) {
            return "困难";
        }
        return "中等";
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }

    /** 空值返回 null，用于「没传这个 id」判断 */
    private Long toLongOrNull(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number n) {
            return n.longValue();
        }
        String text = String.valueOf(value).trim();
        if (text.isEmpty()) {
            return null;
        }
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private long toLong(Object value) {
        if (value == null) {
            return 0;
        }
        if (value instanceof Number n) {
            return n.longValue();
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private double round1(double value) {
        return Math.round(value * 10) / 10.0;
    }

    private String csv(String value) {
        String text = value == null ? "" : value;
        if (text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }

    /** exerciseIds 可能是数组，也可能只有一个数字，统一成 List<Long> */
    private List<Long> toLongList(Object value) {
        List<Long> ids = new ArrayList<>();
        if (value == null) {
            return ids;
        }
        if (value instanceof List<?> list) {
            for (Object one : list) {
                Long id = toLongOrNull(one);
                if (id != null) {
                    ids.add(id);
                }
            }
            return ids;
        }
        Long single = toLongOrNull(value);
        if (single != null) {
            ids.add(single);
        }
        return ids;
    }
}
