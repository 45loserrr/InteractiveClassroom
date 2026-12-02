package com.classroom.websocket.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * WebSocket / STOMP 配置：单端点 /ws，按课堂分房间广播。
 *
 * <p>契约见 docs/04 §8：
 * <ul>
 *   <li>端点：{@code ws://localhost:8080/ws}</li>
 *   <li>订阅前缀：{@code /topic/classroom/{classroomId}}</li>
 *   <li>发送前缀：{@code /app/classroom/{classroomId}}</li>
 * </ul>
 *
 * <p>启用 SockJS 兜底：浏览器不支持原生 WebSocket 时自动降级。
 * allowedOriginPatterns 用通配符是为了让 5173/5174/5175 三个前端 dev server 都能连。
 *
 * @author M4 实时服务
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final ClassroomHandshakeInterceptor handshakeInterceptor;
    private final StompInboundChannelInterceptor inboundInterceptor;

    public WebSocketConfig(ClassroomHandshakeInterceptor handshakeInterceptor,
                           StompInboundChannelInterceptor inboundInterceptor) {
        this.handshakeInterceptor = handshakeInterceptor;
        this.inboundInterceptor = inboundInterceptor;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws")
                .setAllowedOriginPatterns("*")
                .addInterceptors(handshakeInterceptor)
                .withSockJS();
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        // 简单内存 broker：单实例、单课堂 ≤60 会话，无需 Redis/MQ（见 docs/05 §1.2）
        registry.enableSimpleBroker("/topic");
        registry.setApplicationDestinationPrefixes("/app");
        // 如需点对点推送教师端/大屏，用 /user/{username}/topic/...（第 2 周 ANSWER_SUBMITTED 可用）
        registry.setUserDestinationPrefix("/user");
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(inboundInterceptor);
    }
}
