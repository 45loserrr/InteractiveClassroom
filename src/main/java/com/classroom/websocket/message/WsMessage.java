package com.classroom.websocket.message;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 统一 WebSocket 消息体：{@code {"type":"CHECKIN","timestamp":1735689600000,"payload":{}}}。
 *
 * <p><b>重要约定</b>：消息只做「通知」，不做数据真相。前端收到消息后如需完整数据，
 * 必须再拉一次 HTTP 接口（见 docs/05 §5.2），避免消息丢包导致状态错乱。
 *
 * @author M4 实时服务
 */
public class WsMessage {

    /** 消息类型，取值见 {@link MessageType} */
    private final String type;
    /** 服务端时间戳，毫秒（Instant，避免客户端时间不一致） */
    private final long timestamp;
    /** 业务载荷 */
    private final Object payload;

    public WsMessage(String type, Object payload) {
        this(type, Instant.now().toEpochMilli(), payload);
    }

    public WsMessage(String type, long timestamp, Object payload) {
        this.type = type;
        this.timestamp = timestamp;
        this.payload = payload;
    }

    /** 快速构造一条消息（时间戳取当前服务端时间）。 */
    public static WsMessage of(String type, Object payload) {
        return new WsMessage(type, payload);
    }

    /** 构造一个空的 payload（用于 CLASS_CLOSED 等无业务数据的消息）。 */
    public static WsMessage of(String type) {
        return new WsMessage(type, new LinkedHashMap<String, Object>());
    }

    /** 链式构造 payload，避免调用方写一堆 Map.put。 */
    public static PayloadBuilder payload(String type) {
        return new PayloadBuilder(type);
    }

    public String getType() {
        return type;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public Object getPayload() {
        return payload;
    }

    /** payload 构造器。 */
    public static final class PayloadBuilder {
        private final String type;
        private final Map<String, Object> data = new LinkedHashMap<>();

        private PayloadBuilder(String type) {
            this.type = type;
        }

        public PayloadBuilder put(String key, Object value) {
            data.put(key, value);
            return this;
        }

        public WsMessage build() {
            return new WsMessage(type, data);
        }
    }
}
