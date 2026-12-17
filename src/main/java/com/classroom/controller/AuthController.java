package com.classroom.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.classroom.common.Result;
import com.classroom.entity.LoginLog;
import com.classroom.entity.User;
import com.classroom.mapper.LoginLogMapper;
import com.classroom.mapper.UserMapper;
import com.classroom.session.LoginSessionRegistry;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;


@RestController
@RequestMapping("/api/auth")
public class AuthController {

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private LoginLogMapper loginLogMapper;

    @Autowired
    private LoginSessionRegistry sessionRegistry;


    @PostMapping("/login")
    public Result login(@RequestBody User user, HttpServletRequest request) {
        String username = user.getUsername() == null ? "" : user.getUsername().trim();
        String password = user.getPassword() == null ? "" : user.getPassword();

        if (username.isEmpty() || password.isEmpty()) {
            return Result.error("账号和密码不能为空");
        }

        // 去数据库里查：账号 + 密码都对上才算登录成功
        QueryWrapper<User> wrapper = new QueryWrapper<>();
        wrapper.eq("username", username);
        wrapper.eq("password", password);
        User dbUser = userMapper.selectOne(wrapper);

        if (dbUser == null) {
            saveLoginLog(null, username, 0, request);
            return Result.error("账号或密码错误");
        }
        if (dbUser.getStatus() != null && dbUser.getStatus() == 0) {
            saveLoginLog(dbUser.getId(), username, 0, request);
            return Result.error("账号已被禁用，请联系老师");
        }

        // 生成 Token：一串随机字符，登记到会话注册表，前端存到 localStorage
        String token = UUID.randomUUID().toString().replace("-", "");
        sessionRegistry.login(token, dbUser);
        saveLoginLog(dbUser.getId(), username, 1, request);

        Map<String, Object> data = new HashMap<>();
        data.put("token", token);
        data.put("id", dbUser.getId());
        data.put("username", dbUser.getUsername());
        data.put("role", dbUser.getRole());
        data.put("realName", dbUser.getRealName());

        return Result.ok("登录成功", data);
    }

    /** 退出登录：把 token 从会话注册表移除 */
    @PostMapping("/logout")
    public Result logout(HttpServletRequest request) {
        sessionRegistry.remove(request.getHeader("token"));
        return Result.ok("已退出", null);
    }

    private void saveLoginLog(Long userId, String username, int success, HttpServletRequest request) {
        try {
            LoginLog log = new LoginLog();
            log.setUserId(userId);
            log.setUsername(username);
            log.setSuccess(success);
            log.setIp(request.getRemoteAddr());
            log.setLoginTime(LocalDateTime.now());
            loginLogMapper.insert(log);
        } catch (Exception ignored) {
            // 日志写失败不影响登录主流程
        }
    }


    @PostMapping("/register")
    public Result register(@RequestBody User user) {
        String username = user.getUsername() == null ? "" : user.getUsername().trim();
        String password = user.getPassword() == null ? "" : user.getPassword();

        if (username.isEmpty() || password.isEmpty()) {
            return Result.error("账号和密码不能为空");
        }
        if (password.length() < 6 || password.length() > 20) {
            return Result.error("密码长度要在 6 到 20 位之间");
        }
        if (username.length() > 50) {
            return Result.error("账号太长，最多 50 个字符");
        }
        QueryWrapper<User> wrapper = new QueryWrapper<>();
        wrapper.eq("username", username);
        Long count = userMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            return Result.error("用户名已存在，换一个吧");
        }

        String role = user.getRole() == null ? "" : user.getRole().trim();
        if (role.isEmpty()) {
            role = "student";
        }
        if (!"teacher".equals(role) && !"student".equals(role)) {
            return Result.error("角色只能是 teacher 或 student");
        }

        String realName = user.getRealName() == null ? "" : user.getRealName().trim();
        if (realName.isEmpty()) {
            realName = username;
        }

        User newUser = new User();
        newUser.setUsername(username);
        newUser.setPassword(password);
        newUser.setRole(role);
        newUser.setRealName(realName);
        userMapper.insert(newUser);

        return Result.ok("注册成功", null);
    }

    /**
     * 个人中心：查看自己的资料。
     * GET /api/auth/profile?userId=1
     */
    @GetMapping("/profile")
    public Result profile(@RequestParam(required = false) Long userId) {
        if (userId == null || userId <= 0) {
            return Result.error("用户 id 不正确");
        }

        User dbUser = userMapper.selectById(userId);
        if (dbUser == null) {
            return Result.error("用户不存在");
        }

        Map<String, Object> data = new HashMap<>();
        data.put("id", dbUser.getId());
        data.put("username", dbUser.getUsername());
        data.put("realName", dbUser.getRealName());
        data.put("role", dbUser.getRole());
        return Result.ok(data);
    }

    /** 个人中心修改密码的请求体 */
    public record PasswordRequest(Long userId, String oldPassword, String newPassword) {
    }

    /**
     * 个人中心：修改密码。
     * PUT /api/auth/password
     */
    @PutMapping("/password")
    public Result changePassword(@RequestBody(required = false) PasswordRequest req) {
        if (req == null || req.userId() == null || req.userId() <= 0) {
            return Result.error("用户 id 不正确");
        }

        String oldPassword = req.oldPassword() == null ? "" : req.oldPassword();
        String newPassword = req.newPassword() == null ? "" : req.newPassword();
        if (oldPassword.isEmpty() || newPassword.isEmpty()) {
            return Result.error("原密码和新密码都不能为空");
        }
        if (newPassword.length() < 6 || newPassword.length() > 20) {
            return Result.error("新密码长度要在 6 到 20 位之间");
        }
        if (newPassword.equals(oldPassword)) {
            return Result.error("新密码不能和原密码一样");
        }

        User dbUser = userMapper.selectById(req.userId());
        if (dbUser == null) {
            return Result.error("用户不存在");
        }
        if (!oldPassword.equals(dbUser.getPassword())) {
            return Result.error("原密码不正确");
        }

        User update = new User();
        update.setId(dbUser.getId());
        update.setPassword(newPassword);
        userMapper.updateById(update);
        return Result.ok("密码修改成功", null);
    }
}
