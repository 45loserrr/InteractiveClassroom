package com.classroom.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.classroom.common.AuthUtil;
import com.classroom.common.Result;
import com.classroom.entity.LoginLog;
import com.classroom.entity.Menu;
import com.classroom.entity.User;
import com.classroom.mapper.LoginLogMapper;
import com.classroom.mapper.MenuMapper;
import com.classroom.mapper.UserMapper;
import com.classroom.service.LoginSecuritySupport;
import com.classroom.session.LoginSessionRegistry;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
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
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/admin")
@Tag(name = "系统管理", description = "用户、登录日志、在线状态与菜单权限管理")
@PreAuthorize("hasRole('teacher')")
public class AdminController {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final Map<String, String> SORT_COLUMNS = Map.ofEntries(
            Map.entry("id", "id"),
            Map.entry("username", "username"),
            Map.entry("create", "create_time"),
            Map.entry("createtime", "create_time"),
            Map.entry("recentlogin", "last_login_time"),
            Map.entry("lastlogin", "last_login_time"),
            Map.entry("lastlogintime", "last_login_time"),
            Map.entry("status", "status")
    );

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

    @Operation(summary = "查询用户列表")
    @PreAuthorize("hasRole('teacher')")
    @GetMapping("/users")
    public Result users(@RequestParam(required = false) String keyword,
                        @RequestParam(required = false) String role,
                        @RequestParam(required = false) Integer status,
                        @RequestParam(required = false) String sort,
                        @RequestParam(required = false) String order,
                        HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }

