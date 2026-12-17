package com.classroom.config;

import com.classroom.session.LoginSessionRegistry;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 登录拦截器：除了 /api/auth/** 之外的所有接口都要带 token，
 * token 必须在会话注册表里（登录过），并在 request 里放上当前用户，供各接口取用。
 */
public class AuthInterceptor implements HandlerInterceptor {

    public static final String ATTR_LOGIN_USER = "loginUser";

    private final LoginSessionRegistry sessionRegistry;

    public AuthInterceptor(LoginSessionRegistry sessionRegistry) {
        this.sessionRegistry = sessionRegistry;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        // 浏览器跨域预检请求直接放行
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String token = request.getHeader("token");
        LoginSessionRegistry.SessionUser user = sessionRegistry.get(token);
        if (token == null || token.isBlank() || user == null) {
            // 没登录或登录已失效：返回 401，前端 common.js 会跳回登录页
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"code\":401,\"msg\":\"请先登录\",\"data\":null}");
            return false;
        }

        request.setAttribute(ATTR_LOGIN_USER, user);
        return true;
    }
}
