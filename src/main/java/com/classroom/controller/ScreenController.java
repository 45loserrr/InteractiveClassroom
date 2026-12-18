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
import java.util.*;
import java.util.stream.Collectors;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;

@RestController
@RequestMapping("/api/screen")
@Tag(name = "课堂大屏", description = "大屏统计与竞赛队伍管理")
@PreAuthorize("hasAnyRole('teacher','admin')")
public class ScreenController {

    @Autowired private ClassroomMapper classroomMapper;  // M2 课堂
    @Autowired private UserMapper       userMapper;       // PM 用户
    @Autowired private CheckinMapper    checkinMapper;    // M1 签到
    @Autowired private ExerciseMapper   exerciseMapper;   // M2 题目
    @Autowired private AnswerMapper     answerMapper;     // M4 答题
    @Autowired private CompTeamMapper   compTeamMapper;   // M5 竞赛队伍

    // 一、大屏原有统计（保持原样，前端继续用）
    @Operation(summary = "查看大屏统计")
    @PreAuthorize("hasAnyRole('teacher','admin')")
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
                new LambdaQueryWrapper<Answer>().in(Answer::getExerciseId, exerciseIds)
                        .isNull(Answer::getBatchId));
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

    // 二、竞赛队伍增删改查
    @Operation(summary = "查询竞赛队伍排名")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/teams")
    public Result teams(@RequestParam Long classroomId) {
        // 队员答对题数相加得到队伍得分
        Map<Long, Integer> correctByStudent = correctCountByStudent(exercisesOf(classroomId));
        return Result.ok(sortedTeams(classroomId, correctByStudent, studentNames()));
    }

    
    @Operation(summary = "创建竞赛队伍")
    @PreAuthorize("hasAnyRole('teacher','admin')")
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

    @Operation(summary = "修改竞赛队伍")
    @PreAuthorize("hasAnyRole('teacher','admin')")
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

    @Operation(summary = "删除竞赛队伍")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @DeleteMapping("/team/{id}")
    public Result deleteTeam(@PathVariable Long id, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) return denied;
        if (compTeamMapper.selectById(id) == null) return Result.error("队伍不存在");
        compTeamMapper.deleteById(id);
        return Result.ok(null);
    }

    
    @Operation(summary = "导出竞赛成绩")
    @PreAuthorize("hasAnyRole('teacher','admin')")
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

    // 三、内部小工具

    private List<Exercise> exercisesOf(Long classroomId) {
        return exerciseMapper.selectList(
            new LambdaQueryWrapper<Exercise>()
                .eq(Exercise::getClassroomId, classroomId)
                .orderByAsc(Exercise::getId));
    }

    
    private Map<Long, String> studentNames() {
        Map<Long, String> names = new HashMap<>();
        for (User u : userMapper.selectList(
                new LambdaQueryWrapper<User>().eq(User::getRole, "student"))) {
            names.put(u.getId(), u.getRealName() == null ? u.getUsername() : u.getRealName());
        }
        return names;
    }

    
    private Map<Long, Integer> correctCountByStudent(List<Exercise> exercises) {
        Map<Long, Integer> result = new HashMap<>();
        if (exercises.isEmpty()) return result;

        Map<Long, String> rightByExercise = new HashMap<>();
        for (Exercise e : exercises) {
            rightByExercise.put(e.getId(), e.getAnswer() == null ? "" : e.getAnswer().trim().toUpperCase());
        }
        List<Long> ids = exercises.stream().map(Exercise::getId).collect(Collectors.toList());
        List<Answer> answers = answerMapper.selectList(
            new LambdaQueryWrapper<Answer>().in(Answer::getExerciseId, ids)
                    .isNull(Answer::getBatchId));
        for (Answer a : answers) {
            String right = rightByExercise.get(a.getExerciseId());
            String choose = a.getChooseOption() == null ? "" : a.getChooseOption().trim().toUpperCase();
            if (right != null && !right.isEmpty() && right.equals(choose)) {
                result.merge(a.getStudentId(), 1, Integer::sum);
            }
        }
        return result;
    }

    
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
