package com.classroom.common;

import com.classroom.config.AuthInterceptor;
import com.classroom.session.LoginSessionRegistry;
import jakarta.servlet.http.HttpServletRequest;

/** 从请求里取当前登录用户的工具方法。 */
public final class AuthUtil {

    private AuthUtil() {
    }

    public static LoginSessionRegistry.SessionUser user(HttpServletRequest request) {
        Object attr = request.getAttribute(AuthInterceptor.ATTR_LOGIN_USER);
        return attr instanceof LoginSessionRegistry.SessionUser u ? u : null;
    }

    /** 不是老师返回错误 Result，是老师返回 null */
    public static Result requireTeacher(HttpServletRequest request) {
        LoginSessionRegistry.SessionUser u = user(request);
        if (u == null) {
            return Result.error("请先登录");
        }
        if (!"teacher".equals(u.role())) {
            return Result.error("只有老师能操作");
        }
        return null;
    }
}
