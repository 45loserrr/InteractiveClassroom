package com.classroom.m1;

import com.classroom.common.AuthUtil;
import com.classroom.common.Result;
import com.classroom.session.LoginSessionRegistry.SessionUser;
import jakarta.servlet.http.HttpServletRequest;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;

public final class M1Support {
    public static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    public static final String DATE_TIME = "yyyy-MM-dd HH:mm:ss";

    private M1Support() {
    }

    public static Long teacherId(HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            throw new M1RequestException(denied.getMsg());
        }
        return AuthUtil.user(request).userId();
    }

    public static SessionUser student(HttpServletRequest request) {
        SessionUser user = AuthUtil.user(request);
        if (user == null || !"student".equals(user.role())) {
            throw new M1RequestException("请使用学生账号");
        }
        return user;
    }

    public static LocalDateTime now() {
        return LocalDateTime.now(ZONE).withNano(0);
    }

    public static String trim(String value) {
        return value == null ? "" : value.strip();
    }

    public static String text(String value, String label, int limit, boolean required) {
        String cleaned = trim(value);
        if (required && cleaned.isEmpty()) {
            throw new M1RequestException("请输入" + label);
        }
        if (cleaned.length() > limit) {
            throw new M1RequestException(label + "最多 " + limit + " 个字符");
        }
        return cleaned;
    }

    public static boolean matches(String value, String term) {
        return term.isBlank() || (value != null &&
            value.toLowerCase(Locale.ROOT).contains(term.toLowerCase(Locale.ROOT)));
    }

    public static <T> Page<T> page(List<T> rows, int page, int pageSize) {
        if (page < 1 || pageSize < 1 || pageSize > 100) {
            throw new M1RequestException("页码从 1 开始，每页允许 1 至 100 条");
        }
        int from = (int) Math.min(rows.size(), (long) (page - 1) * pageSize);
        int to = (int) Math.min(rows.size(), (long) from + pageSize);
        return new Page<>(rows.subList(from, to), rows.size(), page, pageSize);
    }

    public record Page<T>(List<T> rows, int total, int page, int pageSize) {
    }
}
