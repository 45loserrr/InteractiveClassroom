package com.classroom.websocket.config;

import com.classroom.websocket.session.SessionRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.stereotype.Component;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * STOMP 入站拦截器：监听 SUBSCRIBE 帧，把会话登记到目标课堂房间；
 * 监听 DISCONNECT 帧，主动清理会话，避免内存泄漏。
 *
 * <p>这是会话归属的「最终真相」——以客户端实际订阅的 {@code /topic/classroom/{id}} 为准，
 * 而非握手参数，从根本上防止串台。
 *
 * @author M4 实时服务
 */
@Component
public class StompInboundChannelInterceptor implements ChannelInterceptor {

    private static final Logger log = LoggerFactory.getLogger(StompInboundChannelInterceptor.class);
    private static final Pattern ROOM_DEST = Pattern.compile("^/topic/classroom/(\\d+)$");

    private final SessionRegistry sessionRegistry;

    public StompInboundChannelInterceptor(SessionRegistry sessionRegistry) {
        this.sessionRegistry = sessionRegistry;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(message);
        StompCommand command = accessor.getCommand();
        String sessionId = accessor.getSessionId();

        if (command == StompCommand.SUBSCRIBE && sessionId != null) {
            String destination = accessor.getDestination();
            Matcher matcher = destination == null ? null : ROOM_DEST.matcher(destination);
            if (matcher != null && matcher.matches()) {
                long classroomId = Long.parseLong(matcher.group(1));
                sessionRegistry.register(classroomId, sessionId);
                log.debug("会话 {} 订阅课堂 {}，房间在线 {}", sessionId, classroomId, sessionRegistry.sizeOf(classroomId));
            }
        } else if (command == StompCommand.DISCONNECT && sessionId != null) {
            sessionRegistry.unregister(sessionId);
        }
        return message;
    }
}
