package com.classroom.controller;

import com.classroom.common.Result;
import com.classroom.dto.LoginRequest;
import com.classroom.dto.PasswordRequest;
import com.classroom.dto.RegisterRequest;
import com.classroom.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "认证管理", description = "登录、退出、注册、个人资料与密码")
@RestController
@RequestMapping("/api/auth")
@PreAuthorize("permitAll()")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @Operation(summary = "用户登录")
    @PreAuthorize("permitAll()")
    @PostMapping("/login")
    public Result login(@Valid @RequestBody LoginRequest body, HttpServletRequest request) {
        return authService.login(body, request.getRemoteAddr(), request.getHeader("User-Agent"));
    }

    @Operation(summary = "退出登录")
    @PreAuthorize("permitAll()")
    @PostMapping("/logout")
    public Result logout(HttpServletRequest request) {
        authService.logout(request.getHeader("token"));
        return Result.ok("已退出", null);
    }

    @Operation(summary = "用户注册")
    @PreAuthorize("permitAll()")
    @PostMapping("/register")
    public Result register(@Valid @RequestBody RegisterRequest body) {
        return authService.register(body);
    }

    @Operation(summary = "查看个人资料")
    @PreAuthorize("permitAll()")
    @GetMapping("/profile")
    public Result profile(@RequestParam(required = false) Long userId) {
        return authService.profile(userId);
    }

    @Operation(summary = "修改个人密码")
    @PreAuthorize("permitAll()")
    @PutMapping("/password")
    public Result changePassword(@RequestBody(required = false) PasswordRequest req) {
        return authService.changePassword(req);
    }
}
