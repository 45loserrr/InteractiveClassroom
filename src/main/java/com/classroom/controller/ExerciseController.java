package com.classroom.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.classroom.common.Result;
import com.classroom.entity.Answer;
import com.classroom.entity.Classroom;
import com.classroom.entity.Exercise;
import com.classroom.mapper.AnswerMapper;
import com.classroom.mapper.ClassroomMapper;
import com.classroom.mapper.ExerciseMapper;
import org.springframework.beans.factory.annotation.Autowired;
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

import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;

/**
 * 发题与题库相关接口（M2 负责）。
 *
 * POST /api/exercise              发布题目
 * GET  /api/exercise/list         题目列表（给 M4 答题页用，绝对不返回 answer）
 * GET  /api/exercise/bank         题库（老师端，可按课堂/关键词筛选，带 answer）
 * PUT  /api/exercise/{id}         编辑题目（老师端）
 * DELETE /api/exercise/{id}       删除题目，连带删掉这道题的答题记录
 * POST /api/exercise/copy         把一道或多道题复制到另一个课堂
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

    /** 删题要先清这道题的答题记录，AnswerMapper 属 M4，只注入调用，不改那个文件 */
    @Autowired
    private AnswerMapper answerMapper;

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

        Exercise row = new Exercise();
        row.setClassroomId(classroomId);
        String error = fillContent(row, exercise.getTitle(), exercise.getOptions(), exercise.getAnswer());
        if (error != null) {
            return Result.error(error);
        }
        // M5：解析选填，不填存 null
        row.setAnalysis(trim(exercise.getAnalysis()));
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
            item.put("analysis", row.getAnalysis());
            data.add(item);
        }
        return Result.ok(data);
    }

    /**
     * 编辑题目。
     * PUT /api/exercise/{id}?teacherId=1
     * 请求：{ "title": "...", "options": "A.80|B.443|C.8080|D.3306", "answer": "B" }
     *
     * 只允许改自己课堂里的题，校验口径和发题完全一致（四个选项、答案 A-D）。
     */
    @PutMapping("/{id}")
    public Result update(@PathVariable Long id,
                         @RequestParam(required = false) Long teacherId,
                         @RequestBody Exercise body) {
        if (teacherId == null) {
            return Result.error("老师 id 不能为空，请重新登录");
        }

        Exercise row = exerciseMapper.selectById(id);
        if (row == null) {
            return Result.error("这道题不存在，可能已经被删了");
        }

        Classroom classroom = classroomMapper.selectById(row.getClassroomId());
        if (classroom == null) {
            return Result.error("这道题所属的课堂已不存在");
        }
        if (!teacherId.equals(classroom.getTeacherId())) {
            return Result.error("只能改自己课堂里的题");
        }

        String error = fillContent(row, body.getTitle(), body.getOptions(), body.getAnswer());
        if (error != null) {
            return Result.error(error);
        }
        // M5：编辑时也允许修改解析
        row.setAnalysis(trim(body.getAnalysis()));
        exerciseMapper.updateById(row);

        Map<String, Object> data = new HashMap<>();
        data.put("id", row.getId());
        data.put("classroomId", row.getClassroomId());
        data.put("classroomName", classroom.getName());
        return Result.ok("修改成功", data);
    }

    /**
     * 删除题目。
     * DELETE /api/exercise/{id}?teacherId=1
     * 返回：{ id, deletedAnswers }
     *
     * 顺序是"先删答题、再删题目"，放在一个事务里。
     * 反过来的话题先没了，答题记录就成了找不到题目的孤儿数据。
     */
    @DeleteMapping("/{id}")
    @Transactional(rollbackFor = Exception.class)
    public Result delete(@PathVariable Long id,
                         @RequestParam(required = false) Long teacherId) {
        if (teacherId == null) {
            return Result.error("老师 id 不能为空，请重新登录");
        }

        Exercise row = exerciseMapper.selectById(id);
        if (row == null) {
            return Result.error("这道题不存在，可能已经被删了");
        }

        Classroom classroom = classroomMapper.selectById(row.getClassroomId());
        if (classroom == null) {
            return Result.error("这道题所属的课堂已不存在");
        }
        if (!teacherId.equals(classroom.getTeacherId())) {
            return Result.error("只能删自己课堂里的题");
        }

        QueryWrapper<Answer> answerQuery = new QueryWrapper<>();
        answerQuery.eq("exercise_id", id);
        Long answerCount = answerMapper.selectCount(answerQuery);
        long deletedAnswers = answerCount == null ? 0 : answerCount;
        answerMapper.delete(answerQuery);

        exerciseMapper.deleteById(id);

        Map<String, Object> data = new HashMap<>();
        data.put("id", id);
        data.put("deletedAnswers", deletedAnswers);
        return Result.ok("删除成功", data);
    }

    /**
     * 复制题目到另一个课堂，支持一次勾选多道。
     * 请求：{ "exerciseIds": [3, 4], "targetClassroomId": 2, "teacherId": 1 }
     * 返回：{ copied, ids: [...], classroomId, classroomName }
     *
     * 只允许在自己的课堂之间复制：源题所在课堂和目标课堂的 teacherId 必须一致，
     * 否则一个老师可以往别人课堂里塞题。
     * 先把所有题校验完再统一插入，避免前几道成功、后面报错留下半截数据。
     */
    @PostMapping("/copy")
    @Transactional(rollbackFor = Exception.class)
    public Result copy(@RequestBody Map<String, Object> body) {
        Long teacherId = toLong(body.get("teacherId"));
        Long targetClassroomId = toLong(body.get("targetClassroomId"));

        List<Long> exerciseIds = toLongList(body.get("exerciseIds"));
        if (exerciseIds.isEmpty()) {
            // 兼容只传单个 exerciseId 的老请求
            Long single = toLong(body.get("exerciseId"));
            if (single != null) {
                exerciseIds.add(single);
            }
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
        // 传了 teacherId 就必须是目标课堂的主人，防止有人把题塞进别人课堂
        if (teacherId != null && !teacherId.equals(targetClassroom.getTeacherId())) {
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
            if (!sourceClassroom.getTeacherId().equals(targetClassroom.getTeacherId())) {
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
            exerciseMapper.insert(row);
            newIds.add(row.getId());
        }

        Map<String, Object> data = new HashMap<>();
        data.put("copied", newIds.size());
        data.put("ids", newIds);
        data.put("classroomId", targetClassroomId);
        data.put("classroomName", targetClassroom.getName());
        // 单条复制时也回一个 id，老写法读 data.id 不会拿到 null
        if (newIds.size() == 1) {
            data.put("id", newIds.get(0));
        }
        return Result.ok("复制成功", data);
    }

    // ---------------- 私有工具方法 ----------------

    /**
     * 题干、四个选项、答案的统一校验，通过后直接写进 target。
     * 返回 null 表示通过；否则返回给老师看的错误文案。
     *
     * 发题和编辑共用这一份，口径不会走偏。
     */
    private String fillContent(Exercise target, String rawTitle, String rawOptions, String rawAnswer) {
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
            return "四个选项都要填，现在只填了 " + validOptions.size() + " 个";
        }
        if (validOptions.size() > OPTION_COUNT) {
            return "选项最多 4 个（A/B/C/D），现在是 " + validOptions.size() + " 个";
        }

        String answer = trim(rawAnswer).toUpperCase();
        if (answer.isEmpty()) {
            return "请选择正确答案";
        }
        if (answer.length() != 1 || ANSWER_LETTERS.indexOf(answer) < 0) {
            return "正确答案只能是 A、B、C、D";
        }

        target.setTitle(title);
        target.setOptions(String.join("|", validOptions));
        target.setAnswer(answer);
        return null;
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

    /** exerciseIds 可能是数组，也可能只有一个数字，统一成 List<Long> */
    private List<Long> toLongList(Object value) {
        List<Long> ids = new ArrayList<>();
        if (value == null) {
            return ids;
        }
        if (value instanceof List) {
            for (Object one : (List<?>) value) {
                Long id = toLong(one);
                if (id != null) {
                    ids.add(id);
                }
            }
            return ids;
        }
        Long single = toLong(value);
        if (single != null) {
            ids.add(single);
        }
        return ids;
    }
}
