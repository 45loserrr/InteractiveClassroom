package com.classroom.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.classroom.common.AuthUtil;
import com.classroom.common.Result;
import com.classroom.entity.Answer;
import com.classroom.entity.Checkin;
import com.classroom.entity.Classroom;
import com.classroom.entity.CompTeam;
import com.classroom.entity.Exercise;
import com.classroom.entity.User;
import com.classroom.mapper.AnswerMapper;
import com.classroom.mapper.CheckinMapper;
import com.classroom.mapper.ClassroomMapper;
import com.classroom.mapper.CompTeamMapper;
import com.classroom.mapper.ExerciseMapper;
import com.classroom.mapper.UserMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 模块 28：学科竞赛与大屏。
 * - GET    /api/screen/stats              大屏原有统计
 * - GET    /api/screen/rank               排行榜：签到速度前5 + 答题正确数前5 + 队伍得分榜
 * - GET    /api/screen/teams              竞赛队伍（含实时得分）
 * - POST   /api/screen/team               新建队伍（老师）
 * - PUT    /api/screen/team/{id}          修改队伍（老师）
 * - DELETE /api/screen/team/{id}          删除队伍（老师）
 * - GET    /api/screen/competition/export 导出赛果 CSV（老师）
 */
@RestController
@RequestMapping("/api/screen")
public class ScreenController {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired private ClassroomMapper classroomMapper;  // M2 课堂
    @Autowired private UserMapper       userMapper;       // PM 用户
    @Autowired private CheckinMapper    checkinMapper;    // M1 签到
    @Autowired private ExerciseMapper   exerciseMapper;   // M2 题目
    @Autowired private AnswerMapper     answerMapper;     // M4 答题
    @Autowired private CompTeamMapper   compTeamMapper;   // M5 竞赛队伍

    // ============================================================
    // 一、大屏原有统计（保持原样，前端继续用）
    // ============================================================
    @GetMapping("/stats")
    public Result stats(@RequestParam Long classroomId) {
        Classroom classroom = classroomMapper.selectById(classroomId);
        if (classroom == null) {
            return Result.error("课堂不存在");
        }

        Long studentCount = userMapper.selectCount(
            new LambdaQueryWrapper<User>().eq(User::getRole, "student"));

        Long checkinCount = checkinMapper.selectCount(
            new LambdaQueryWrapper<Checkin>().eq(Checkin::getClassroomId, classroomId));

        List<Exercise> exercises = exercisesOf(classroomId);

        // 答题表没有 classroom_id，先拿题目 id 再 in 查
        Map<Long, List<Answer>> answersByExercise = new HashMap<>();
        if (!exercises.isEmpty()) {
            List<Long> exerciseIds = exercises.stream().map(Exercise::getId).collect(Collectors.toList());
            List<Answer> answers = answerMapper.selectList(
                new LambdaQueryWrapper<Answer>().in(Answer::getExerciseId, exerciseIds));
            for (Answer a : answers) {
                answersByExercise.computeIfAbsent(a.getExerciseId(), k -> new ArrayList<>()).add(a);
            }
        }

        List<Map<String, Object>> exerciseList = new ArrayList<>();
        int allAnswerCount = 0;
        int allCorrectCount = 0;

        for (int i = 0; i < exercises.size(); i++) {
            Exercise exercise = exercises.get(i);
            List<Answer> answers = answersByExercise.getOrDefault(exercise.getId(), Collections.emptyList());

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
            item.put("analysis", exercise.getAnalysis());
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

    // ============================================================
    // 二、排行榜（大屏 3 秒轮询，无状态，随便刷）
    // ============================================================
    @GetMapping("/rank")
    public Result rank(@RequestParam Long classroomId) {
        Classroom classroom = classroomMapper.selectById(classroomId);
        if (classroom == null) {
            return Result.error("课堂不存在");
        }

        Map<Long, String> names = studentNames();
        List<Exercise> exercises = exercisesOf(classroomId);
        Map<Long, Integer> correctByStudent = correctCountByStudent(exercises);

        // 1) 签到速度前 5：同一学生只取最早一次签到，按时间正序排
        List<Checkin> checkins = checkinMapper.selectList(
            new LambdaQueryWrapper<Checkin>()
                .eq(Checkin::getClassroomId, classroomId)
                .orderByAsc(Checkin::getCreateTime, Checkin::getId));
        Map<Long, Checkin> firstCheckin = new LinkedHashMap<>();
        for (Checkin c : checkins) {
            firstCheckin.putIfAbsent(c.getStudentId(), c);
        }
        List<Map<String, Object>> checkinTop = new ArrayList<>();
        int cRank = 0;
        for (Map.Entry<Long, Checkin> entry : firstCheckin.entrySet()) {
            if (cRank >= 5) break;
            cRank++;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("rank", cRank);
            row.put("studentId", entry.getKey());
            row.put("name", names.getOrDefault(entry.getKey(), "学生" + entry.getKey()));
            row.put("time", entry.getValue().getCreateTime() == null
                    ? "" : entry.getValue().getCreateTime().format(TIME));
            checkinTop.add(row);
        }

        // 2) 答题正确数前 5 + 3) 队伍得分榜（队员答对数相加）
        List<Map<String, Object>> answerTop = rankedByCount(correctByStudent, names, 5);
        List<Map<String, Object>> teamTop = sortedTeams(classroomId, correctByStudent, names);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("classroomName", classroom.getName());
        data.put("checkinTop", checkinTop);
        data.put("answerTop", answerTop);
        data.put("teamTop", teamTop);
        return Result.ok(data);
    }

    // ============================================================
    // 三、竞赛队伍增删改查
    // ============================================================
    @GetMapping("/teams")
    public Result teams(@RequestParam Long classroomId) {
        // 复用排行榜的算法，保证组队页和大屏看到同一个分数
        Map<Long, Integer> correctByStudent = correctCountByStudent(exercisesOf(classroomId));
        return Result.ok(sortedTeams(classroomId, correctByStudent, studentNames()));
    }

    /** 新建队伍：{ classroomId, name, memberIds:[2,3] } */
    @PostMapping("/team")
    public Result createTeam(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) return denied;

        Long classroomId = toLong(body.get("classroomId"));
        String name = str(body.get("name")).trim();
        if (classroomId == null || name.isEmpty()) {
            return Result.error("课堂和队名不能为空");
        }
        if (classroomMapper.selectById(classroomId) == null) {
            return Result.error("课堂不存在");
        }

        CompTeam team = new CompTeam();
        team.setClassroomId(classroomId);
        team.setName(name);
        team.setMemberIds(joinIds(body.get("memberIds")));
        team.setRemark(str(body.get("remark")));
        team.setCreateTime(LocalDateTime.now());
        compTeamMapper.insert(team);
        return Result.ok(team);
    }

    @PutMapping("/team/{id}")
    public Result updateTeam(@PathVariable Long id, @RequestBody Map<String, Object> body,
                             HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) return denied;

        CompTeam team = compTeamMapper.selectById(id);
        if (team == null) return Result.error("队伍不存在");

        if (body.containsKey("name")) {
            String name = str(body.get("name")).trim();
            if (name.isEmpty()) return Result.error("队名不能为空");
            team.setName(name);
        }
        if (body.containsKey("memberIds")) {
            team.setMemberIds(joinIds(body.get("memberIds")));
        }
        if (body.containsKey("remark")) {
            team.setRemark(str(body.get("remark")));
        }
        compTeamMapper.updateById(team);
        return Result.ok(team);
    }

