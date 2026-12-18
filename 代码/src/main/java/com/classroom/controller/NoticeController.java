package com.classroom.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.classroom.common.AuthUtil;
import com.classroom.common.Result;
import com.classroom.entity.Notice;
import com.classroom.mapper.NoticeMapper;
import com.classroom.service.NoticeService;
import com.classroom.session.LoginSessionRegistry;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/notice")
@Tag(name = "通告公告", description = "通告草稿、发布、撤回、置顶与浏览统计")
@PreAuthorize("isAuthenticated()")
public class NoticeController {

    private static final Set<String> AUDIENCES = Set.of("all", "student", "teacher");
    private static final DateTimeFormatter SPACE_SECOND = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter SPACE_MINUTE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    @Autowired
    private NoticeMapper noticeMapper;

    @Autowired
    private NoticeService noticeService;

    @Operation(summary = "老师查看全部通告")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/teacher")
    public Result teacher(@RequestParam(required = false) String keyword,
                          @RequestParam(required = false) Integer status,
                          @RequestParam(required = false) String audience,
                          HttpServletRequest request) {
        Result denied = requireStaff(AuthUtil.user(request));
        if (denied != null) {
            return denied;
        }
        QueryWrapper<Notice> wrapper = new QueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            wrapper.and(q -> q.like("title", kw).or().like("content", kw));
        }
        if (status != null) {
            wrapper.eq("status", status);
        }
        if (audience != null && !audience.isBlank()) {
            wrapper.eq("audience", audience.trim());
        }
        wrapper.orderByDesc("pinned").orderByDesc("update_time").orderByDesc("id");
        return Result.ok(noticeMapper.selectList(wrapper));
    }

    @Operation(summary = "新增通告草稿")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PostMapping
    public Result create(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        LoginSessionRegistry.SessionUser me = AuthUtil.user(request);
        Result denied = requireStaff(me);
        if (denied != null) {
            return denied;
        }
        Notice notice = new Notice();
        applyNotice(body, notice, true);
        LocalDateTime now = LocalDateTime.now();
        notice.setStatus(0);
        notice.setPublishTime(null);
        notice.setViewCount(0);
        notice.setCreatorId(me.userId());
        notice.setCreateTime(now);
        notice.setUpdateTime(now);
        noticeMapper.insert(notice);
        return Result.ok("保存成功", notice);
    }

    @Operation(summary = "修改通告")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PutMapping("/{id}")
    public Result update(@PathVariable Long id, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        Result denied = requireStaff(AuthUtil.user(request));
        if (denied != null) {
            return denied;
        }
        Notice notice = noticeMapper.selectById(id);
        if (notice == null) {
            return Result.error("通告不存在");
        }
        applyNotice(body, notice, false);
        notice.setUpdateTime(LocalDateTime.now());
        noticeMapper.updateById(notice);
        return Result.ok("保存成功", notice);
    }

    @Operation(summary = "删除通告")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @DeleteMapping("/{id}")
    public Result delete(@PathVariable Long id, HttpServletRequest request) {
        Result denied = requireStaff(AuthUtil.user(request));
        if (denied != null) {
            return denied;
        }
        return noticeService.delete(id);
    }

    @Operation(summary = "发布通告")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PostMapping("/{id}/publish")
    public Result publish(@PathVariable Long id, HttpServletRequest request) {
        Result denied = requireStaff(AuthUtil.user(request));
        if (denied != null) {
            return denied;
        }
        return noticeService.publish(id);
    }

    @Operation(summary = "撤回通告")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PostMapping("/{id}/withdraw")
    public Result withdraw(@PathVariable Long id, HttpServletRequest request) {
        Result denied = requireStaff(AuthUtil.user(request));
        if (denied != null) {
            return denied;
        }
        return noticeService.withdraw(id);
    }

    @Operation(summary = "查看当前用户可见的生效通告")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/active")
    public Result active(@RequestParam(required = false) String audience, HttpServletRequest request) {
        LoginSessionRegistry.SessionUser me = AuthUtil.user(request);
        if (me == null) {
            return Result.error("请先登录");
        }
        String target = audience;
        if (target == null || target.isBlank()) {
            if ("student".equals(me.role())) {
                target = "student";
            } else if ("teacher".equals(me.role()) || "admin".equals(me.role())) {
                target = "teacher";
            }
        }
        QueryWrapper<Notice> wrapper = new QueryWrapper<>();
        wrapper.eq("status", 1)
                .and(q -> q.isNull("expire_time").or().gt("expire_time", LocalDateTime.now()));
        if (target != null && !target.isBlank()) {
            String value = target.trim().toLowerCase();
            if ("all".equals(value)) {
                wrapper.eq("audience", "all");
            } else if ("student".equals(value) || "teacher".equals(value)) {
                wrapper.in("audience", Arrays.asList(value, "all"));
            } else {
                return Result.error("受众参数只能是 student、teacher 或 all");
            }
        }
        wrapper.orderByDesc("pinned").orderByDesc("publish_time").orderByDesc("id");
        return Result.ok(noticeMapper.selectList(wrapper));
    }

    @Operation(summary = "查看通告详情")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/{id}")
    public Result detail(@PathVariable Long id, HttpServletRequest request) {
        LoginSessionRegistry.SessionUser me = AuthUtil.user(request);
        if (me == null) {
            return Result.error("请先登录");
        }
        Notice notice = noticeMapper.selectById(id);
        if (notice == null) {
            return Result.error("通告不存在");
        }
        if (!isStaff(me)) {
            boolean active = notice.getStatus() != null && notice.getStatus() == 1
                    && (notice.getExpireTime() == null || notice.getExpireTime().isAfter(LocalDateTime.now()));
            boolean audienceOk = "all".equals(notice.getAudience())
                    || (me.role() != null && me.role().equals(notice.getAudience()))
                    || ("admin".equals(me.role()) && "teacher".equals(notice.getAudience()));
            if (!active || !audienceOk) {
                return Result.error("通告不存在或未发布");
            }
        }
        return Result.ok(notice);
    }

    @Operation(summary = "记录通告浏览")
    @PreAuthorize("isAuthenticated()")
    @PostMapping("/{id}/view")
    public Result view(@PathVariable Long id, HttpServletRequest request) {
        LoginSessionRegistry.SessionUser me = AuthUtil.user(request);
        if (me == null) {
            return Result.error("请先登录");
        }
        Notice notice = noticeMapper.selectById(id);
        if (notice == null || notice.getStatus() == null || notice.getStatus() != 1) {
            return Result.error("通告不存在或未发布");
        }
        if (notice.getExpireTime() != null && !notice.getExpireTime().isAfter(LocalDateTime.now())) {
            return Result.error("通告已过期");
        }
        UpdateWrapper<Notice> update = new UpdateWrapper<>();
        update.eq("id", id).setSql("view_count = view_count + 1");
        noticeMapper.update(null, update);
        Notice fresh = noticeMapper.selectById(id);
        long count = fresh == null || fresh.getViewCount() == null ? 0 : fresh.getViewCount();
        return Result.ok("浏览成功", count);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public Result handleBadArgument(IllegalArgumentException exception) {
        return Result.error(exception.getMessage());
    }

    private void applyNotice(Map<String, Object> body, Notice target, boolean creating) {
        if (body == null) {
            throw new IllegalArgumentException("通告内容不能为空");
        }
        if (creating || body.containsKey("title")) {
            String title = trimmed(body.get("title"));
            if (title == null) {
                throw new IllegalArgumentException("标题不能为空");
            }
            if (title.length() > 200) {
                throw new IllegalArgumentException("标题不能超过200个字符");
            }
            target.setTitle(title);
        }
        if (creating || body.containsKey("content")) {
            String content = trimmed(body.get("content"));
            if (content == null) {
                throw new IllegalArgumentException("内容不能为空");
            }
            if (content.length() > 10000) {
                throw new IllegalArgumentException("内容不能超过10000个字符");
            }
            target.setContent(content);
        }
        if (creating || body.containsKey("audience")) {
            String audience = trimmed(body.get("audience"));
            if (audience == null) {
                audience = "all";
            }
            audience = audience.toLowerCase();
            if (!AUDIENCES.contains(audience)) {
                throw new IllegalArgumentException("受众只能是 all、student 或 teacher");
            }
            target.setAudience(audience);
        }
        if (creating || body.containsKey("pinned")) {
            target.setPinned(parseFlag(body.get("pinned"), "置顶标记"));
        }
        if (creating || body.containsKey("expireTime")) {
            LocalDateTime expireTime = parseDateTime(body.get("expireTime"));
            if (expireTime != null && !expireTime.isAfter(LocalDateTime.now())) {
                throw new IllegalArgumentException("过期时间必须晚于当前时间");
            }
            target.setExpireTime(expireTime);
        }
    }

    private int parseFlag(Object value, String label) {
        if (value == null) {
            return 0;
        }
        if (value instanceof Boolean flag) {
            return flag ? 1 : 0;
        }
        if (value instanceof Number number) {
            return number.intValue() == 0 ? 0 : 1;
        }
        String text = String.valueOf(value).trim().toLowerCase();
        if (text.isEmpty() || "0".equals(text) || "false".equals(text)) {
            return 0;
        }
        if ("1".equals(text) || "true".equals(text)) {
            return 1;
        }
        throw new IllegalArgumentException(label + "格式不正确");
    }

    private LocalDateTime parseDateTime(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        if (text.isEmpty()) {
            return null;
        }
        try {
            return LocalDateTime.parse(text, DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        } catch (DateTimeParseException ignored) {
        }
        String spaced = text.replace('T', ' ');
        try {
            return LocalDateTime.parse(spaced, SPACE_SECOND);
        } catch (DateTimeParseException ignored) {
        }
        try {
            return LocalDateTime.parse(spaced, SPACE_MINUTE);
        } catch (DateTimeParseException ignored) {
        }
        throw new IllegalArgumentException("时间格式不正确");
    }

    private String trimmed(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    private boolean isStaff(LoginSessionRegistry.SessionUser me) {
        return me != null && ("teacher".equals(me.role()) || "admin".equals(me.role()));
    }

    private Result requireStaff(LoginSessionRegistry.SessionUser me) {
        if (me == null) {
            return Result.error("请先登录");
        }
        if (!isStaff(me)) {
            return Result.error("只有老师能操作");
        }
        return null;
    }
}
