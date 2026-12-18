package com.classroom.config;

import com.classroom.session.LoginSessionRegistry;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.servlet.HandlerInterceptor;





public class AuthInterceptor implements HandlerInterceptor {

    public static final String ATTR_LOGIN_USER = "loginUser";

    private final LoginSessionRegistry sessionRegistry;

    public AuthInterceptor(LoginSessionRegistry sessionRegistry) {
        this.sessionRegistry = sessionRegistry;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String token = request.getHeader("token");
        LoginSessionRegistry.SessionUser user = sessionRegistry.get(token);
        if (token == null || token.isBlank() || user == null) {
            
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"code\":401,\"msg\":\"请先登录\",\"data\":null}");
            return false;
        }

        request.setAttribute(ATTR_LOGIN_USER, user);
        return true;
    }
}
