package com.classroom.session;

import com.classroom.entity.User;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class LoginSessionRegistry {

    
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

    
    public void removeByUserId(Long userId) {
        if (userId != null) {
            sessions.entrySet().removeIf(e -> userId.equals(e.getValue().userId()));
        }
    }

    public List<SessionUser> onlineList() {
        List<SessionUser> list = new ArrayList<>(sessions.values());
        list.sort((a, b) -> a.username().compareToIgnoreCase(b.username()));
        return list;
    }

    public int onlineCount() {
        return (int) sessions.values().stream()
                .map(SessionUser::userId)
                .distinct()
                .count();
    }

    public List<Map<String, Object>> onlineData() {
        Map<Long, SessionUser> unique = new LinkedHashMap<>();
        for (SessionUser u : sessions.values()) {
            unique.putIfAbsent(u.userId(), u);
        }
        List<Map<String, Object>> data = new ArrayList<>();
        for (SessionUser u : unique.values()) {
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