    @DeleteMapping("/team/{id}")
    public Result deleteTeam(@PathVariable Long id, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) return denied;
        if (compTeamMapper.selectById(id) == null) return Result.error("队伍不存在");
        compTeamMapper.deleteById(id);
        return Result.ok(null);
    }

    /** 导出赛果 CSV：排名,队名,队员,答对题数 */
    @GetMapping(value = "/competition/export", produces = "text/csv;charset=UTF-8")
    public ResponseEntity<byte[]> exportCompetition(@RequestParam Long classroomId,
                                                    HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied == null && classroomMapper.selectById(classroomId) == null) {
            denied = Result.error("课堂不存在");
        }
        if (denied != null) {
            byte[] err = ("{\"code\":400,\"msg\":\"" + denied.getMsg() + "\",\"data\":null}")
                    .getBytes(StandardCharsets.UTF_8);
            return ResponseEntity.badRequest().contentType(MediaType.APPLICATION_JSON).body(err);
        }

        Map<Long, String> names = studentNames();
        List<Map<String, Object>> rows = sortedTeams(classroomId,
                correctCountByStudent(exercisesOf(classroomId)), names);

        StringBuilder csv = new StringBuilder("\uFEFF排名,队名,队员,答对题数\r\n");
        for (int i = 0; i < rows.size(); i++) {
            Map<String, Object> row = rows.get(i);
            csv.append(i + 1).append(',')
               .append(csvCell(str(row.get("name")))).append(',')
               .append(csvCell(str(row.get("memberNamesText")))).append(',')
               .append(row.get("score")).append("\r\n");
        }
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"competition_" + classroomId + ".csv\"")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    // ============================================================
    // 四、内部小工具
    // ============================================================

    private List<Exercise> exercisesOf(Long classroomId) {
        return exerciseMapper.selectList(
            new LambdaQueryWrapper<Exercise>()
                .eq(Exercise::getClassroomId, classroomId)
                .orderByAsc(Exercise::getId));
    }

    /** 全部学生 id -> 姓名，只查一次，避免循环里反复查库 */
    private Map<Long, String> studentNames() {
        Map<Long, String> names = new HashMap<>();
        for (User u : userMapper.selectList(
                new LambdaQueryWrapper<User>().eq(User::getRole, "student"))) {
            names.put(u.getId(), u.getRealName() == null ? u.getUsername() : u.getRealName());
        }
        return names;
    }

    /** 每个学生答对了几题（只看本课堂题目） */
    private Map<Long, Integer> correctCountByStudent(List<Exercise> exercises) {
        Map<Long, Integer> result = new HashMap<>();
        if (exercises.isEmpty()) return result;

        Map<Long, String> rightByExercise = new HashMap<>();
        for (Exercise e : exercises) {
            rightByExercise.put(e.getId(), e.getAnswer() == null ? "" : e.getAnswer().trim().toUpperCase());
        }
        List<Long> ids = exercises.stream().map(Exercise::getId).collect(Collectors.toList());
        List<Answer> answers = answerMapper.selectList(
            new LambdaQueryWrapper<Answer>().in(Answer::getExerciseId, ids));
        for (Answer a : answers) {
            String right = rightByExercise.get(a.getExerciseId());
            String choose = a.getChooseOption() == null ? "" : a.getChooseOption().trim().toUpperCase();
            if (right != null && !right.isEmpty() && right.equals(choose)) {
                result.merge(a.getStudentId(), 1, Integer::sum);
            }
        }
        return result;
    }

    /** count map -> 带排名的前 N 行，同分按 studentId 小在前 */
    private List<Map<String, Object>> rankedByCount(Map<Long, Integer> counts,
                                                    Map<Long, String> names, int limit) {
        List<Map.Entry<Long, Integer>> sorted = new ArrayList<>(counts.entrySet());
        sorted.sort((a, b) -> {
            int cmp = Integer.compare(b.getValue(), a.getValue());
            return cmp != 0 ? cmp : Long.compare(a.getKey(), b.getKey());
        });
        List<Map<String, Object>> rows = new ArrayList<>();
        int rank = 0;
        for (Map.Entry<Long, Integer> e : sorted) {
            if (rank >= limit) break;
            rank++;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("rank", rank);
            row.put("studentId", e.getKey());
            row.put("name", names.getOrDefault(e.getKey(), "学生" + e.getKey()));
            row.put("score", e.getValue());
            rows.add(row);
        }
        return rows;
    }

    /** 队伍按得分倒序，每行带 id/队名/队员/得分 */
    private List<Map<String, Object>> sortedTeams(Long classroomId,
                                                  Map<Long, Integer> correctByStudent,
                                                  Map<Long, String> names) {
        List<CompTeam> teams = compTeamMapper.selectList(
            new LambdaQueryWrapper<CompTeam>()
                .eq(CompTeam::getClassroomId, classroomId)
                .orderByAsc(CompTeam::getId));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (CompTeam team : teams) {
            List<Long> memberIds = parseIds(team.getMemberIds());
            List<String> memberNames = new ArrayList<>();
            int score = 0;
            for (Long memberId : memberIds) {
                memberNames.add(names.getOrDefault(memberId, "学生" + memberId));
                score += correctByStudent.getOrDefault(memberId, 0);
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", team.getId());
            row.put("name", team.getName());
            row.put("memberIds", memberIds);
            row.put("memberNames", memberNames);
            row.put("memberNamesText", String.join("、", memberNames));
            row.put("score", score);
            rows.add(row);
        }
        rows.sort(Comparator.comparingInt((Map<String, Object> m) -> (int) m.get("score")).reversed());
        for (int i = 0; i < rows.size(); i++) {
            rows.get(i).put("rank", i + 1);
        }
        return rows;
    }

    /** [2,3] / "2,3" 都转成 Long 列表，去重 */
    private List<Long> parseIds(Object raw) {
        List<Long> ids = new ArrayList<>();
        if (raw == null) return ids;
        String text = raw.toString().replace("[", "").replace("]", "").replace("\"", "");
        for (String part : text.split(",")) {
            Long id = toLong(part.trim());
            if (id != null && !ids.contains(id)) ids.add(id);
        }
        return ids;
    }

    private String joinIds(Object raw) {
        return parseIds(raw).stream().map(String::valueOf).collect(Collectors.joining(","));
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

    private String csvCell(String value) {
        if (value == null) return "";
        String safe = value;
        if (!safe.isEmpty() && "=+-@\t\r".indexOf(safe.charAt(0)) >= 0) safe = "'" + safe;
        if (safe.contains(",") || safe.contains("\"") || safe.contains("\n") || safe.contains("\r")) {
            return "\"" + safe.replace("\"", "\"\"") + "\"";
        }
        return safe;
    }

    private List<String> splitOptions(String options) {
        List<String> list = new ArrayList<>();
        if (options == null || options.trim().isEmpty()) return list;
        for (String part : options.split("\\|")) {
            if (!part.trim().isEmpty()) list.add(part.trim());
        }
        return list;
    }

    private int rate(int correct, int total) {
        return total == 0 ? 0 : Math.round(correct * 100f / total);
    }
}
