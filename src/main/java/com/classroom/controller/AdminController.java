package com.classroom.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.classroom.common.AuthUtil;
import com.classroom.common.Result;
import com.classroom.entity.LoginLog;
import com.classroom.entity.Menu;
import com.classroom.entity.User;
import com.classroom.mapper.LoginLogMapper;
import com.classroom.mapper.MenuMapper;
import com.classroom.mapper.UserMapper;
import com.classroom.session.LoginSessionRegistry;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;

@RestController
@RequestMapping("/api/admin")
@Tag(name = "系统管理", description = "用户、登录日志、在线状态与菜单管理")
@PreAuthorize("hasAnyRole('teacher','admin')")
public class AdminController {

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private LoginLogMapper loginLogMapper;

    @Autowired
    private MenuMapper menuMapper;

    @Autowired
    private LoginSessionRegistry sessionRegistry;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // ---------------- 用户管理 ----------------

    @Operation(summary = "查询用户列表")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/users")
    public Result users(@RequestParam(required = false) String keyword,
                        @RequestParam(required = false) String role,
                        @RequestParam(required = false) Integer status,
                        HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }

        QueryWrapper<User> wrapper = new QueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(w -> w.like("username", keyword.trim()).or().like("real_name", keyword.trim()));
        }
        if (role != null && !role.isBlank()) {
            wrapper.eq("role", role.trim());
        }
        if (status != null) {
            wrapper.eq("status", status);
        }
        wrapper.orderByAsc("id");

        List<Map<String, Object>> data = new ArrayList<>();
        for (User u : userMapper.selectList(wrapper)) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", u.getId());
            item.put("username", u.getUsername());
            item.put("realName", u.getRealName());
            item.put("role", u.getRole());
            item.put("status", u.getStatus() == null ? 1 : u.getStatus());
            data.add(item);
        }
        return Result.ok(data);
    }

    @Operation(summary = "新增用户")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PostMapping("/users")
    public Result addUser(@RequestBody User body, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }

        String username = body.getUsername() == null ? "" : body.getUsername().trim();
        String password = body.getPassword() == null ? "" : body.getPassword();
        String role = body.getRole() == null ? "student" : body.getRole().trim();
        if (username.isEmpty() || password.isEmpty()) {
            return Result.error("账号和密码不能为空");
        }
        if (password.length() < 6 || password.length() > 20) {
            return Result.error("密码长度要在 6 到 20 位之间");
        }
        if (!"teacher".equals(role) && !"student".equals(role)) {
            return Result.error("角色只能是 teacher 或 student");
        }
        Long exists = userMapper.selectCount(new QueryWrapper<User>().eq("username", username));
        if (exists != null && exists > 0) {
            return Result.error("用户名已存在");
        }

        User u = new User();
        u.setUsername(username);
        u.setPassword(password);
        u.setRole(role);
        u.setRealName(body.getRealName() == null || body.getRealName().isBlank() ? username : body.getRealName().trim());
        u.setStatus(1);
        userMapper.insert(u);
        return Result.ok("添加成功", u.getId());
    }

    @Operation(summary = "修改用户信息")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PutMapping("/users/{id}")
    public Result updateUser(@PathVariable Long id, @RequestBody User body, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        User u = userMapper.selectById(id);
        if (u == null) {
            return Result.error("用户不存在");
        }
        String role = body.getRole() == null ? u.getRole() : body.getRole().trim();
        if (!"teacher".equals(role) && !"student".equals(role)) {
            return Result.error("角色只能是 teacher 或 student");
        }
        int status = body.getStatus() == null ? u.getStatus() : body.getStatus();
        LoginSessionRegistry.SessionUser me = AuthUtil.user(request);
        if (me != null && me.userId().equals(id)
                && (!role.equals(u.getRole()) || status == 0)) {
            return Result.error("不能修改自己的角色或禁用自己");
        }
        if ("teacher".equals(u.getRole()) && (!"teacher".equals(role) || status == 0)) {
            Long others = userMapper.selectCount(new QueryWrapper<User>()
                    .eq("role", "teacher").eq("status", 1).ne("id", id));
            if (others == null || others == 0) {
                return Result.error("至少要保留一个正常老师账号");
            }
        }
        u.setRealName(body.getRealName() == null || body.getRealName().isBlank() ? u.getRealName() : body.getRealName().trim());
        u.setRole(role);
        u.setStatus(status);
        userMapper.updateById(u);
        if (u.getStatus() != null && u.getStatus() == 0) {
            sessionRegistry.removeByUserId(id);
        }
        return Result.ok("保存成功", null);
    }

    @Operation(summary = "重置用户密码")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PutMapping("/users/{id}/password")
    public Result resetPassword(@PathVariable Long id, @RequestBody User body, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        User u = userMapper.selectById(id);
        if (u == null) {
            return Result.error("用户不存在");
        }
        String password = body.getPassword() == null ? "" : body.getPassword();
        if (password.length() < 6 || password.length() > 20) {
            return Result.error("密码长度要在 6 到 20 位之间");
        }
        User update = new User();
        update.setId(id);
        update.setPassword(password);
        userMapper.updateById(update);
        return Result.ok("密码已重置", null);
    }

    @Operation(summary = "删除用户")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @DeleteMapping("/users/{id}")
    public Result deleteUser(@PathVariable Long id, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        LoginSessionRegistry.SessionUser me = AuthUtil.user(request);
        if (me != null && me.userId().equals(id)) {
            return Result.error("不能删除自己");
        }
        Long linked = jdbcTemplate.queryForObject(
                "select (select count(*) from checkin where student_id = ?) " +
                "+ (select count(*) from answer where student_id = ?) " +
                "+ (select count(*) from classroom_member where user_id = ?) " +
                "+ (select count(*) from homework_submit where student_id = ?) " +
                "+ (select count(*) from classroom where teacher_id = ?)",
                Long.class, id, id, id, id, id);
        if (linked != null && linked > 0) {
            return Result.error("该用户已有课堂/签到/答题/名单/作业数据，请改为禁用");
        }
        User target = userMapper.selectById(id);
        if (target != null && "teacher".equals(target.getRole())) {
            Long others = userMapper.selectCount(new QueryWrapper<User>()
                    .eq("role", "teacher").eq("status", 1).ne("id", id));
            if (others == null || others == 0) {
                return Result.error("至少要保留一个正常老师账号");
            }
        }
        userMapper.deleteById(id);
        sessionRegistry.removeByUserId(id);
        return Result.ok("已删除", null);
    }

    @Operation(summary = "查询登录日志")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/logs")
    public Result logs(@RequestParam(required = false) String keyword, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        QueryWrapper<LoginLog> wrapper = new QueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.like("username", keyword.trim());
        }
        wrapper.orderByDesc("id").last("LIMIT 200");
        return Result.ok(loginLogMapper.selectList(wrapper));
    }

    @Operation(summary = "查看在线用户")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/online")
    public Result online(HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        return Result.ok(sessionRegistry.onlineData());
    }

    @Operation(summary = "查看系统统计")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/stats")
    public Result stats(HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        long userCount = count(userMapper.selectCount(null));
        long teacherCount = count(userMapper.selectCount(new QueryWrapper<User>().eq("role", "teacher")));
        long studentCount = count(userMapper.selectCount(new QueryWrapper<User>().eq("role", "student")));

        LocalDateTime todayStart = LocalDate.now().atStartOfDay();
        long todayLogin = count(loginLogMapper.selectCount(new QueryWrapper<LoginLog>()
                .eq("success", 1).ge("login_time", todayStart)));
        long todayFail = count(loginLogMapper.selectCount(new QueryWrapper<LoginLog>()
                .eq("success", 0).ge("login_time", todayStart)));

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("userCount", userCount);
        data.put("teacherCount", teacherCount);
        data.put("studentCount", studentCount);
        data.put("onlineCount", sessionRegistry.onlineCount());
        data.put("todayLogin", todayLogin);
        data.put("todayFail", todayFail);
        return Result.ok(data);
    }

    // ---------------- 菜单管理 ----------------

    @Operation(summary = "查询菜单列表")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/menus")
    public Result menus(HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        QueryWrapper<Menu> wrapper = new QueryWrapper<>();
        wrapper.orderByAsc("role", "sort", "id");
        return Result.ok(menuMapper.selectList(wrapper));
    }

    @Operation(summary = "新增菜单")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PostMapping("/menus")
    public Result addMenu(@RequestBody Menu body, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        String role = body.getRole() == null ? "all" : body.getRole().trim();
        if (!"all".equals(role) && !"teacher".equals(role) && !"student".equals(role)) {
            return Result.error("角色只能是 all/teacher/student");
        }
        Menu m = new Menu();
        m.setName(body.getName());
        m.setPath(body.getPath());
        m.setRole(role);
        m.setSort(body.getSort() == null ? 0 : body.getSort());
        m.setVisible(body.getVisible() == null ? 1 : body.getVisible());
        menuMapper.insert(m);
        return Result.ok("添加成功", m.getId());
    }

    @Operation(summary = "修改菜单")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PutMapping("/menus/{id}")
    public Result updateMenu(@PathVariable Long id, @RequestBody Menu body, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        Menu m = menuMapper.selectById(id);
        if (m == null) {
            return Result.error("菜单不存在");
        }
        String role = body.getRole() == null ? m.getRole() : body.getRole().trim();
        if (!"all".equals(role) && !"teacher".equals(role) && !"student".equals(role)) {
            return Result.error("角色只能是 all/teacher/student");
        }
        m.setName(body.getName() == null || body.getName().isBlank() ? m.getName() : body.getName().trim());
        m.setPath(body.getPath() == null || body.getPath().isBlank() ? m.getPath() : body.getPath().trim());
        m.setRole(role);
        m.setSort(body.getSort() == null ? m.getSort() : body.getSort());
        m.setVisible(body.getVisible() == null ? m.getVisible() : body.getVisible());
        menuMapper.updateById(m);
        return Result.ok("保存成功", null);
    }

    @Operation(summary = "删除菜单")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @DeleteMapping("/menus/{id}")
    public Result deleteMenu(@PathVariable Long id, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        menuMapper.deleteById(id);
        return Result.ok("已删除", null);
    }

    private long count(Long value) {
        return value == null ? 0 : value;
    }
}
