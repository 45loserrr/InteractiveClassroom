package com.classroom.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.classroom.common.Result;
import com.classroom.dto.LoginRequest;
import com.classroom.dto.PasswordRequest;
import com.classroom.dto.RegisterRequest;
import com.classroom.entity.LoginLog;
import com.classroom.entity.User;
import com.classroom.mapper.LoginLogMapper;
import com.classroom.mapper.UserMapper;
import com.classroom.session.LoginSessionRegistry;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Service
@Validated
public class AuthService {

    private final UserMapper userMapper;
    private final LoginLogMapper loginLogMapper;
    private final LoginSessionRegistry sessionRegistry;

    public AuthService(UserMapper userMapper, LoginLogMapper loginLogMapper, LoginSessionRegistry sessionRegistry) {
        this.userMapper = userMapper;
        this.loginLogMapper = loginLogMapper;
        this.sessionRegistry = sessionRegistry;
    }

    public Result login(LoginRequest req, String remoteAddr) {
        return login(req, remoteAddr, null);
    }

    public Result login(LoginRequest req, String remoteAddr, String userAgent) {
        String username = req.username() == null ? "" : req.username().trim();
        String password = req.password() == null ? "" : req.password();

        if (username.isEmpty() || password.isEmpty()) {
            return Result.error("账号和密码不能为空");
        }

        String ip = LoginSecuritySupport.normalizeIp(remoteAddr);
        String device = LoginSecuritySupport.describeDevice(userAgent);
        String location = LoginSecuritySupport.locate(ip);

        QueryWrapper<User> wrapper = new QueryWrapper<>();
        wrapper.eq("username", username);
        wrapper.eq("password", password);
        User dbUser = userMapper.selectOne(wrapper);

        if (dbUser == null) {
            saveLoginLog(null, username, 0, ip, device, location);
            return Result.error("账号或密码错误");
        }
        if (dbUser.getStatus() != null && dbUser.getStatus() == 0) {
            saveLoginLog(dbUser.getId(), username, 0, ip, device, location);
            return Result.error("账号已被禁用，请联系老师");
        }
        LocalDateTime now = LocalDateTime.now();
        if (dbUser.getAccountExpireTime() != null && !now.isBefore(dbUser.getAccountExpireTime())) {
            saveLoginLog(dbUser.getId(), username, 0, ip, device, location);
            return Result.error("账号已过期，请联系老师");
        }
        if (!LoginSecuritySupport.allows(dbUser.getLoginWhitelist(), ip)) {
            saveLoginLog(dbUser.getId(), username, 0, ip, device, location);
            return Result.error("当前网络不在登录白名单内");
        }

        String token = UUID.randomUUID().toString().replace("-", "");
        User update = new User();
        update.setId(dbUser.getId());
        update.setLastLoginTime(now);
        update.setLastLoginIp(ip.isEmpty() ? null : ip);
        userMapper.updateById(update);
        sessionRegistry.login(token, dbUser);
        saveLoginLog(dbUser.getId(), username, 1, ip, device, location);

        Map<String, Object> data = new HashMap<>();
        data.put("token", token);
        data.put("id", dbUser.getId());
        data.put("username", dbUser.getUsername());
        data.put("role", dbUser.getRole());
        data.put("realName", dbUser.getRealName());

        return Result.ok("登录成功", data);
    }

    public void logout(String token) {
        sessionRegistry.remove(token);
    }

    public Result register(RegisterRequest req) {
        String username = req.username() == null ? "" : req.username().trim();
        String password = req.password() == null ? "" : req.password();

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

        String role = req.role() == null ? "" : req.role().trim();
        if (role.isEmpty()) {
            role = "student";
        }
        if (!"teacher".equals(role) && !"student".equals(role)) {
            return Result.error("角色只能是 teacher 或 student");
        }

        String realName = req.realName() == null ? "" : req.realName().trim();
        if (realName.isEmpty()) {
            realName = username;
        }

        LocalDateTime now = LocalDateTime.now();
        User newUser = new User();
        newUser.setUsername(username);
        newUser.setPassword(password);
        newUser.setRole(role);
        newUser.setRealName(realName);
        newUser.setStatus(1);
        newUser.setCreateTime(now);
        newUser.setPwdUpdateTime(now);
        userMapper.insert(newUser);

        return Result.ok("注册成功", null);
    }

    public Result profile(Long userId) {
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

    public Result changePassword(PasswordRequest req) {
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
        update.setPwdUpdateTime(LocalDateTime.now());
        userMapper.updateById(update);
        return Result.ok("密码修改成功", null);
    }

    private void saveLoginLog(Long userId, String username, int success, String ip, String device, String location) {
        try {
            LoginLog log = new LoginLog();
            log.setUserId(userId);
            log.setUsername(username);
            log.setSuccess(success);
            log.setIp(ip == null || ip.isBlank() ? null : ip);
            log.setDevice(device);
            log.setLocation(location);
            log.setLoginTime(LocalDateTime.now());
            loginLogMapper.insert(log);
        } catch (Exception ignored) {
        }
    }
}
