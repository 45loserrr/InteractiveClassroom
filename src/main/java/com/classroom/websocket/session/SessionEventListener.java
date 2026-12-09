package com.classroom.websocket.session;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

/**
 * 会话生命周期事件监听：兜底清理会话。
 *
 * <p>STOMP DISCONNECT 帧正常情况下由 {@code StompInboundChannelInterceptor} 处理；
 * 但客户端直接关闭 TCP / 网络闪断时可能收不到 DISCONNECT 帧，
 * 这里监听底层断开事件做二次清理，双保险防止会话泄漏（手册 §4.2 红线）。
 *
 * @author M4 实时服务
 */
@Component
public class SessionEventListener {

    private static final Logger log = LoggerFactory.getLogger(SessionEventListener.class);

    private final SessionRegistry sessionRegistry;

    public SessionEventListener(SessionRegistry sessionRegistry) {
        this.sessionRegistry = sessionRegistry;
    }

    @EventListener
    public void onConnected(SessionConnectedEvent event) {
        log.debug("WS 连接建立, 属性={}", event.getMessage().getHeaders());
    }

    @EventListener
    public void onDisconnect(SessionDisconnectEvent event) {
        String sessionId = event.getSessionId();
        log.debug("WS 连接断开，清理会话 {}", sessionId);
        sessionRegistry.unregister(sessionId);
    }
}
