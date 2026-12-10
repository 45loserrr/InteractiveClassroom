package com.classroom.websocket.push;

import com.classroom.websocket.message.ExercisePayload;
import com.classroom.websocket.message.MaskUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 实时通道自测触发器（仅用于 M4 自测与 M5 演示对接，非业务接口）。
 *
 * <p>用途：M3 的签到 / 发题 / 交卷 Service 尚未接入推送前，用它模拟业务事件，
 * 让前端能立刻联调订阅与展示（手册第 1 周「给 M5 一个可测的最小页面」、
 * 第 2 周发题 / 交卷推送）。
 * 前端联调时直接 POST 本接口即可看到 CHECKIN 广播，无需等 M3 完成。
 *
 * <p><b>注意</b>：M3 签到接口接通后，应改由 M3 Service 调 {@link RealtimePushService}，
 * 本接口仅保留作压测/演示开关。
 *
 * @author M4 实时服务
 */
@RestController
@RequestMapping("/api/ws/demo")
public class WebSocketDemoController {

    private static final Logger log = LoggerFactory.getLogger(WebSocketDemoController.class);

    private final RealtimePushService pushService;
    private final AtomicInteger counter = new AtomicInteger(0);

    public WebSocketDemoController(RealtimePushService pushService) {
        this.pushService = pushService;
    }

    /**
     * 模拟一次签到广播：
     * {@code POST /api/ws/demo/checkin/12?name=张三&studentId=101}
     */
    @PostMapping("/checkin/{classroomId}")
    public ResponseEntity<Map<String, Object>> demoCheckin(
            @PathVariable long classroomId,
            @RequestParam(defaultValue = "演示同学") String name,
            @RequestParam(defaultValue = "9001") long studentId) {
        int count = counter.incrementAndGet();
        String masked = MaskUtil.mask(name);
        pushService.pushCheckin(classroomId, studentId, masked, count);
        log.info("DEMO 触发签到广播 classroom={} name={} count={}", classroomId, masked, count);
        return ResponseEntity.ok(Map.of(
                "code", 0,
                "message", "已触发 CHECKIN 广播",
                "data", Map.of("classroomId", classroomId, "realName", masked, "checkedInCount", count)));
    }

    /**
     * 模拟一次发题广播（第 2 周）：
     * {@code POST /api/ws/demo/exercise/12?exerciseId=1&duration=30}
     * 学生端与大屏同时收到 EXERCISE_PUBLISHED，题干/选项用默认值，可覆盖。
     */
    @PostMapping("/exercise/{classroomId}")
    public ResponseEntity<Map<String, Object>> demoExercise(
            @PathVariable long classroomId,
            @RequestParam(defaultValue = "1") long exerciseId,
            @RequestParam(defaultValue = "single") String type,
            @RequestParam(defaultValue = "演示题：下面哪一项是正确的？") String stem,
            @RequestParam(defaultValue = "30") int duration) {
        ExercisePayload payload = new ExercisePayload(
                exerciseId, type, stem,
                java.util.List.of("A. 选项一", "B. 选项二", "C. 选项三", "D. 选项四"),
                duration);
        pushService.pushExercisePublished(classroomId, payload);
        log.info("DEMO 触发发题广播 classroom={} exercise={} duration={}", classroomId, exerciseId, duration);
        return ResponseEntity.ok(Map.of(
                "code", 0,
                "message", "已触发 EXERCISE_PUBLISHED 广播",
                "data", Map.of("classroomId", classroomId, "exerciseId", exerciseId, "durationSeconds", duration)));
    }

    /**
     * 模拟一次交卷广播（第 2 周）：
     * {@code POST /api/ws/demo/answer/12?exerciseId=1&submitted=5&total=45}
     * 只推教师端与大屏（/teacher 子频道），学生端收不到。
     */
    @PostMapping("/answer/{classroomId}")
    public ResponseEntity<Map<String, Object>> demoAnswer(
            @PathVariable long classroomId,
            @RequestParam(defaultValue = "1") long exerciseId,
            @RequestParam(defaultValue = "1") int submitted,
            @RequestParam(defaultValue = "45") int total) {
        pushService.pushAnswerSubmitted(classroomId, exerciseId, submitted, total);
        log.info("DEMO 触发交卷广播 classroom={} exercise={} {}/{}", classroomId, exerciseId, submitted, total);
        return ResponseEntity.ok(Map.of(
                "code", 0,
                "message", "已触发 ANSWER_SUBMITTED 广播（仅教师端/大屏）",
                "data", Map.of("classroomId", classroomId, "exerciseId", exerciseId,
                        "submittedCount", submitted, "totalStudents", total)));
    }

    /** 查询当前累计触发次数，便于自测对照。 */
    @PostMapping("/reset")
    public ResponseEntity<Map<String, Object>> reset() {
        counter.set(0);
        return ResponseEntity.ok(Map.of("code", 0, "message", "计数器已清零"));
    }
}