        QueryWrapper<User> wrapper = new QueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like("username", kw).or().like("real_name", kw).or().like("phone", kw));
        }
        if (role != null && !role.isBlank()) {
            wrapper.eq("role", role.trim());
        }
        if (status != null) {
            wrapper.eq("status", status);
        }
        String key = sort == null ? "" : sort.trim().toLowerCase(Locale.ROOT);
        String column = SORT_COLUMNS.get(key);
        if (column == null) {
            wrapper.orderByAsc("id");
        } else {
            boolean descending = column.endsWith("_time");
            if ("desc".equalsIgnoreCase(order == null ? "" : order.trim())) {
                descending = true;
            } else if ("asc".equalsIgnoreCase(order == null ? "" : order.trim())) {
                descending = false;
            }
            if (descending) {
                wrapper.orderByDesc(column);
            } else {
                wrapper.orderByAsc(column);
            }
            if (!"id".equals(column)) {
                wrapper.orderByAsc("id");
            }
        }

        List<Map<String, Object>> data = new ArrayList<>();
        for (User u : userMapper.selectList(wrapper)) {
            data.add(userView(u));
        }
        return Result.ok(data);
    }

    @Operation(summary = "查看用户详情")
    @PreAuthorize("hasRole('teacher')")
    @GetMapping("/users/{id}")
    public Result userDetail(@PathVariable Long id, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        User u = userMapper.selectById(id);
        if (u == null) {
            return Result.error("用户不存在");
        }
        Map<String, Object> data = userView(u);
        boolean online = false;
        for (Map<String, Object> row : sessionRegistry.onlineData()) {
            Object value = row.get("userId");
            if (value instanceof Number number && number.longValue() == id.longValue()) {
                online = true;
                break;
            }
        }
        data.put("online", online);
        QueryWrapper<Menu> menuWrapper = new QueryWrapper<>();
        menuWrapper.and(w -> w.eq("role", u.getRole()).or().eq("role", "all"));
        menuWrapper.orderByAsc("sort", "id");
        List<Map<String, Object>> roleMenus = new ArrayList<>();
        for (Menu menu : menuMapper.selectList(menuWrapper)) {
            roleMenus.add(menuView(menu));
        }
        data.put("menus", roleMenus);
        QueryWrapper<LoginLog> logWrapper = new QueryWrapper<>();
        logWrapper.and(w -> w.eq("user_id", id).or().isNull("user_id").eq("username", u.getUsername()));
        logWrapper.orderByDesc("login_time").orderByDesc("id").last("LIMIT 20");
        data.put("recentLogs", loginLogMapper.selectList(logWrapper));
        data.put("loginCount", count(loginLogMapper.selectCount(new QueryWrapper<LoginLog>()
                .eq("user_id", id).eq("success", 1))));
        data.put("failCount", count(loginLogMapper.selectCount(new QueryWrapper<LoginLog>()
                .eq("username", u.getUsername()).eq("success", 0))));
        return Result.ok(data);
    }

    @Operation(summary = "新增用户")
    @PreAuthorize("hasRole('teacher')")
    @PostMapping("/users")
    public Result addUser(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }

        String username = text(body, "username");
        String password = raw(body, "password");
        String role = text(body, "role");
        if (role.isEmpty()) {
            role = "student";
        }
        if (username.isEmpty() || password.isEmpty()) {
            return Result.error("账号和密码不能为空");
        }
        if (username.length() > 50) {
            return Result.error("账号太长，最多 50 个字符");
        }
        if (password.length() < 6 || password.length() > 20) {
            return Result.error("密码长度要在 6 到 20 位之间");
        }
        if (!"teacher".equals(role) && !"student".equals(role)) {
            return Result.error("角色只能是 teacher 或 student");
        }
        String realName = text(body, "realName");
        if (realName.isEmpty()) {
            realName = username;
        }
        if (realName.length() > 50) {
            return Result.error("姓名不能超过 50 个字符");
        }
        String phone = text(body, "phone");
        if (phone.isEmpty()) {
            phone = null;
        }
        if (phone != null && phone.length() > 30) {
            return Result.error("手机号不能超过 30 个字符");
        }
        String whitelistRaw = raw(body, "loginWhitelist");
        String whitelistError = LoginSecuritySupport.whitelistError(whitelistRaw);
        if (whitelistError != null) {
            return Result.error(whitelistError);
        }
        String whitelist = LoginSecuritySupport.normalizeWhitelist(whitelistRaw);
        String expireRaw = text(body, "accountExpireTime");
        LocalDateTime accountExpireTime = null;
        if (!expireRaw.isEmpty()) {
            accountExpireTime = parseDateTime(expireRaw, false);
            if (accountExpireTime == null) {
                return Result.error("账号有效期格式不正确");
            }
        }
        Integer status = 1;
        if (body.get("status") != null && !text(body, "status").isEmpty()) {
            status = toInt(body.get("status"));
            if (status == null || (status != 0 && status != 1)) {
                return Result.error("状态只能是 0 或 1");
            }
        }
        Long exists = userMapper.selectCount(new QueryWrapper<User>().eq("username", username));
        if (exists != null && exists > 0) {
            return Result.error("用户名已存在");
        }

        LocalDateTime now = LocalDateTime.now();
        User u = new User();
        u.setUsername(username);
        u.setPassword(password);
        u.setRole(role);
        u.setRealName(realName);
        u.setStatus(status);
        u.setPhone(phone);
        u.setCreateTime(now);
        u.setPwdUpdateTime(now);
        u.setAccountExpireTime(accountExpireTime);
        u.setLoginWhitelist(whitelist);
        userMapper.insert(u);
        return Result.ok("添加成功", u.getId());
    }

    @Operation(summary = "修改用户信息")
    @PreAuthorize("hasRole('teacher')")
    @PutMapping("/users/{id}")
    public Result updateUser(@PathVariable Long id, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        User u = userMapper.selectById(id);
        if (u == null) {
            return Result.error("用户不存在");
        }
        String oldRole = u.getRole();
        String role = oldRole;
        if (body.get("role") != null) {
            role = text(body, "role");
            if (!"teacher".equals(role) && !"student".equals(role)) {
                return Result.error("角色只能是 teacher 或 student");
            }
        }
        int status = u.getStatus() == null ? 1 : u.getStatus();
        if (body.get("status") != null && !text(body, "status").isEmpty()) {
            Integer parsedStatus = toInt(body.get("status"));
            if (parsedStatus == null || (parsedStatus != 0 && parsedStatus != 1)) {
                return Result.error("状态只能是 0 或 1");
            }
            status = parsedStatus;
        }
        LoginSessionRegistry.SessionUser me = AuthUtil.user(request);
        if (me != null && me.userId().equals(id)
                && (!role.equals(oldRole) || status == 0)) {
            return Result.error("不能修改自己的角色或禁用自己");
        }
        if ("teacher".equals(oldRole) && (!"teacher".equals(role) || status == 0)) {
            Long others = userMapper.selectCount(new QueryWrapper<User>()
                    .eq("role", "teacher").eq("status", 1).ne("id", id));
            if (others == null || others == 0) {
                return Result.error("至少要保留一个正常老师账号");
            }
        }
        String realName = u.getRealName();
        if (body.containsKey("realName")) {
            String value = text(body, "realName");
            if (!value.isEmpty()) {
                if (value.length() > 50) {
                    return Result.error("姓名不能超过 50 个字符");
                }
                realName = value;
            }
        }
        String phone = u.getPhone();
        if (body.containsKey("phone")) {
            String value = text(body, "phone");
            if (value.length() > 30) {
                return Result.error("手机号不能超过 30 个字符");
            }
            phone = value.isEmpty() ? null : value;
        }
        LocalDateTime accountExpireTime = u.getAccountExpireTime();
        if (body.containsKey("accountExpireTime")) {
            String value = text(body, "accountExpireTime");
            if (value.isEmpty()) {
                accountExpireTime = null;
            } else {
                accountExpireTime = parseDateTime(value, false);
                if (accountExpireTime == null) {
                    return Result.error("账号有效期格式不正确");
                }
            }
        }
        String whitelist = u.getLoginWhitelist();
        if (body.containsKey("loginWhitelist")) {
            String value = raw(body, "loginWhitelist");
            String whitelistError = LoginSecuritySupport.whitelistError(value);
            if (whitelistError != null) {
                return Result.error(whitelistError);
            }
            whitelist = LoginSecuritySupport.normalizeWhitelist(value);
        }

        UpdateWrapper<User> wrapper = new UpdateWrapper<>();
        wrapper.eq("id", id)
                .set("real_name", realName)
                .set("role", role)
                .set("status", status)
                .set("phone", phone)
                .set("account_expire_time", accountExpireTime)
                .set("login_whitelist", whitelist);
        userMapper.update(null, wrapper);
        if (status == 0 || !role.equals(oldRole)) {
            sessionRegistry.removeByUserId(id);
        }
        return Result.ok("保存成功", null);
    }

    @Operation(summary = "重置用户密码")
    @PreAuthorize("hasRole('teacher')")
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
        update.setPwdUpdateTime(LocalDateTime.now());
        userMapper.updateById(update);
        return Result.ok("密码已重置", null);
    }

    @Operation(summary = "删除用户")
    @PreAuthorize("hasRole('teacher')")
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

    @Operation(summary = "批量导入用户")
    @PreAuthorize("hasRole('teacher')")
    @PostMapping("/users/import")
    @Transactional
    public Result importUsers(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        String csv = raw(body, "csvText");
        if (csv.startsWith("\uFEFF")) {
            csv = csv.substring(1);
        }
        if (csv.isBlank()) {
            return Result.error("请粘贴或上传 CSV 内容");
        }
        char delimiter = csv.indexOf('\t') >= 0 && csv.indexOf(',') < 0 ? '\t' : ',';
        List<List<String>> rows = parseCsv(csv, delimiter);
        if (rows.isEmpty()) {
            return Result.error("CSV 内容为空");
        }
        Map<String, Integer> columns = new HashMap<>();
        List<String> header = rows.get(0);
        for (int i = 0; i < header.size(); i++) {
            String key = header.get(i).replace("\uFEFF", "").trim().toLowerCase(Locale.ROOT).replace(" ", "");
            switch (key) {
                case "username", "账号", "用户名", "登录账号" -> columns.putIfAbsent("username", i);
                case "password", "密码", "初始密码" -> columns.putIfAbsent("password", i);
                case "realname", "real_name", "姓名", "真实姓名" -> columns.putIfAbsent("realname", i);
                case "role", "角色" -> columns.putIfAbsent("role", i);
                case "phone", "手机号", "手机", "电话" -> columns.putIfAbsent("phone", i);
                default -> {
                }
            }
        }
        if (!columns.containsKey("username") || !columns.containsKey("password")) {
            return Result.error("CSV 表头需包含 username 和 password（可选 realName、role、phone）");
        }
        int total = 0;
        for (int r = 1; r < rows.size(); r++) {
            if (!isBlankRow(rows.get(r))) {
                total++;
            }
        }
        if (total == 0) {
            return Result.error("CSV 中没有可导入的数据行");
        }
        if (total > 1000) {
            return Result.error("单次最多导入 1000 行，请拆分 CSV 后重试");
        }

        Set<String> existing = new HashSet<>();
        for (User user : userMapper.selectList(new QueryWrapper<User>().select("username"))) {
            if (user.getUsername() != null) {
                existing.add(user.getUsername().toLowerCase(Locale.ROOT));
            }
        }

        int success = 0;
        int skipped = 0;
        int failed = 0;
        List<Map<String, Object>> failures = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();
        for (int r = 1; r < rows.size(); r++) {
            List<String> cells = rows.get(r);
            if (isBlankRow(cells)) {
                continue;
            }
            int rowNo = r + 1;
            String username = cell(cells, columns, "username");
            String password = cell(cells, columns, "password");
            String realName = cell(cells, columns, "realname");
            String role = cell(cells, columns, "role");
            String phone = cell(cells, columns, "phone");
            if (role.isEmpty()) {
                role = "student";
            }

            String errorField = null;
            String errorMessage = null;
            if (username.isEmpty()) {
                errorField = "username";
                errorMessage = "账号不能为空";
            } else if (username.length() > 50) {
                errorField = "username";
                errorMessage = "账号不能超过 50 个字符";
            }
            if (errorMessage == null && existing.contains(username.toLowerCase(Locale.ROOT))) {
                skipped++;
                continue;
            }
            if (errorMessage == null && (password.length() < 6 || password.length() > 20)) {
                errorField = "password";
                errorMessage = "密码长度要在 6 到 20 位之间";
            }
            if (errorMessage == null && realName.isEmpty()) {
                realName = username;
            }
            if (errorMessage == null && realName.length() > 50) {
                errorField = "realName";
                errorMessage = "姓名不能超过 50 个字符";
            }
            if (errorMessage == null && !"teacher".equals(role) && !"student".equals(role)) {
                errorField = "role";
                errorMessage = "角色只能是 teacher 或 student";
            }
            if (errorMessage == null && phone.length() > 30) {
                errorField = "phone";
                errorMessage = "手机号不能超过 30 个字符";
            }
            if (errorMessage != null) {
                failed++;
                addFailure(failures, rowNo, username, errorField, errorMessage);
                continue;
            }

            User u = new User();
            u.setUsername(username);
            u.setPassword(password);
            u.setRealName(realName);
            u.setRole(role);
            u.setStatus(1);
            u.setPhone(phone.isEmpty() ? null : phone);
            u.setCreateTime(now);
            u.setPwdUpdateTime(now);
            userMapper.insert(u);
            existing.add(username.toLowerCase(Locale.ROOT));
            success++;
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", total);
        data.put("success", success);
        data.put("skipped", skipped);
        data.put("failed", failed);
        data.put("failures", failures);
        return Result.ok("导入完成：成功 " + success + " 条，跳过 " + skipped + " 条，失败 " + failed + " 条", data);
    }

    @Operation(summary = "查询登录日志")
    @PreAuthorize("hasRole('teacher')")
    @GetMapping("/logs")
    public Result logs(@RequestParam(required = false) String keyword,
                       @RequestParam(required = false) Integer success,
                       @RequestParam(required = false) String dateFrom,
                       @RequestParam(required = false) String dateTo,
                       @RequestParam(required = false) String device,
                       @RequestParam(required = false) String location,
                       HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        QueryWrapper<LoginLog> wrapper = new QueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like("username", kw).or().like("ip", kw)
                    .or().like("device", kw).or().like("location", kw));
        }
        if (success != null) {
            if (success != 0 && success != 1) {
                return Result.error("结果筛选只能是 0 或 1");
            }
            wrapper.eq("success", success);
        }
        LocalDateTime from = null;
        LocalDateTime to = null;
        if (dateFrom != null && !dateFrom.isBlank()) {
            from = parseDateTime(dateFrom.trim(), false);
            if (from == null) {
                return Result.error("开始日期格式不正确，应为 yyyy-MM-dd");
            }
        }
        if (dateTo != null && !dateTo.isBlank()) {
            to = parseDateTime(dateTo.trim(), true);
            if (to == null) {
                return Result.error("结束日期格式不正确，应为 yyyy-MM-dd");
            }
        }
        if (from != null && to != null && !from.isBefore(to)) {
            return Result.error("开始日期不能晚于结束日期");
        }
        if (from != null) {
            wrapper.ge("login_time", from);
        }
        if (to != null) {
            wrapper.lt("login_time", to);
        }
        if (device != null && !device.isBlank()) {
            wrapper.like("device", device.trim());
        }
        if (location != null && !location.isBlank()) {
            wrapper.like("location", location.trim());
        }
        wrapper.orderByDesc("login_time").orderByDesc("id").last("LIMIT 500");
        return Result.ok(loginLogMapper.selectList(wrapper));
    }

    @Operation(summary = "查看在线用户")
    @PreAuthorize("hasRole('teacher')")
    @GetMapping("/online")
    public Result online(HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        return Result.ok(sessionRegistry.onlineData());
    }

    @Operation(summary = "查看系统统计")
    @PreAuthorize("hasRole('teacher')")
    @GetMapping("/stats")
    public Result stats(HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        long userCount = count(userMapper.selectCount(null));
        long teacherCount = count(userMapper.selectCount(new QueryWrapper<User>().eq("role", "teacher")));
        long studentCount = count(userMapper.selectCount(new QueryWrapper<User>().eq("role", "student")));
        long disabledCount = count(userMapper.selectCount(new QueryWrapper<User>().eq("status", 0)));
        long expiredCount = count(userMapper.selectCount(new QueryWrapper<User>()
                .isNotNull("account_expire_time").le("account_expire_time", LocalDateTime.now())));
        long whitelistCount = count(userMapper.selectCount(new QueryWrapper<User>()
                .isNotNull("login_whitelist").ne("login_whitelist", "")));

        Map<String, Object> totalRow = jdbcTemplate.queryForMap(
                "SELECT COUNT(*) AS total, " +
                "COALESCE(SUM(CASE WHEN success = 1 THEN 1 ELSE 0 END), 0) AS success_count, " +
                "COALESCE(SUM(CASE WHEN success = 0 THEN 1 ELSE 0 END), 0) AS fail_count, " +
                "COUNT(DISTINCT CASE WHEN success = 1 THEN user_id END) AS active_accounts " +
                "FROM login_log");
        long totalAttempts = number(totalRow.get("total"));
        long totalLogin = number(totalRow.get("success_count"));
        long totalFail = number(totalRow.get("fail_count"));
        long activeAccounts = number(totalRow.get("active_accounts"));

        LocalDate today = LocalDate.now();
        LocalDateTime todayStart = today.atStartOfDay();
        Map<String, Object> todayRow = jdbcTemplate.queryForMap(
                "SELECT COALESCE(SUM(CASE WHEN success = 1 THEN 1 ELSE 0 END), 0) AS success_count, " +
                "COALESCE(SUM(CASE WHEN success = 0 THEN 1 ELSE 0 END), 0) AS fail_count, " +
                "COUNT(DISTINCT CASE WHEN success = 1 THEN user_id END) AS active_accounts " +
                "FROM login_log WHERE login_time >= ?", todayStart);
        long todayLogin = number(todayRow.get("success_count"));
        long todayFail = number(todayRow.get("fail_count"));
        long todayActive = number(todayRow.get("active_accounts"));
        long todayAttempts = todayLogin + todayFail;

        LocalDate fromDate = today.minusDays(6);
        List<Map<String, Object>> grouped = jdbcTemplate.queryForList(
                "SELECT DATE(login_time) AS day, " +
                "COALESCE(SUM(CASE WHEN success = 1 THEN 1 ELSE 0 END), 0) AS success_count, " +
                "COALESCE(SUM(CASE WHEN success = 0 THEN 1 ELSE 0 END), 0) AS fail_count " +
                "FROM login_log WHERE login_time >= ? GROUP BY DATE(login_time)", fromDate.atStartOfDay());
        Map<String, long[]> dayMap = new HashMap<>();
        for (Map<String, Object> row : grouped) {
            dayMap.put(String.valueOf(row.get("day")),
                    new long[]{number(row.get("success_count")), number(row.get("fail_count"))});
        }
        List<Map<String, Object>> trend = new ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            LocalDate day = today.minusDays(i);
            long[] values = dayMap.getOrDefault(day.toString(), new long[]{0, 0});
            Map<String, Object> point = new LinkedHashMap<>();
            point.put("date", day.toString());
            point.put("success", values[0]);
            point.put("fail", values[1]);
            point.put("total", values[0] + values[1]);
            trend.add(point);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("userCount", userCount);
        data.put("teacherCount", teacherCount);
        data.put("studentCount", studentCount);
        data.put("disabledCount", disabledCount);
        data.put("expiredCount", expiredCount);
        data.put("whitelistCount", whitelistCount);
        data.put("onlineCount", sessionRegistry.onlineCount());
        data.put("todayLogin", todayLogin);
        data.put("todayFail", todayFail);
        data.put("todayActive", todayActive);
        data.put("totalAttempts", totalAttempts);
        data.put("totalLogin", totalLogin);
        data.put("totalFail", totalFail);
        data.put("activeAccounts", activeAccounts);
        data.put("loginSuccessRate", rate(totalLogin, totalAttempts));
        data.put("loginFailRate", rate(totalFail, totalAttempts));
        data.put("todayFailRate", rate(todayFail, todayAttempts));
        data.put("trend", trend);
        return Result.ok(data);
    }

    @Operation(summary = "查看角色权限概览")
    @PreAuthorize("hasRole('teacher')")
    @GetMapping("/permissions/summary")
    public Result permissionSummary(HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        List<Menu> menus = menuMapper.selectList(new QueryWrapper<Menu>().orderByAsc("role", "sort", "id"));
        List<User> users = userMapper.selectList(null);
        LocalDateTime todayStart = LocalDate.now().atStartOfDay();
        List<Map<String, Object>> loginRows = jdbcTemplate.queryForList(
                "SELECT u.role AS role, COUNT(*) AS login_count, " +
                "COALESCE(SUM(CASE WHEN l.login_time >= ? THEN 1 ELSE 0 END), 0) AS today_login " +
                "FROM login_log l JOIN `user` u ON u.id = l.user_id " +
                "WHERE l.success = 1 GROUP BY u.role", todayStart);
        Map<String, long[]> loginStats = new HashMap<>();
        for (Map<String, Object> row : loginRows) {
            loginStats.put(String.valueOf(row.get("role")),
                    new long[]{number(row.get("login_count")), number(row.get("today_login"))});
        }

        List<Map<String, Object>> roles = new ArrayList<>();
        for (String role : new String[]{"teacher", "student"}) {
            long userCount = 0;
            long activeUserCount = 0;
            for (User user : users) {
                if (role.equals(user.getRole())) {
                    userCount++;
                    if (user.getStatus() != null && user.getStatus() == 1) {
                        activeUserCount++;
                    }
                }
            }
            long ownMenuCount = 0;
            long visibleMenuCount = 0;
            List<Map<String, Object>> effectiveMenus = new ArrayList<>();
            for (Menu menu : menus) {
                boolean own = role.equals(menu.getRole());
                boolean shared = "all".equals(menu.getRole());
                if (own) {
                    ownMenuCount++;
                }
                if (own || shared) {
                    effectiveMenus.add(menuView(menu));
                    if (menu.getVisible() != null && menu.getVisible() == 1) {
                        visibleMenuCount++;
                    }
                }
            }
            long[] stat = loginStats.getOrDefault(role, new long[]{0, 0});
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("role", role);
            item.put("label", "teacher".equals(role) ? "老师（管理员）" : "学生");
            item.put("userCount", userCount);
            item.put("activeUserCount", activeUserCount);
            item.put("ownMenuCount", ownMenuCount);
            item.put("menuCount", effectiveMenus.size());
            item.put("visibleMenuCount", visibleMenuCount);
            item.put("loginCount", stat[0]);
            item.put("todayLogin", stat[1]);
            item.put("menus", effectiveMenus);
            roles.add(item);
        }

        List<Map<String, Object>> commonMenus = new ArrayList<>();
        long commonVisible = 0;
        for (Menu menu : menus) {
            if ("all".equals(menu.getRole())) {
                commonMenus.add(menuView(menu));
                if (menu.getVisible() != null && menu.getVisible() == 1) {
                    commonVisible++;
                }
            }
        }
        Map<String, Object> common = new LinkedHashMap<>();
        common.put("role", "all");
        common.put("label", "所有角色共用");
        common.put("menuCount", commonMenus.size());
        common.put("visibleMenuCount", commonVisible);
        common.put("menus", commonMenus);

        List<Map<String, Object>> allMenus = new ArrayList<>();
        long visibleTotal = 0;
        for (Menu menu : menus) {
            allMenus.add(menuView(menu));
            if (menu.getVisible() != null && menu.getVisible() == 1) {
                visibleTotal++;
            }
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("roles", roles);
        data.put("common", common);
        data.put("totalMenuCount", menus.size());
        data.put("visibleMenuCount", visibleTotal);
        data.put("menus", allMenus);
        return Result.ok(data);
    }

    @Operation(summary = "查询菜单列表")
    @PreAuthorize("hasRole('teacher')")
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
    @PreAuthorize("hasRole('teacher')")
    @PostMapping("/menus")
    public Result addMenu(@RequestBody Menu body, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        String name = body.getName() == null ? "" : body.getName().trim();
        String path = body.getPath() == null ? "" : body.getPath().trim();
        String role = body.getRole() == null || body.getRole().isBlank() ? "all" : body.getRole().trim();
        if (name.isEmpty() || path.isEmpty()) {
            return Result.error("菜单名称和路径不能为空");
        }
        if (name.length() > 50) {
            return Result.error("菜单名称不能超过 50 个字符");
        }
        if (path.length() > 200) {
            return Result.error("菜单路径不能超过 200 个字符");
        }
        if (!"all".equals(role) && !"teacher".equals(role) && !"student".equals(role)) {
            return Result.error("角色只能是 all/teacher/student");
        }
        Integer sort = body.getSort() == null ? 0 : body.getSort();
        Integer visible = body.getVisible() == null ? 1 : body.getVisible();
        if (visible != 0 && visible != 1) {
            return Result.error("是否显示只能是 0 或 1");
        }
        if (menuExists(role, path, null)) {
            return Result.error("该角色下已存在相同路径的菜单");
        }
        Menu m = new Menu();
        m.setName(name);
        m.setPath(path);
        m.setRole(role);
        m.setSort(sort);
        m.setVisible(visible);
        menuMapper.insert(m);
        return Result.ok("添加成功", m.getId());
    }

    @Operation(summary = "修改菜单")
    @PreAuthorize("hasRole('teacher')")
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
        String name = body.getName() == null || body.getName().isBlank() ? m.getName() : body.getName().trim();
        String path = body.getPath() == null || body.getPath().isBlank() ? m.getPath() : body.getPath().trim();
        String role = body.getRole() == null || body.getRole().isBlank() ? m.getRole() : body.getRole().trim();
        if (name == null || name.isBlank() || path == null || path.isBlank()) {
            return Result.error("菜单名称和路径不能为空");
        }
        if (name.length() > 50) {
            return Result.error("菜单名称不能超过 50 个字符");
        }
        if (path.length() > 200) {
            return Result.error("菜单路径不能超过 200 个字符");
        }
        if (!"all".equals(role) && !"teacher".equals(role) && !"student".equals(role)) {
            return Result.error("角色只能是 all/teacher/student");
        }
        Integer sort = body.getSort() == null ? m.getSort() : body.getSort();
        Integer visible = body.getVisible() == null ? m.getVisible() : body.getVisible();
        if (visible != null && visible != 0 && visible != 1) {
            return Result.error("是否显示只能是 0 或 1");
        }
        if (menuExists(role, path, id)) {
            return Result.error("该角色下已存在相同路径的菜单");
        }
        m.setName(name);
        m.setPath(path);
        m.setRole(role);
        m.setSort(sort);
        m.setVisible(visible == null ? 1 : visible);
        menuMapper.updateById(m);
        return Result.ok("保存成功", null);
    }

    @Operation(summary = "删除菜单")
    @PreAuthorize("hasRole('teacher')")
    @DeleteMapping("/menus/{id}")
    public Result deleteMenu(@PathVariable Long id, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        if (menuMapper.selectById(id) == null) {
            return Result.error("菜单不存在");
        }
        menuMapper.deleteById(id);
        return Result.ok("已删除", null);
    }

    private Map<String, Object> userView(User u) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", u.getId());
        item.put("username", u.getUsername());
        item.put("realName", u.getRealName());
        item.put("role", u.getRole());
        item.put("status", u.getStatus() == null ? 1 : u.getStatus());
        item.put("phone", u.getPhone());
        item.put("createTime", format(u.getCreateTime()));
        item.put("pwdUpdateTime", format(u.getPwdUpdateTime()));
        item.put("accountExpireTime", format(u.getAccountExpireTime()));
        item.put("lastLoginTime", format(u.getLastLoginTime()));
        item.put("lastLoginIp", u.getLastLoginIp());
        item.put("loginWhitelist", u.getLoginWhitelist());
        item.put("expired", u.getAccountExpireTime() != null && !LocalDateTime.now().isBefore(u.getAccountExpireTime()));
        return item;
    }

    private Map<String, Object> menuView(Menu m) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", m.getId());
        item.put("name", m.getName());
        item.put("path", m.getPath());
        item.put("role", m.getRole());
        item.put("roleLabel", roleLabel(m.getRole()));
        item.put("sort", m.getSort());
        item.put("visible", m.getVisible());
        return item;
    }

    private String roleLabel(String role) {
        if ("teacher".equals(role)) {
            return "老师（管理员）";
        }
        if ("student".equals(role)) {
            return "学生";
        }
        return "所有角色";
    }

    private boolean menuExists(String role, String path, Long excludeId) {
        QueryWrapper<Menu> wrapper = new QueryWrapper<>();
        wrapper.eq("role", role).eq("path", path);
        if (excludeId != null) {
            wrapper.ne("id", excludeId);
        }
        Long count = menuMapper.selectCount(wrapper);
        return count != null && count > 0;
    }

    private String format(LocalDateTime time) {
        return time == null ? null : DATE_TIME.format(time);
    }

    private String raw(Map<String, Object> body, String key) {
        Object value = body == null ? null : body.get(key);
        return value == null ? "" : String.valueOf(value);
    }

    private String text(Map<String, Object> body, String key) {
        return raw(body, key).trim();
    }

    private Integer toInt(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        String text = String.valueOf(value).trim();
        if (text.isEmpty()) {
            return null;
        }
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private LocalDateTime parseDateTime(String raw, boolean inclusiveEnd) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) {
            return null;
        }
        try {
            if (value.length() == 10) {
                LocalDate date = LocalDate.parse(value);
                return inclusiveEnd ? date.plusDays(1).atStartOfDay() : date.atStartOfDay();
            }
            String normalized = value.replace('T', ' ');
            DateTimeFormatter formatter;
            if (normalized.length() == 16) {
                formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
            } else if (normalized.length() == 19) {
                formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
            } else {
                return null;
            }
            LocalDateTime time = LocalDateTime.parse(normalized, formatter);
            return inclusiveEnd ? time.plusSeconds(1) : time;
        } catch (DateTimeParseException exception) {
            return null;
        }
    }

    private List<List<String>> parseCsv(String csv, char delimiter) {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        int length = csv.length();
        for (int i = 0; i < length; i++) {
            char c = csv.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < length && csv.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        quoted = false;
                    }
                } else {
                    field.append(c);
                }
            } else if (c == '"') {
                quoted = true;
            } else if (c == delimiter) {
                row.add(field.toString());
                field.setLength(0);
            } else if (c == '\r' || c == '\n') {
                if (c == '\r' && i + 1 < length && csv.charAt(i + 1) == '\n') {
                    i++;
                }
                row.add(field.toString());
                field.setLength(0);
                rows.add(row);
                row = new ArrayList<>();
            } else {
                field.append(c);
            }
        }
        if (field.length() > 0 || !row.isEmpty()) {
            row.add(field.toString());
            rows.add(row);
        }
        return rows;
    }

    private boolean isBlankRow(List<String> row) {
        for (String cell : row) {
            if (cell != null && !cell.isBlank()) {
                return false;
            }
        }
        return true;
    }

    private String cell(List<String> cells, Map<String, Integer> columns, String name) {
        Integer index = columns.get(name);
        if (index == null || index < 0 || index >= cells.size()) {
            return "";
        }
        String value = cells.get(index);
        return value == null ? "" : value.trim();
    }

    private void addFailure(List<Map<String, Object>> failures, int row, String username, String field, String message) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("row", row);
        item.put("username", username);
        item.put("field", field);
        item.put("message", message);
        failures.add(item);
    }

    private long count(Long value) {
        return value == null ? 0 : value;
    }

    private long number(Object value) {
        return value instanceof Number number ? number.longValue() : 0L;
    }

    private double rate(long part, long total) {
        if (total <= 0) {
            return 0.0;
        }
        return Math.round(part * 10000.0 / total) / 100.0;
    }
}
