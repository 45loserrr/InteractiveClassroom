package com.classroom.websocket.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.Map;

/**
 * 握手拦截器：从 URL 查询参数读取 classroomId，写入 WebSocket session 属性，
 * 供连接/断开事件监听使用；同时把 userId / role 带进来便于日志追踪。
 *
 * <p>前端连接示例：{@code ws://localhost:8080/ws?classroomId=12&role=student}
 *
 * @author M4 实时服务
 */
@Component
public class ClassroomHandshakeInterceptor implements HandshakeInterceptor {

    private static final Logger log = LoggerFactory.getLogger(ClassroomHandshakeInterceptor.class);

    public static final String ATTR_CLASSROOM_ID = "classroomId";
    public static final String ATTR_ROLE = "role";
    public static final String ATTR_USER_ID = "userId";

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler wsHandler, Map<String, Object> attributes) {
        if (request instanceof ServletServerHttpRequest servletRequest) {
            var req = servletRequest.getServletRequest();
            putLong(attributes, ATTR_CLASSROOM_ID, req.getParameter(ATTR_CLASSROOM_ID));
            putString(attributes, ATTR_ROLE, req.getParameter(ATTR_ROLE));
            putString(attributes, ATTR_USER_ID, req.getParameter(ATTR_USER_ID));
        }
        log.debug("WS 握手属性: {}", attributes);
        // 不因参数缺失而拒绝连接：房间归属最终以 SUBSCRIBE 的 /topic/classroom/{id} 为准。
        return true;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler wsHandler, Exception exception) {
        if (exception != null) {
            log.warn("WS 握手异常: {}", exception.getMessage());
        }
    }

    private static void putString(Map<String, Object> attributes, String key, String value) {
        if (value != null && !value.isBlank()) {
            attributes.put(key, value);
        }
    }

    private static void putLong(Map<String, Object> attributes, String key, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        try {
            attributes.put(key, Long.parseLong(value.trim()));
        } catch (NumberFormatException e) {
            log.warn("WS 握手参数 {} 非法: {}", key, value);
        }
    }
}
