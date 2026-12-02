package com.classroom.websocket.push;

import com.classroom.websocket.message.AnswerPayload;
import com.classroom.websocket.message.ExercisePayload;
import com.classroom.websocket.message.MessageType;
import com.classroom.websocket.message.WsMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 实时推送服务：给 M3 后端 API 调用的「一行式」入口。
 *
 * <p>设计目的：把「什么时候推」和「推什么」解耦——
 * M3 只管在业务成功后调用本 Service 的方法，不用碰 WebSocket 细节；
 * M4 负责组装统一消息体和房间路由。
 *
 * <p>触发方式约定（手册 §1.4 / §2.3）：
 * <b>方案 A（推荐）Service 调用</b>：M3 在 CheckinService / ExerciseService 入库成功后注入本类并调用。
 * 若改用 AOP 切面触发，需与 M3 确认方法签名，避免在切面里查库。
 *
 * @author M4 实时服务
 */
@Service
public class RealtimePushService {

    private static final Logger log = LoggerFactory.getLogger(RealtimePushService.class);

    private final RealtimeBroadcaster broadcaster;

    public RealtimePushService(RealtimeBroadcaster broadcaster) {
        this.broadcaster = broadcaster;
    }

    /**
     * 推送签到消息（第 1 周）。
     *
     * @param classroomId    课堂 ID
     * @param studentId      学生 ID
     * @param maskedRealName 已脱敏姓名（如 张*明），脱敏由 M3 或本层调用 MaskUtil 完成
     * @param checkedInCount 当前已签到人数
     */
    public void pushCheckin(long classroomId, long studentId, String maskedRealName, int checkedInCount) {
        WsMessage message = WsMessage.payload(MessageType.CHECKIN)
                .put("studentId", studentId)
                .put("realName", maskedRealName)
                .put("checkedInCount", checkedInCount)
                .build();
        log.info("推送 CHECKIN: classroom={} student={} count={}", classroomId, studentId, checkedInCount);
        broadcaster.broadcast(classroomId, message);
    }

    /**
     * 发布题目（第 2 周）：题干、选项、倒计时秒数，学生端与大屏同时收到。
     * payload 字段严格按 docs/04 §8：exerciseId, type, stem, options, durationSeconds。
     *
     * <p>兼容签名：M3 传任意 POJO / Map 均可（内部反射取值）；若传 {@link ExercisePayload}
     * 则走强类型重载，免反射。签名保持不变，M3 无需改调用。
     */
    public void pushExercisePublished(long classroomId, Object exercisePayload) {
        if (exercisePayload instanceof ExercisePayload ep) {
            pushExercisePublished(classroomId, ep);
            return;
        }
        WsMessage message = WsMessage.payload(MessageType.EXERCISE_PUBLISHED)
                .put("exerciseId", get(exercisePayload, "exerciseId"))
                .put("type", get(exercisePayload, "type"))
                .put("stem", get(exercisePayload, "stem"))
                .put("options", get(exercisePayload, "options"))
                .put("durationSeconds", get(exercisePayload, "durationSeconds"))
                .build();
        log.info("推送 EXERCISE_PUBLISHED: classroom={} exercise={}", classroomId, get(exercisePayload, "exerciseId"));
        broadcaster.broadcast(classroomId, message);
    }

    /** 强类型重载：字段由 {@link ExercisePayload} 保证，免反射，推荐 M3 使用。 */
    public void pushExercisePublished(long classroomId, ExercisePayload payload) {
        log.info("推送 EXERCISE_PUBLISHED: classroom={} exercise={} duration={}s",
                classroomId, payload.exerciseId(), payload.durationSeconds());
        broadcaster.broadcast(classroomId, WsMessage.of(MessageType.EXERCISE_PUBLISHED, payload.toMap()));
    }

    /**
     * 交卷（第 2 周）：已交/应到人数，只推教师端与大屏（/teacher 子频道，学生端收不到）。
     */
    public void pushAnswerSubmitted(long classroomId, long exerciseId, int submittedCount, int totalStudents) {
        WsMessage message = WsMessage.payload(MessageType.ANSWER_SUBMITTED)
                .put("exerciseId", exerciseId)
                .put("submittedCount", submittedCount)
                .put("totalStudents", totalStudents)
                .build();
        log.info("推送 ANSWER_SUBMITTED: classroom={} exercise={} {}/{}",
                classroomId, exerciseId, submittedCount, totalStudents);
        broadcaster.broadcastToTeacher(classroomId, message);
    }

    /** 抢答开始（第 3 周）：含结束时间 endAt。 */
    public void pushRaceStarted(long classroomId, long raceId, Object endAt) {
        broadcaster.broadcast(classroomId,
                WsMessage.payload(MessageType.RACE_STARTED)
                        .put("raceId", raceId)
                        .put("endAt", endAt)
                        .build());
    }

    /** 首答（第 3 周）：由调用方用原子标记保证只调用一次，M4 不做去重判断。 */
    public void pushRaceFirst(long classroomId, long studentId, String maskedRealName, Object racedAt) {
        broadcaster.broadcast(classroomId,
                WsMessage.payload(MessageType.RACE_FIRST)
                        .put("studentId", studentId)
                        .put("realName", maskedRealName)
                        .put("racedAt", racedAt)
                        .build());
    }

    /** 课堂结束（第 5 周）。 */
    public void pushClassClosed(long classroomId) {
        broadcaster.broadcast(classroomId,
                WsMessage.payload(MessageType.CLASS_CLOSED)
                        .put("classroomId", classroomId)
                        .build());
    }

    /**
     * 从任意 POJO / Map 中读取字段（用反射，避免 M4 依赖 M3 的 DTO 类型）。
     * 取不到返回 null，由 Jackson 序列化时按 non_null 策略省略。
     */
    private static Object get(Object source, String field) {
        if (source == null) {
            return null;
        }
        if (source instanceof java.util.Map<?, ?> map) {
            return map.get(field);
        }
        try {
            var method = source.getClass().getMethod("get" + Character.toUpperCase(field.charAt(0)) + field.substring(1));
            return method.invoke(source);
        } catch (Exception e) {
            log.debug("读取字段 {} 失败: {}", field, e.getMessage());
            return null;
        }
    }
}
