package com.classroom.common;

import com.classroom.session.LoginSessionRegistry;
import com.ruoyi.common.core.domain.model.LoginUser;
import com.ruoyi.common.utils.SecurityUtils;
import jakarta.servlet.http.HttpServletRequest;

/**
 * 原业务代码的统一取当前登录用户方法。
 *
 * 接入若依后，登录、令牌、角色都由若依的 Spring Security + JWT + Redis 负责，
 * 这里只做一层适配：从若依 SecurityContext 里取出当前用户，映射成原业务代码
 * 使用的 SessionUser（teacher / student）。
 */
public final class AuthUtil {

    private AuthUtil() {
    }

    public static LoginSessionRegistry.SessionUser user(HttpServletRequest request) {
        try {
            LoginUser loginUser = SecurityUtils.getLoginUser();
            if (loginUser == null || loginUser.getUser() == null) {
                return null;
            }
            // 当前系统中 teacher 账号是若依超级管理员（user_id=1），其余均为学生。
            // 同时兼容以后新增的非管理员教师角色（role_key = teacher）。
            String role = "student";
            boolean isTeacher = Long.valueOf(1L).equals(loginUser.getUserId())
                    || "teacher".equals(loginUser.getUsername());
            if (!isTeacher && loginUser.getUser().getRoles() != null) {
                isTeacher = loginUser.getUser().getRoles().stream().anyMatch(r ->
                        "teacher".equals(r.getRoleKey()) || "admin".equals(r.getRoleKey()));
            }
            if (isTeacher) {
                role = "teacher";
            }
            String realName = loginUser.getUser().getNickName();
            if (realName == null || realName.isBlank()) {
                realName = loginUser.getUsername();
            }
            return new LoginSessionRegistry.SessionUser(
                    loginUser.getUserId(), loginUser.getUsername(), role, realName);
        } catch (Exception e) {
            return null;
        }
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
