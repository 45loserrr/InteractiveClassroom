package com.classroom.websocket.session;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 会话注册表：按 classroomId 分房间维护在线会话，连接关闭时必须移除，避免内存泄漏。
 *
 * <p>数据结构：
 * <ul>
 *   <li>{@code rooms}: classroomId -> 该房间的 sessionId 集合</li>
 *   <li>{@code sessionToRoom}: sessionId -> classroomId（关闭时 O(1) 反查清理）</li>
 * </ul>
 *
 * <p>所有集合均为并发安全（ConcurrentHashMap + newKeySet），不使用同步块，
 * 满足手册「会话集合要并发安全」红线。
 *
 * @author M4 实时服务
 */
@Component
public class SessionRegistry {

    private static final Logger log = LoggerFactory.getLogger(SessionRegistry.class);

    private final Map<Long, Set<String>> rooms = new ConcurrentHashMap<>();
    private final Map<String, Long> sessionToRoom = new ConcurrentHashMap<>();

    /**
     * 登记一个会话到指定课堂房间。重复登记同一 session 会先清理旧房间再入新房间，
     * 保证一个会话只属于一个课堂，绝不串台。
     */
    public void register(long classroomId, String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return;
        }
        Long oldRoom = sessionToRoom.put(sessionId, classroomId);
        if (oldRoom != null && oldRoom != classroomId) {
            Set<String> oldSet = rooms.get(oldRoom);
            if (oldSet != null) {
                oldSet.remove(sessionId);
                if (oldSet.isEmpty()) {
                    rooms.remove(oldRoom, oldSet);
                }
            }
            log.debug("会话 {} 从课堂 {} 迁移到 {}", sessionId, oldRoom, classroomId);
        }
        rooms.computeIfAbsent(classroomId, k -> ConcurrentHashMap.newKeySet()).add(sessionId);
    }

    /** 会话关闭时清理：先从反查表取房间，再从房间集合移除。 */
    public void unregister(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return;
        }
        Long classroomId = sessionToRoom.remove(sessionId);
        if (classroomId == null) {
            return;
        }
        Set<String> set = rooms.get(classroomId);
        if (set != null) {
            set.remove(sessionId);
            if (set.isEmpty()) {
                rooms.remove(classroomId, set);
            }
        }
        log.debug("会话 {} 已从课堂 {} 移除，当前在线 {}", sessionId, classroomId, sizeOf(classroomId));
    }

    /** 获取某课堂的会话快照（只读，不可修改）。 */
    public Set<String> sessionsOf(long classroomId) {
        Set<String> set = rooms.get(classroomId);
        if (set == null || set.isEmpty()) {
            return Collections.emptySet();
        }
        return Collections.unmodifiableSet(Set.copyOf(set));
    }

    /** 某课堂在线会话数。 */
    public int sizeOf(long classroomId) {
        Set<String> set = rooms.get(classroomId);
        return set == null ? 0 : set.size();
    }

    /** 全部在线会话数（压测时观察用）。 */
    public int totalSize() {
        return sessionToRoom.size();
    }

    /** 查询会话所属课堂，未登记返回 null。 */
    public Long roomOf(String sessionId) {
        return sessionToRoom.get(sessionId);
    }

    /** 仅供单测清理使用。 */
    void clear() {
        rooms.clear();
        sessionToRoom.clear();
    }
}
