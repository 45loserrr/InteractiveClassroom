package com.classroom.websocket.push;

import com.classroom.websocket.message.WsMessage;
import com.classroom.websocket.session.SessionRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.util.Set;

/**
 * 实时广播器：M4 的核心出口。
 *
 * <p><b>红线</b>：
 * <ul>
 *   <li>广播必须 try/catch——推送异常绝不能把签到、答题主流程搞挂；</li>
 *   <li>严格按 classroomId 分房间，绝不群发；</li>
 *   <li>不在 WS 线程查库或做重计算——数据由 Service 组装好再交给你推。</li>
 * </ul>
 *
 * @author M4 实时服务
 */
@Service
public class RealtimeBroadcaster {

    private static final Logger log = LoggerFactory.getLogger(RealtimeBroadcaster.class);

    /** 订阅路径前缀，与 docs/04 §8 契约一致 */
    public static final String TOPIC_PREFIX = "/topic/classroom/";
    /** 教师/大屏专用子频道（第 2 周 ANSWER_SUBMITTED 定向推送用） */
    public static final String TEACHER_SUFFIX = "/teacher";

    private final SimpMessagingTemplate messagingTemplate;
    private final SessionRegistry sessionRegistry;

    public RealtimeBroadcaster(SimpMessagingTemplate messagingTemplate, SessionRegistry sessionRegistry) {
        this.messagingTemplate = messagingTemplate;
        this.sessionRegistry = sessionRegistry;
    }

    /** 向整个课堂房间广播消息（全房间：学生端 / 教师端 / 大屏都能收到）。 */
    public void broadcast(long classroomId, WsMessage message) {
        send(TOPIC_PREFIX + classroomId, classroomId, message);
    }

    /** 只向某课堂的教师端与大屏推送（第 2 周 ANSWER_SUBMITTED 用）。 */
    public void broadcastToTeacher(long classroomId, WsMessage message) {
        send(TOPIC_PREFIX + classroomId + TEACHER_SUFFIX, classroomId, message);
    }

    /**
     * 实际发送：try/catch 包裹，失败只记日志，不向调用方抛异常。
     * 推送是「通知」，失败不影响业务主流程；前端靠 HTTP 轮询兜底。
     */
    private void send(String destination, long classroomId, WsMessage message) {
        try {
            messagingTemplate.convertAndSend(destination, message);
            log.debug("WS 推送成功 dest={} type={} roomSize={}",
                    destination, message.getType(), sessionRegistry.sizeOf(classroomId));
        } catch (Exception e) {
            // 绝不让推送异常冒泡到业务 Service
            log.error("WS 推送失败（不影响业务主流程）dest={} type={} err={}",
                    destination, message.getType(), e.getMessage(), e);
        }
    }

    /** 查询房间在线会话数（演示 / 压测用）。 */
    public int onlineCount(long classroomId) {
        Set<String> sessions = sessionRegistry.sessionsOf(classroomId);
        return sessions.size();
    }
}
