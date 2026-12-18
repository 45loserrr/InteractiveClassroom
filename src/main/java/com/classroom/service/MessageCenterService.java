package com.classroom.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.classroom.entity.Message;
import com.classroom.entity.MessageTemplate;
import com.classroom.entity.User;
import com.classroom.mapper.MessageMapper;
import com.classroom.mapper.UserMapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class MessageCenterService {

    public static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final Map<String, String> BIZ_LABELS = new LinkedHashMap<>();
    private static final Set<String> ALL_TOKENS = Set.of("all", "@all", "全体", "全体学生", "全部", "全部学生", "全班", "全班学生", "所有学生", "所有");
    private static final String UNREAD_PREFIX = "classroom:msg:unread:";
    private static final String STATS_KEY = "classroom:msg:stats";
    private static final Duration UNREAD_TTL = Duration.ofMinutes(10);
    private static final Duration STATS_TTL = Duration.ofSeconds(30);

    static {
        BIZ_LABELS.put("homework", "作业");
        BIZ_LABELS.put("answer", "答题");
        BIZ_LABELS.put("grade", "成绩");
        BIZ_LABELS.put("notice", "公告");
        BIZ_LABELS.put("todo", "待办");
        BIZ_LABELS.put("system", "系统");
    }

    private final MessageMapper messageMapper;
    private final UserMapper userMapper;
    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;

    public MessageCenterService(MessageMapper messageMapper, UserMapper userMapper,
                                StringRedisTemplate redis, ObjectMapper objectMapper) {
        this.messageMapper = messageMapper;
        this.userMapper = userMapper;
        this.redis = redis;
        this.objectMapper = objectMapper;
    }

    public String bizTypeLabel(String bizType) {
        if (bizType == null || bizType.isBlank()) {
            return BIZ_LABELS.get("system");
        }
        return BIZ_LABELS.getOrDefault(bizType, bizType);
    }

    public String effectiveBizType(Message message) {
        if (message.getBizType() == null || message.getBizType().isBlank()) {
            return "system";
        }
        return message.getBizType();
    }

    public String displayName(User user) {
        if (user == null) {
            return "";
        }
        if (user.getRealName() != null && !user.getRealName().isBlank()) {
            return user.getRealName();
        }
        return user.getUsername();
    }

    public String timeText(LocalDateTime time) {
        return time == null ? null : time.format(TIME);
    }

    public List<Map<String, Object>> categories() {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map.Entry<String, String> entry : BIZ_LABELS.entrySet()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("value", entry.getKey());
            row.put("label", entry.getValue());
            row.put("bizType", entry.getKey());
            row.put("bizName", entry.getValue());
            rows.add(row);
        }
        return rows;
    }

    public long unreadCount(Long userId) {
        String key = unreadKey(userId);
        try {
            String cached = redis.opsForValue().get(key);
            if (cached != null) {
                try {
                    return Long.parseLong(cached);
                } catch (NumberFormatException ignored) {
                }
            }
        } catch (RuntimeException ignored) {
        }
        Long count = messageMapper.selectCount(new QueryWrapper<Message>().eq("receiver_id", userId).eq("is_read", 0));
        long value = count == null ? 0 : count;
        try {
            redis.opsForValue().set(key, String.valueOf(value), UNREAD_TTL);
        } catch (RuntimeException ignored) {
        }
        return value;
    }

    public void evictUnread(Long userId) {
        if (userId == null) {
            return;
        }
        try {
            redis.delete(unreadKey(userId));
        } catch (RuntimeException ignored) {
        }
    }

    public void evictAllUnread(Collection<Long> userIds) {
        if (userIds == null) {
            return;
        }
        for (Long userId : userIds) {
            evictUnread(userId);
        }
    }

    public void evictStats() {
        try {
            redis.delete(STATS_KEY);
        } catch (RuntimeException ignored) {
        }
    }

    public Map<String, Object> stats() {
        try {
            String cached = redis.opsForValue().get(STATS_KEY);
            if (cached != null) {
                return objectMapper.readValue(cached, new TypeReference<LinkedHashMap<String, Object>>() {
                });
            }
        } catch (Exception ignored) {
        }
        Map<String, Object> data = computeStats();
        try {
            redis.opsForValue().set(STATS_KEY, objectMapper.writeValueAsString(data), STATS_TTL);
        } catch (Exception ignored) {
        }
        return data;
    }

    private Map<String, Object> computeStats() {
        List<Message> rows = messageMapper.selectList(new QueryWrapper<Message>()
                .select("id", "is_read", "create_time", "biz_type"));
        long total = rows.size();
        long read = 0;
        long todaySent = 0;
        LocalDate today = LocalDate.now();
        Map<String, long[]> aggregate = new LinkedHashMap<>();
        for (String key : BIZ_LABELS.keySet()) {
            aggregate.put(key, new long[2]);
        }
        for (Message message : rows) {
            long isRead = message.getIsRead() != null && message.getIsRead() == 1 ? 1 : 0;
            read += isRead;
            if (message.getCreateTime() != null && today.equals(message.getCreateTime().toLocalDate())) {
                todaySent++;
            }
            String key = effectiveBizType(message);
            long[] counts = aggregate.computeIfAbsent(key, ignored -> new long[2]);
            counts[0]++;
            counts[1] += isRead;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", total);
        data.put("sentTotal", total);
        data.put("read", read);
        data.put("unread", total - read);
        data.put("readRate", rate(read, total));
        data.put("todaySent", todaySent);
        Map<String, Object> byBizType = new LinkedHashMap<>();
        List<Map<String, Object>> bizStats = new ArrayList<>();
        for (Map.Entry<String, long[]> entry : aggregate.entrySet()) {
            String key = entry.getKey();
            long[] counts = entry.getValue();
            byBizType.put(key, counts[0]);
            if (counts[0] == 0 && !BIZ_LABELS.containsKey(key)) {
                continue;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("bizType", key);
            row.put("bizTypeLabel", bizTypeLabel(key));
            row.put("bizName", bizTypeLabel(key));
            row.put("total", counts[0]);
            row.put("read", counts[1]);
            row.put("unread", counts[0] - counts[1]);
            row.put("readRate", rate(counts[1], counts[0]));
            bizStats.add(row);
        }
        data.put("byBizType", byBizType);
        data.put("bizStats", bizStats);
        return data;
    }

    public double rate(long part, long total) {
        if (total <= 0) {
            return 0.0;
        }
        return Math.round(part * 1000.0 / total) / 10.0;
    }

    private String unreadKey(Long userId) {
        return UNREAD_PREFIX + userId;
    }

    public Map<String, Object> templateView(MessageTemplate template) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", template.getId());
        row.put("name", template.getName());
        row.put("bizType", template.getBizType());
        row.put("bizTypeLabel", bizTypeLabel(template.getBizType()));
        row.put("title", template.getTitle());
        row.put("content", template.getContent());
        row.put("channels", template.getChannels());
        row.put("quietStart", template.getQuietStart());
        row.put("quietEnd", template.getQuietEnd());
        row.put("status", template.getStatus());
        row.put("creatorId", template.getCreatorId());
        row.put("createTime", timeText(template.getCreateTime()));
        row.put("updateTime", timeText(template.getUpdateTime()));
        Long used = messageMapper.selectCount(new QueryWrapper<Message>().eq("template_id", template.getId()));
        row.put("usedCount", used == null ? 0 : used);
        return row;
    }

    public String render(String text, String bizName, String receiverName, String bizType) {
        if (text == null) {
            return "";
        }
        String name = bizName == null ? "" : bizName;
        String receiver = receiverName == null ? "" : receiverName;
        String label = bizTypeLabel(bizType);
        return text.replace("{bizName}", name)
                .replace("{receiverName}", receiver)
                .replace("{bizTypeLabel}", label)
                .replace("{bizType}", label);
    }

    public Map<String, Object> parseReceivers(String text) {
        List<User> students = userMapper.selectList(new QueryWrapper<User>()
                .eq("role", "student").eq("status", 1).orderByAsc("id"));
        Map<Long, User> matched = new LinkedHashMap<>();
        Set<String> unmatched = new LinkedHashSet<>();
        boolean all = false;
        String source = text == null ? "" : text.trim().replaceAll("(?i)class\\s+all", "all");
        if (!source.isEmpty()) {
            String[] tokens = source.split("[,\\n\\r，、;；|\\s]+");
            for (String raw : tokens) {
                String token = raw.trim();
                if (token.isEmpty()) {
                    continue;
                }
                if (ALL_TOKENS.contains(token.toLowerCase(Locale.ROOT))) {
                    all = true;
                    for (User student : students) {
                        matched.putIfAbsent(student.getId(), student);
                    }
                    continue;
                }
                User hit = null;
                for (User student : students) {
                    if (student.getUsername() != null && student.getUsername().equalsIgnoreCase(token)) {
                        hit = student;
                        break;
                    }
                }
                if (hit == null) {
                    for (User student : students) {
                        if (student.getRealName() != null && student.getRealName().equals(token)) {
                            hit = student;
                            break;
                        }
                    }
                }
                if (hit == null && token.matches("\\d+")) {
                    try {
                        Long id = Long.valueOf(token);
                        for (User student : students) {
                            if (id.equals(student.getId())) {
                                hit = student;
                                break;
                            }
                        }
                    } catch (NumberFormatException ignored) {
                    }
                }
                if (hit == null) {
                    unmatched.add(token);
                } else {
                    matched.putIfAbsent(hit.getId(), hit);
                }
            }
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (User student : matched.values()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", student.getId());
            row.put("username", student.getUsername());
            row.put("realName", student.getRealName());
            row.put("name", displayName(student));
            row.put("role", student.getRole());
            rows.add(row);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("matched", rows);
        data.put("unmatched", new ArrayList<>(unmatched));
        data.put("allStudents", all);
        data.put("total", rows.size());
        return data;
    }
}
