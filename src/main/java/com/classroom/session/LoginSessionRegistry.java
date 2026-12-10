package com.classroom.session;

import com.classroom.entity.User;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 登录会话注册表：内存保存 token → 用户，用于在线人数、登录态校验和接口取当前用户。
 * 课程大作业简化版，单机部署够用；生产环境换成 Redis/数据库会话。
 */
@Component
public class LoginSessionRegistry {

    /** 在线用户信息 */
    public record SessionUser(Long userId, String username, String role, String realName) {
    }

    private final Map<String, SessionUser> sessions = new ConcurrentHashMap<>();

    public void login(String token, User user) {
        sessions.put(token, new SessionUser(user.getId(), user.getUsername(), user.getRole(), user.getRealName()));
    }

    public SessionUser get(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        return sessions.get(token);
    }

    public void remove(String token) {
        if (token != null) {
            sessions.remove(token);
        }
    }

    public List<SessionUser> onlineList() {
        List<SessionUser> list = new ArrayList<>(sessions.values());
        list.sort((a, b) -> a.username().compareToIgnoreCase(b.username()));
        return list;
    }

    public int onlineCount() {
        return sessions.size();
    }

    /** 导出为 Map，方便返回给前端 */
    public List<Map<String, Object>> onlineData() {
        List<Map<String, Object>> data = new ArrayList<>();
        for (SessionUser u : sessions.values()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("userId", u.userId());
            m.put("username", u.username());
            m.put("role", u.role());
            m.put("realName", u.realName());
            data.add(m);
        }
        return data;
    }
}
