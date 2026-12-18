package com.classroom.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.classroom.common.AuthUtil;
import com.classroom.common.Result;
import com.classroom.entity.Message;
import com.classroom.entity.User;
import com.classroom.mapper.MessageMapper;
import com.classroom.mapper.UserMapper;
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
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 站内消息：我的消息、未读数、已读、删除；老师可发送消息（全员/指定学生）。
 */
@RestController
@RequestMapping("/api/message")
@Tag(name = "站内消息", description = "消息收发、已读与删除")
@PreAuthorize("isAuthenticated()")
public class MessageController {

    @Autowired
    private MessageMapper messageMapper;

    @Autowired
    private UserMapper userMapper;

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Operation(summary = "查看我的消息")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/my")
    public Result my(HttpServletRequest request) {
        LoginSessionRegistry.SessionUser me = AuthUtil.user(request);
        if (me == null) {
            return Result.error("请先登录");
        }
        QueryWrapper<Message> wrapper = new QueryWrapper<>();
        wrapper.eq("receiver_id", me.userId()).orderByDesc("id").last("LIMIT 200");
        List<Message> rows = messageMapper.selectList(wrapper);

        List<Map<String, Object>> data = new ArrayList<>();
        for (Message m : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", m.getId());
            item.put("title", m.getTitle());
            item.put("content", m.getContent());
            item.put("isRead", m.getIsRead());
            item.put("createTime", m.getCreateTime() == null ? null : m.getCreateTime().format(TIME));
            User sender = m.getSenderId() == null ? null : userMapper.selectById(m.getSenderId());
            item.put("senderName", sender == null ? "系统" : (sender.getRealName() == null ? sender.getUsername() : sender.getRealName()));
            data.add(item);
        }
        return Result.ok(data);
    }

    @Operation(summary = "查看未读消息数")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/unread")
    public Result unread(HttpServletRequest request) {
        LoginSessionRegistry.SessionUser me = AuthUtil.user(request);
        if (me == null) {
            return Result.error("请先登录");
        }
        Long count = messageMapper.selectCount(new QueryWrapper<Message>()
                .eq("receiver_id", me.userId()).eq("is_read", 0));
        return Result.ok(count == null ? 0 : count);
    }

    @Operation(summary = "标记消息已读")
    @PreAuthorize("isAuthenticated()")
    @PutMapping("/{id}/read")
    public Result read(@PathVariable Long id, HttpServletRequest request) {
        LoginSessionRegistry.SessionUser me = AuthUtil.user(request);
        if (me == null) {
            return Result.error("请先登录");
        }
        Message m = messageMapper.selectById(id);
        if (m == null || !m.getReceiverId().equals(me.userId())) {
            return Result.error("消息不存在");
        }
        Message update = new Message();
        update.setId(id);
        update.setIsRead(1);
        messageMapper.updateById(update);
        return Result.ok("已标记已读", null);
    }

    @Operation(summary = "全部消息标记已读")
    @PreAuthorize("isAuthenticated()")
    @PutMapping("/readAll")
    public Result readAll(HttpServletRequest request) {
        LoginSessionRegistry.SessionUser me = AuthUtil.user(request);
        if (me == null) {
            return Result.error("请先登录");
        }
        List<Message> rows = messageMapper.selectList(new QueryWrapper<Message>()
                .eq("receiver_id", me.userId()).eq("is_read", 0));
        for (Message m : rows) {
            Message update = new Message();
            update.setId(m.getId());
            update.setIsRead(1);
            messageMapper.updateById(update);
        }
        return Result.ok("全部标记已读", null);
    }

    @Operation(summary = "删除消息")
    @PreAuthorize("isAuthenticated()")
    @DeleteMapping("/{id}")
    public Result delete(@PathVariable Long id, HttpServletRequest request) {
        LoginSessionRegistry.SessionUser me = AuthUtil.user(request);
        if (me == null) {
            return Result.error("请先登录");
        }
        Message m = messageMapper.selectById(id);
        if (m == null || !m.getReceiverId().equals(me.userId())) {
            return Result.error("消息不存在");
        }
        messageMapper.deleteById(id);
        return Result.ok("已删除", null);
    }

    /** 老师发送消息：{ title, content, toAllStudents: true } 或 { title, content, receiverIds: [2,3] } */
    @Operation(summary = "发送站内消息")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PostMapping("/send")
    public Result send(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        Result denied = AuthUtil.requireTeacher(request);
        if (denied != null) {
            return denied;
        }
        LoginSessionRegistry.SessionUser me = AuthUtil.user(request);

        String title = body.get("title") == null ? "" : String.valueOf(body.get("title")).trim();
        String content = body.get("content") == null ? "" : String.valueOf(body.get("content")).trim();
        if (title.isEmpty() || content.isEmpty()) {
            return Result.error("标题和内容都不能为空");
        }

        List<Long> receiverIds = new ArrayList<>();
        Boolean toAll = Boolean.TRUE.equals(body.get("toAllStudents"));
        if (toAll) {
            List<User> students = userMapper.selectList(new QueryWrapper<User>()
                    .eq("role", "student").eq("status", 1));
            for (User s : students) {
                receiverIds.add(s.getId());
            }
        } else {
            Object ids = body.get("receiverIds");
            if (ids instanceof List<?> list) {
                for (Object o : list) {
                    try {
                        receiverIds.add(Long.valueOf(String.valueOf(o)));
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }
        if (receiverIds.isEmpty()) {
            return Result.error("请选择接收人");
        }

        int sent = 0;
        for (Long rid : receiverIds) {
            Message m = new Message();
            m.setSenderId(me.userId());
            m.setReceiverId(rid);
            m.setTitle(title);
            m.setContent(content);
            m.setIsRead(0);
            m.setCreateTime(LocalDateTime.now());
            messageMapper.insert(m);
            sent++;
        }
        return Result.ok("已发送 " + sent + " 条消息", null);
    }
}
