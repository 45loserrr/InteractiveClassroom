package com.classroom.dto;

import jakarta.validation.constraints.NotBlank;

public record RegisterRequest(
        @NotBlank(message = "账号和密码不能为空") String username,
        @NotBlank(message = "账号和密码不能为空") String password,
        String role,
        String realName) {
}
