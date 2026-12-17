package com.classroom.session;

/**
 * 原业务代码使用的当前登录用户结构。
 *
 * 会话存储已切换为若依自带的 JWT + Redis（TokenService），
 * 这里仅保留原代码引用的 SessionUser 记录类型，不再在内存中保存 token。
 */
public final class LoginSessionRegistry {

    private LoginSessionRegistry() {
    }

    public record SessionUser(Long userId, String username, String role, String realName) {
    }
}
