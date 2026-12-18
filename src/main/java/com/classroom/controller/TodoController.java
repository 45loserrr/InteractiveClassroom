package com.classroom.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.classroom.common.AuthUtil;
import com.classroom.common.Result;
import com.classroom.entity.Todo;
import com.classroom.mapper.TodoMapper;
import com.classroom.session.LoginSessionRegistry;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;




@RestController
@RequestMapping("/api/todo")
@Tag(name = "待办事项", description = "个人待办的增删改查")
@PreAuthorize("isAuthenticated()")
public class TodoController {

    @Autowired
    private TodoMapper todoMapper;

    @Operation(summary = "查看我的待办")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/my")
    public Result my(HttpServletRequest request) {
        LoginSessionRegistry.SessionUser me = AuthUtil.user(request);
        if (me == null) {
            return Result.error("请先登录");
        }
        QueryWrapper<Todo> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", me.userId()).orderByAsc("status").orderByDesc("id");
        return Result.ok(todoMapper.selectList(wrapper));
    }

    @Operation(summary = "查看我的待办统计")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/stats")
    public Result stats(HttpServletRequest request) {
        LoginSessionRegistry.SessionUser me = AuthUtil.user(request);
        if (me == null) {
            return Result.error("请先登录");
        }
        long total = nz(todoMapper.selectCount(new QueryWrapper<Todo>().eq("user_id", me.userId())));
        long done = nz(todoMapper.selectCount(new QueryWrapper<Todo>().eq("user_id", me.userId()).eq("status", 1)));
        long overdue = nz(todoMapper.selectCount(new QueryWrapper<Todo>().eq("user_id", me.userId())
                .eq("status", 0).isNotNull("deadline").lt("deadline", LocalDateTime.now())));
        double doneRate = total == 0 ? 0.0 : Math.round(done * 1000.0 / total) / 10.0;
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", total);
        data.put("done", done);
        data.put("undone", total - done);
        data.put("doneRate", doneRate);
        data.put("overdue", overdue);
        return Result.ok(data);
    }

    @Operation(summary = "添加待办")
    @PreAuthorize("isAuthenticated()")
    @PostMapping
    public Result add(@RequestBody Todo body, HttpServletRequest request) {
        LoginSessionRegistry.SessionUser me = AuthUtil.user(request);
        if (me == null) {
            return Result.error("请先登录");
        }
        String title = body.getTitle() == null ? "" : body.getTitle().trim();
        if (title.isEmpty()) {
            return Result.error("标题不能为空");
        }
        Todo t = new Todo();
        t.setUserId(me.userId());
        t.setTitle(title);
        t.setContent(body.getContent());
        t.setDeadline(parseDeadline(body));
        t.setStatus(0);
        t.setCreateTime(LocalDateTime.now());
        todoMapper.insert(t);
        return Result.ok("添加成功", t.getId());
    }

    @Operation(summary = "修改待办")
    @PreAuthorize("isAuthenticated()")
    @PutMapping("/{id}")
    public Result update(@PathVariable Long id, @RequestBody Todo body, HttpServletRequest request) {
        LoginSessionRegistry.SessionUser me = AuthUtil.user(request);
        if (me == null) {
            return Result.error("请先登录");
        }
        Todo t = todoMapper.selectById(id);
        if (t == null || !t.getUserId().equals(me.userId())) {
            return Result.error("待办不存在");
        }
        if (body.getTitle() != null && !body.getTitle().isBlank()) {
            t.setTitle(body.getTitle().trim());
        }
        t.setContent(body.getContent());
        t.setDeadline(parseDeadline(body));
        t.setStatus(body.getStatus() == null ? t.getStatus() : body.getStatus());
        todoMapper.updateById(t);
        return Result.ok("保存成功", null);
    }

    @Operation(summary = "删除待办")
    @PreAuthorize("isAuthenticated()")
    @DeleteMapping("/{id}")
    public Result delete(@PathVariable Long id, HttpServletRequest request) {
        LoginSessionRegistry.SessionUser me = AuthUtil.user(request);
        if (me == null) {
            return Result.error("请先登录");
        }
        Todo t = todoMapper.selectById(id);
        if (t == null || !t.getUserId().equals(me.userId())) {
            return Result.error("待办不存在");
        }
        todoMapper.deleteById(id);
        return Result.ok("已删除", null);
    }

    private LocalDateTime parseDeadline(Todo body) {
        if (body.getDeadline() != null) {
            return body.getDeadline();
        }
        return null;
    }

    private long nz(Long v) {
        return v == null ? 0 : v;
    }
}
