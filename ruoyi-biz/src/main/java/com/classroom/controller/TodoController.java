package com.classroom.controller;

import org.springframework.security.access.prepost.PreAuthorize;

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

/**
 * 待办事项：只操作自己的待办。
 */
@RestController
@PreAuthorize("@ss.hasPermi('biz:todo:access')")
@RequestMapping("/biz/todo")
public class TodoController {

    @Autowired
    private TodoMapper todoMapper;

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

    @GetMapping("/stats")
    public Result stats(HttpServletRequest request) {
        LoginSessionRegistry.SessionUser me = AuthUtil.user(request);
        if (me == null) {
            return Result.error("请先登录");
        }
        long total = nz(todoMapper.selectCount(new QueryWrapper<Todo>().eq("user_id", me.userId())));
        long done = nz(todoMapper.selectCount(new QueryWrapper<Todo>().eq("user_id", me.userId()).eq("status", 1)));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", total);
        data.put("done", done);
        data.put("undone", total - done);
        return Result.ok(data);
    }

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
