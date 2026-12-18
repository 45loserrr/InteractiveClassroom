package com.classroom.session;

import com.classroom.entity.User;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Slf4j
@Component
public class LoginSessionRegistry {

    public record SessionUser(Long userId, String username, String role, String realName) {
    }

    private static final String TOKEN_PREFIX = "classroom:auth:session:";
    private static final String USER_PREFIX = "classroom:auth:user:";
    private static final String TOKENS_KEY = "classroom:auth:tokens";

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final Duration ttl;

    public LoginSessionRegistry(StringRedisTemplate redis, ObjectMapper objectMapper,
                                @Value("${classroom.session.ttl-minutes:720}") long ttlMinutes) {
        this.redis = redis;
        this.objectMapper = objectMapper;
        this.ttl = Duration.ofMinutes(Math.max(1, ttlMinutes));
    }

    public void login(String token, User user) {
        if (token == null || token.isBlank() || user == null) {
            return;
        }
        SessionUser session = new SessionUser(user.getId(), user.getUsername(), user.getRole(), user.getRealName());
        String json;
        try {
            json = objectMapper.writeValueAsString(session);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("登录会话序列化失败", exception);
        }
        redis.opsForValue().set(tokenKey(token), json, ttl);
        redis.opsForSet().add(TOKENS_KEY, token);
        redis.expire(TOKENS_KEY, ttl);
        if (user.getId() != null) {
            String userKey = userKey(user.getId());
            redis.opsForSet().add(userKey, token);
            redis.expire(userKey, ttl);
        }
    }

    public SessionUser get(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        String key = tokenKey(token);
        String json = redis.opsForValue().get(key);
        if (json == null) {
            return null;
        }
        try {
            return objectMapper.readValue(json, SessionUser.class);
        } catch (JsonProcessingException exception) {
            log.warn("忽略无法解析的登录会话");
            redis.delete(key);
            return null;
        }
    }

    public void remove(String token) {
        if (token == null || token.isBlank()) {
            return;
        }
        SessionUser user = get(token);
        redis.delete(tokenKey(token));
        redis.opsForSet().remove(TOKENS_KEY, token);
        if (user != null && user.userId() != null) {
            redis.opsForSet().remove(userKey(user.userId()), token);
        }
    }

    public void removeByUserId(Long userId) {
        if (userId == null) {
            return;
        }
        String userKey = userKey(userId);
        Set<String> tokens = redis.opsForSet().members(userKey);
        if (tokens != null) {
            for (String token : tokens) {
                if (token == null) {
                    continue;
                }
                redis.delete(tokenKey(token));
                redis.opsForSet().remove(TOKENS_KEY, token);
            }
        }
        redis.delete(userKey);
    }

    public List<SessionUser> onlineList() {
        Set<String> tokens = redis.opsForSet().members(TOKENS_KEY);
        if (tokens == null || tokens.isEmpty()) {
            return new ArrayList<>();
        }
        List<SessionUser> online = new ArrayList<>();
        for (String token : tokens) {
            if (token == null) {
                continue;
            }
            SessionUser user = get(token);
            if (user == null) {
                redis.opsForSet().remove(TOKENS_KEY, token);
            } else {
                online.add(user);
            }
        }
        online.sort(Comparator.comparing((SessionUser user) -> Objects.toString(user.username(), ""),
                        String.CASE_INSENSITIVE_ORDER)
                .thenComparing(SessionUser::userId, Comparator.nullsLast(Long::compareTo)));
        return online;
    }

    public int onlineCount() {
        return (int) onlineList().stream()
                .map(SessionUser::userId)
                .filter(Objects::nonNull)
                .distinct()
                .count();
    }

    public List<Map<String, Object>> onlineData() {
        Map<Long, SessionUser> unique = new LinkedHashMap<>();
        for (SessionUser user : onlineList()) {
            if (user.userId() != null) {
                unique.putIfAbsent(user.userId(), user);
            }
        }
        List<Map<String, Object>> data = new ArrayList<>();
        for (SessionUser user : unique.values()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("userId", user.userId());
            row.put("username", user.username());
            row.put("role", user.role());
            row.put("realName", user.realName());
            data.add(row);
        }
        return data;
    }

    private String tokenKey(String token) {
        return TOKEN_PREFIX + token;
    }

    private String userKey(Long userId) {
        return USER_PREFIX + userId;
    }
}
