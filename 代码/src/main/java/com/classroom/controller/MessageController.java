package com.classroom.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.classroom.common.AuthUtil;
import com.classroom.common.Result;
import com.classroom.entity.Message;
import com.classroom.entity.MessageTemplate;
import com.classroom.entity.User;
import com.classroom.mapper.MessageMapper;
import com.classroom.mapper.MessageTemplateMapper;
import com.classroom.mapper.UserMapper;
import com.classroom.service.MessageCenterService;
import com.classroom.session.LoginSessionRegistry;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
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

import java.io.IOException;
import java.io.PrintWriter;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/message")
@Tag(name = "消息通知与待办中心", description = "站内消息、模板、台账统计与接收人解析")
@PreAuthorize("isAuthenticated()")
public class MessageController {

    private static final Pattern QUIET_TIME = Pattern.compile("^([01][0-9]|2[0-3]):[0-5][0-9]$");

    @Autowired
    private MessageMapper messageMapper;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private MessageTemplateMapper templateMapper;

    @Autowired
    private MessageCenterService messageCenterService;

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
        Set<Long> senderIds = new HashSet<>();
        for (Message message : rows) {
            if (message.getSenderId() != null) {
                senderIds.add(message.getSenderId());
            }
        }
        Map<Long, User> users = usersById(senderIds);
        List<Map<String, Object>> data = new ArrayList<>();
        for (Message message : rows) {
            String bizType = messageCenterService.effectiveBizType(message);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", message.getId());
            item.put("senderId", message.getSenderId());
            item.put("title", message.getTitle());
            item.put("content", message.getContent());
            item.put("isRead", message.getIsRead());
            item.put("createTime", messageCenterService.timeText(message.getCreateTime()));
            item.put("readTime", messageCenterService.timeText(message.getReadTime()));
            User sender = message.getSenderId() == null ? null : users.get(message.getSenderId());
            item.put("senderName", sender == null ? "系统" : messageCenterService.displayName(sender));
            item.put("templateId", message.getTemplateId());
            item.put("bizType", bizType);
            item.put("bizTypeLabel", messageCenterService.bizTypeLabel(bizType));
            item.put("bizName", message.getBizName());
            item.put("linkType", message.getLinkType());
            item.put("linkId", message.getLinkId());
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
        return Result.ok(messageCenterService.unreadCount(me.userId()));
    }

    @Operation(summary = "标记消息已读")
    @PreAuthorize("isAuthenticated()")
    @PutMapping("/{id}/read")
    public Result read(@PathVariable Long id, HttpServletRequest request) {
        LoginSessionRegistry.SessionUser me = AuthUtil.user(request);
        if (me == null) {
            return Result.error("请先登录");
        }
        Message message = messageMapper.selectById(id);
        if (message == null || !me.userId().equals(message.getReceiverId())) {
            return Result.error("消息不存在");
        }
        if (message.getIsRead() == null || message.getIsRead() != 1) {
            UpdateWrapper<Message> update = new UpdateWrapper<>();
            update.eq("id", id).eq("receiver_id", me.userId()).eq("is_read", 0)
                    .set("is_read", 1).set("read_time", LocalDateTime.now());
            messageMapper.update(null, update);
            messageCenterService.evictUnread(me.userId());
            messageCenterService.evictStats();
        }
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
        UpdateWrapper<Message> update = new UpdateWrapper<>();
        update.eq("receiver_id", me.userId()).eq("is_read", 0)
                .set("is_read", 1).set("read_time", LocalDateTime.now());
        int updated = messageMapper.update(null, update);
        messageCenterService.evictUnread(me.userId());
        if (updated > 0) {
            messageCenterService.evictStats();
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
        Message message = messageMapper.selectById(id);
        if (message == null || !me.userId().equals(message.getReceiverId())) {
            return Result.error("消息不存在");
        }
        messageMapper.deleteById(id);
        messageCenterService.evictUnread(me.userId());
        messageCenterService.evictStats();
        return Result.ok("已删除", null);
    }

    @Operation(summary = "发送站内消息")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PostMapping("/send")
    @Transactional(rollbackFor = Exception.class)
    public Result send(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        LoginSessionRegistry.SessionUser me = AuthUtil.user(request);
        Result denied = requireStaff(me);
        if (denied != null) {
            return denied;
        }
        Object rawTemplateId = body.get("templateId");
        Long templateId = longValue(rawTemplateId);
        if (rawTemplateId != null && text(rawTemplateId) != null && templateId == null) {
            return Result.error("消息模板ID格式不正确");
        }
        MessageTemplate template = null;
        if (templateId != null) {
            template = templateMapper.selectById(templateId);
            if (template == null) {
                return Result.error("消息模板不存在");
            }
            if (template.getStatus() == null || template.getStatus() != 1) {
                return Result.error("消息模板已停用");
            }
        }
        String title = firstNonBlank(text(body.get("title")), template == null ? null : template.getTitle());
        String content = firstNonBlank(text(body.get("content")), template == null ? null : template.getContent());
        if (title == null || content == null) {
            return Result.error("标题和内容都不能为空");
        }
        String bizType = firstNonBlank(text(body.get("bizType")), template == null ? null : template.getBizType(), "system");
        if (bizType.length() > 30) {
            return Result.error("业务类型不能超过30个字符");
        }
        String bizName = firstNonBlank(text(body.get("bizName")), messageCenterService.bizTypeLabel(bizType));
        if (bizName.length() > 50) {
            return Result.error("业务名称不能超过50个字符");
        }
        String linkType = text(body.get("linkType"));
        if (linkType != null && linkType.length() > 30) {
            return Result.error("关联类型不能超过30个字符");
        }
        Object rawLinkId = body.get("linkId");
        Long linkId = longValue(rawLinkId);
        if (rawLinkId != null && text(rawLinkId) != null && linkId == null) {
            return Result.error("关联业务ID格式不正确");
        }
        if (linkId != null && linkType == null) {
            linkType = bizType;
        }
        LinkedHashMap<Long, User> recipients = new LinkedHashMap<>();
        if (boolValue(body.get("toAllStudents"))) {
            List<User> students = userMapper.selectList(new QueryWrapper<User>()
                    .eq("role", "student").eq("status", 1).orderByAsc("id"));
            for (User student : students) {
                recipients.put(student.getId(), student);
            }
        }
        Result idError = addReceiverIds(body.get("receiverIds"), recipients);
        if (idError != null) {
            return idError;
        }
        Result nameError = addReceiverUsernames(body.get("receiverUsernames"), recipients);
        if (nameError != null) {
            return nameError;
        }
        if (recipients.isEmpty()) {
            return Result.error("请选择接收人");
        }
        LocalDateTime now = LocalDateTime.now();
        List<Message> pending = new ArrayList<>();
        for (User receiver : recipients.values()) {
            String receiverName = messageCenterService.displayName(receiver);
            String renderedTitle = messageCenterService.render(title, bizName, receiverName, bizType);
            String renderedContent = messageCenterService.render(content, bizName, receiverName, bizType);
            if (renderedTitle.isBlank() || renderedContent.isBlank()) {
                return Result.error("消息标题和内容都不能为空");
            }
            if (renderedTitle.length() > 100) {
                return Result.error("消息标题不能超过100个字符");
            }
            Message message = new Message();
            message.setSenderId(me.userId());
            message.setReceiverId(receiver.getId());
            message.setTitle(renderedTitle);
            message.setContent(renderedContent);
            message.setIsRead(0);
            message.setCreateTime(now);
            message.setTemplateId(templateId);
            message.setBizType(bizType);
            message.setBizName(bizName);
            message.setLinkType(linkType);
            message.setLinkId(linkId);
            message.setReadTime(null);
            pending.add(message);
        }
        for (Message message : pending) {
            messageMapper.insert(message);
        }
        messageCenterService.evictAllUnread(recipients.keySet());
        messageCenterService.evictStats();
        int sent = pending.size();
        return Result.ok("已发送 " + sent + " 条消息", sent);
    }

    @Operation(summary = "查看模板列表")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/templates")
    public Result templates(@RequestParam(required = false) String keyword,
                            @RequestParam(required = false) String bizType,
                            @RequestParam(required = false) Integer status,
                            HttpServletRequest request) {
        Result denied = requireStaff(AuthUtil.user(request));
        if (denied != null) {
            return denied;
        }
        QueryWrapper<MessageTemplate> wrapper = new QueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            wrapper.and(q -> q.like("name", kw).or().like("title", kw).or().like("content", kw));
        }
        if (bizType != null && !bizType.isBlank()) {
            wrapper.eq("biz_type", bizType.trim());
        }
        if (status != null) {
            wrapper.eq("status", status);
        }
        wrapper.orderByDesc("status").orderByDesc("update_time").orderByDesc("id");
        List<Map<String, Object>> data = new ArrayList<>();
        for (MessageTemplate template : templateMapper.selectList(wrapper)) {
            data.add(messageCenterService.templateView(template));
        }
        return Result.ok(data);
    }

    @Operation(summary = "新增消息模板")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PostMapping("/templates")
    public Result createTemplate(@RequestBody MessageTemplate body, HttpServletRequest request) {
        LoginSessionRegistry.SessionUser me = AuthUtil.user(request);
        Result denied = requireStaff(me);
        if (denied != null) {
            return denied;
        }
        MessageTemplate template = new MessageTemplate();
        applyTemplateFields(template, body, true);
        LocalDateTime now = LocalDateTime.now();
        template.setCreatorId(me.userId());
        template.setCreateTime(now);
        template.setUpdateTime(now);
        templateMapper.insert(template);
        return Result.ok("创建成功", messageCenterService.templateView(template));
    }

    @Operation(summary = "修改消息模板")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PutMapping("/templates/{id}")
    public Result updateTemplate(@PathVariable Long id, @RequestBody MessageTemplate body, HttpServletRequest request) {
        Result denied = requireStaff(AuthUtil.user(request));
        if (denied != null) {
            return denied;
        }
        MessageTemplate template = templateMapper.selectById(id);
        if (template == null) {
            return Result.error("模板不存在");
        }
        applyTemplateFields(template, body, false);
        template.setUpdateTime(LocalDateTime.now());
        templateMapper.updateById(template);
        return Result.ok("保存成功", messageCenterService.templateView(template));
    }

    @Operation(summary = "删除未使用的消息模板")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @DeleteMapping("/templates/{id}")
    public Result deleteTemplate(@PathVariable Long id, HttpServletRequest request) {
        Result denied = requireStaff(AuthUtil.user(request));
        if (denied != null) {
            return denied;
        }
        MessageTemplate template = templateMapper.selectById(id);
        if (template == null) {
            return Result.error("模板不存在");
        }
        Long used = messageMapper.selectCount(new QueryWrapper<Message>().eq("template_id", id));
        if (used != null && used > 0) {
            return Result.error("模板已被使用，请停用");
        }
        templateMapper.deleteById(id);
        return Result.ok("已删除", null);
    }

    @Operation(summary = "预览模板渲染效果")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PostMapping("/templates/preview")
    public Result previewTemplate(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        Result denied = requireStaff(AuthUtil.user(request));
        if (denied != null) {
            return denied;
        }
        Object rawTemplateId = body.get("templateId");
        Long templateId = longValue(rawTemplateId);
        if (rawTemplateId != null && text(rawTemplateId) != null && templateId == null) {
            return Result.error("消息模板ID格式不正确");
        }
        MessageTemplate template = templateId == null ? null : templateMapper.selectById(templateId);
        if (templateId != null && template == null) {
            return Result.error("模板不存在");
        }
        String title = firstNonBlank(text(body.get("title")), template == null ? null : template.getTitle());
        String content = firstNonBlank(text(body.get("content")), template == null ? null : template.getContent());
        if (title == null || content == null) {
            return Result.error("请填写标题和内容");
        }
        String bizType = firstNonBlank(text(body.get("bizType")), template == null ? null : template.getBizType(), "system");
        String bizName = firstNonBlank(text(body.get("bizName")), messageCenterService.bizTypeLabel(bizType));
        String receiverName = firstNonBlank(text(body.get("receiverName")), "张三");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("title", messageCenterService.render(title, bizName, receiverName, bizType));
        data.put("content", messageCenterService.render(content, bizName, receiverName, bizType));
        return Result.ok(data);
    }

    @Operation(summary = "查看业务类型")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/categories")
    public Result categories() {
        return Result.ok(messageCenterService.categories());
    }

    @Operation(summary = "解析接收人名单")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @PostMapping("/receivers/parse")
    public Result parseReceivers(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        Result denied = requireStaff(AuthUtil.user(request));
        if (denied != null) {
            return denied;
        }
        String source = text(body.get("text"));
        if (source == null) {
            return Result.error("请输入接收人账号");
        }
        return Result.ok(messageCenterService.parseReceivers(source));
    }

    @Operation(summary = "查看消息台账")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/ledger")
    public Result ledger(@RequestParam(required = false) String keyword,
                         @RequestParam(required = false) String bizType,
                         @RequestParam(required = false) Integer read,
                         @RequestParam(required = false) Long receiverId,
                         @RequestParam(required = false) String sort,
                         @RequestParam(defaultValue = "1") Integer page,
                         @RequestParam(defaultValue = "20") Integer size,
                         HttpServletRequest request) {
        Result denied = requireStaff(AuthUtil.user(request));
        if (denied != null) {
            return denied;
        }
        int current = page == null || page < 1 ? 1 : page;
        int limit = size == null || size < 1 ? 20 : Math.min(size, 100);
        QueryWrapper<Message> wrapper = ledgerFilter(keyword, bizType, read, receiverId);
        Long count = messageMapper.selectCount(wrapper);
        long total = count == null ? 0 : count;
        applyLedgerOrder(wrapper, sort);
        long offset = (long) (current - 1) * limit;
        wrapper.last("LIMIT " + offset + ", " + limit);
        List<Message> rows = messageMapper.selectList(wrapper);
        long pages = total == 0 ? 0 : (total + limit - 1) / limit;
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("items", ledgerItems(rows));
        data.put("total", total);
        data.put("page", current);
        data.put("size", limit);
        data.put("pages", pages);
        data.put("stats", messageCenterService.stats());
        return Result.ok(data);
    }

    @Operation(summary = "导出消息台账")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/ledger/export")
    public void exportLedger(@RequestParam(required = false) String keyword,
                             @RequestParam(required = false) String bizType,
                             @RequestParam(required = false) Integer read,
                             @RequestParam(required = false) Long receiverId,
                             @RequestParam(required = false) String sort,
                             HttpServletRequest request,
                             HttpServletResponse response) throws IOException {
        Result denied = requireStaff(AuthUtil.user(request));
        if (denied != null) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"code\":400,\"msg\":\"" + denied.getMsg() + "\",\"data\":null}");
            return;
        }
        QueryWrapper<Message> wrapper = ledgerFilter(keyword, bizType, read, receiverId);
        applyLedgerOrder(wrapper, sort);
        wrapper.last("LIMIT 5000");
        List<Map<String, Object>> items = ledgerItems(messageMapper.selectList(wrapper));
        response.setCharacterEncoding("UTF-8");
        response.setContentType("text/csv;charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=\"message-ledger.csv\"");
        PrintWriter writer = response.getWriter();
        writer.write('\uFEFF');
        writer.println(csvLine("发送时间", "标题", "业务类型", "业务名称", "接收人", "接收账号", "发送人", "状态", "已读时间", "内容"));
        for (Map<String, Object> item : items) {
            writer.println(csvLine(
                    item.get("createTime"),
                    item.get("title"),
                    item.get("bizTypeLabel"),
                    item.get("bizName"),
                    item.get("receiverName"),
                    item.get("receiverUsername"),
                    item.get("senderName"),
                    item.get("isRead") != null && Integer.valueOf(1).equals(item.get("isRead")) ? "已读" : "未读",
                    item.get("readTime"),
                    item.get("content")));
        }
        writer.flush();
    }

    @Operation(summary = "查看消息发送统计")
    @PreAuthorize("hasAnyRole('teacher','admin')")
    @GetMapping("/stats")
    public Result stats(HttpServletRequest request) {
        Result denied = requireStaff(AuthUtil.user(request));
        if (denied != null) {
            return denied;
        }
        return Result.ok(messageCenterService.stats());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public Result handleBadArgument(IllegalArgumentException exception) {
        return Result.error(exception.getMessage());
    }

    private void applyTemplateFields(MessageTemplate target, MessageTemplate body, boolean creating) {
        if (body == null) {
            throw new IllegalArgumentException("模板内容不能为空");
        }
        if (creating || body.getName() != null) {
            target.setName(requiredText(body.getName(), "模板名称", 100));
        }
        if (creating || body.getBizType() != null) {
            String bizType = body.getBizType() == null ? "" : body.getBizType().trim();
            if (bizType.isEmpty()) {
                if (creating) {
                    bizType = "system";
                } else {
                    throw new IllegalArgumentException("业务类型不能为空");
                }
            }
            if (bizType.length() > 30) {
                throw new IllegalArgumentException("业务类型不能超过30个字符");
            }
            target.setBizType(bizType);
        }
        if (creating || body.getTitle() != null) {
            target.setTitle(requiredText(body.getTitle(), "模板标题", 150));
        }
        if (creating || body.getContent() != null) {
            target.setContent(requiredText(body.getContent(), "模板正文", 10000));
        }
        target.setChannels("site");
        if (creating || body.getQuietStart() != null) {
            target.setQuietStart(optionalQuiet(body.getQuietStart(), "免打扰开始时间"));
        }
        if (creating || body.getQuietEnd() != null) {
            target.setQuietEnd(optionalQuiet(body.getQuietEnd(), "免打扰结束时间"));
        }
        boolean hasStart = target.getQuietStart() != null;
        boolean hasEnd = target.getQuietEnd() != null;
        if (hasStart != hasEnd) {
            throw new IllegalArgumentException("免打扰开始时间和结束时间需同时填写");
        }
        if (hasStart && (!QUIET_TIME.matcher(target.getQuietStart()).matches() || !QUIET_TIME.matcher(target.getQuietEnd()).matches())) {
            throw new IllegalArgumentException("免打扰时间格式应为 HH:mm");
        }
        if (creating || body.getStatus() != null) {
            int status = body.getStatus() == null ? 1 : body.getStatus();
            if (status != 0 && status != 1) {
                throw new IllegalArgumentException("模板状态只能是 0 或 1");
            }
            target.setStatus(status);
        }
    }

    private String optionalQuiet(String value, String label) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > 5) {
            throw new IllegalArgumentException(label + "格式应为 HH:mm");
        }
        return trimmed;
    }

    private String requiredText(String value, String label, int max) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(label + "不能为空");
        }
        String trimmed = value.trim();
        if (trimmed.length() > max) {
            throw new IllegalArgumentException(label + "不能超过" + max + "个字符");
        }
        return trimmed;
    }

    private Result addReceiverIds(Object raw, LinkedHashMap<Long, User> recipients) {
        if (raw == null) {
            return null;
        }
        List<Object> values = new ArrayList<>();
        if (raw instanceof Collection<?> collection) {
            values.addAll(collection);
        } else {
            String source = String.valueOf(raw).trim();
            if (source.isEmpty()) {
                return null;
            }
            for (String token : source.split("[,，\\s]+")) {
                if (!token.isBlank()) {
                    values.add(token);
                }
            }
        }
        Set<Long> ids = new LinkedHashSet<>();
        for (Object value : values) {
            Long id = longValue(value);
            if (id == null) {
                return Result.error("接收人ID格式不正确");
            }
            ids.add(id);
        }
        if (ids.isEmpty()) {
            return null;
        }
        List<User> users = userMapper.selectBatchIds(ids);
        Map<Long, User> found = new HashMap<>();
        for (User user : users) {
            found.put(user.getId(), user);
        }
        for (Long id : ids) {
            User user = found.get(id);
            if (user == null || user.getStatus() == null || user.getStatus() != 1) {
                return Result.error("接收人不存在或已禁用：" + id);
            }
            recipients.put(user.getId(), user);
        }
        return null;
    }

    private Result addReceiverUsernames(Object raw, LinkedHashMap<Long, User> recipients) {
        if (raw == null) {
            return null;
        }
        List<String> tokens = new ArrayList<>();
        if (raw instanceof Collection<?> collection) {
            for (Object value : collection) {
                if (value != null && !String.valueOf(value).isBlank()) {
                    tokens.add(String.valueOf(value).trim());
                }
            }
        } else {
            String source = String.valueOf(raw).trim();
            if (source.isEmpty()) {
                return null;
            }
            tokens.add(source);
        }
        if (tokens.isEmpty()) {
            return null;
        }
        Map<String, Object> parsed = messageCenterService.parseReceivers(String.join("\n", tokens));
        Object unmatchedValue = parsed.get("unmatched");
        if (unmatchedValue instanceof List<?> unmatched && !unmatched.isEmpty()) {
            List<String> names = new ArrayList<>();
            for (Object value : unmatched) {
                names.add(String.valueOf(value));
            }
            return Result.error("未找到学生账号：" + String.join("、", names));
        }
        Object matchedValue = parsed.get("matched");
        if (matchedValue instanceof List<?> matched) {
            List<Long> ids = new ArrayList<>();
            for (Object value : matched) {
                if (value instanceof Map<?, ?> row) {
                    Long id = longValue(row.get("id"));
                    if (id != null) {
                        ids.add(id);
                    }
                }
            }
            if (!ids.isEmpty()) {
                for (User user : userMapper.selectBatchIds(ids)) {
                    recipients.put(user.getId(), user);
                }
            }
        }
        return null;
    }

    private Map<Long, User> usersById(Collection<Long> ids) {
        Map<Long, User> users = new HashMap<>();
        if (ids == null || ids.isEmpty()) {
            return users;
        }
        for (User user : userMapper.selectBatchIds(ids)) {
            users.put(user.getId(), user);
        }
        return users;
    }

    private List<Map<String, Object>> ledgerItems(List<Message> rows) {
        Set<Long> userIds = new HashSet<>();
        for (Message message : rows) {
            if (message.getSenderId() != null) {
                userIds.add(message.getSenderId());
            }
            if (message.getReceiverId() != null) {
                userIds.add(message.getReceiverId());
            }
        }
        Map<Long, User> users = usersById(userIds);
        List<Map<String, Object>> items = new ArrayList<>();
        for (Message message : rows) {
            User sender = message.getSenderId() == null ? null : users.get(message.getSenderId());
            User receiver = message.getReceiverId() == null ? null : users.get(message.getReceiverId());
            String bizType = messageCenterService.effectiveBizType(message);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", message.getId());
            item.put("senderId", message.getSenderId());
            item.put("senderName", sender == null ? "系统" : messageCenterService.displayName(sender));
            item.put("receiverId", message.getReceiverId());
            item.put("receiverName", receiver == null ? "" : messageCenterService.displayName(receiver));
            item.put("receiverUsername", receiver == null ? "" : receiver.getUsername());
            item.put("title", message.getTitle());
            item.put("content", message.getContent());
            item.put("isRead", message.getIsRead());
            item.put("readTime", messageCenterService.timeText(message.getReadTime()));
            item.put("createTime", messageCenterService.timeText(message.getCreateTime()));
            item.put("templateId", message.getTemplateId());
            item.put("bizType", bizType);
            item.put("bizTypeLabel", messageCenterService.bizTypeLabel(bizType));
            item.put("bizName", message.getBizName());
            item.put("linkType", message.getLinkType());
            item.put("linkId", message.getLinkId());
            items.add(item);
        }
        return items;
    }

    private QueryWrapper<Message> ledgerFilter(String keyword, String bizType, Integer read, Long receiverId) {
        QueryWrapper<Message> wrapper = new QueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            List<User> matchedUsers = userMapper.selectList(new QueryWrapper<User>()
                    .select("id")
                    .and(q -> q.like("username", kw).or().like("real_name", kw)));
            Set<Long> matchedIds = new HashSet<>();
            for (User user : matchedUsers) {
                matchedIds.add(user.getId());
            }
            wrapper.and(q -> {
                q.like("title", kw).or().like("content", kw).or().like("biz_name", kw);
                if (!matchedIds.isEmpty()) {
                    q.or().in("receiver_id", matchedIds);
                }
            });
        }
        if (bizType != null && !bizType.isBlank()) {
            if ("system".equals(bizType.trim())) {
                wrapper.and(q -> q.eq("biz_type", "system").or().isNull("biz_type"));
            } else {
                wrapper.eq("biz_type", bizType.trim());
            }
        }
        if (read != null) {
            wrapper.eq("is_read", read);
        }
        if (receiverId != null) {
            wrapper.eq("receiver_id", receiverId);
        }
        return wrapper;
    }

    private void applyLedgerOrder(QueryWrapper<Message> wrapper, String sort) {
        String key = sort == null ? "" : sort.trim();
        if ("time_asc".equals(key)) {
            wrapper.orderByAsc("create_time").orderByAsc("id");
        } else if ("read_asc".equals(key)) {
            wrapper.orderByAsc("is_read").orderByDesc("create_time").orderByDesc("id");
        } else if ("read_desc".equals(key)) {
            wrapper.orderByDesc("is_read").orderByDesc("create_time").orderByDesc("id");
        } else if ("biz_type".equals(key)) {
            wrapper.orderByAsc("biz_type").orderByDesc("create_time").orderByDesc("id");
        } else {
            wrapper.orderByDesc("create_time").orderByDesc("id");
        }
    }

    private String csvLine(Object... values) {
        List<String> cells = new ArrayList<>();
        for (Object value : values) {
            String text = value == null ? "" : String.valueOf(value);
            cells.add("\"" + text.replace("\"", "\"\"").replace("\r\n", "\n").replace('\r', '\n') + "\"");
        }
        return String.join(",", cells);
    }

    private Result requireStaff(LoginSessionRegistry.SessionUser me) {
        if (me == null) {
            return Result.error("请先登录");
        }
        if (!"teacher".equals(me.role()) && !"admin".equals(me.role())) {
            return Result.error("只有老师能操作");
        }
        return null;
    }

    private String text(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    private Long longValue(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        String text = String.valueOf(value).trim();
        if (text.isEmpty()) {
            return null;
        }
        try {
            return Long.valueOf(text);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private boolean boolValue(Object value) {
        if (value instanceof Boolean flag) {
            return flag;
        }
        if (value instanceof Number number) {
            return number.intValue() != 0;
        }
        if (value == null) {
            return false;
        }
        String text = String.valueOf(value).trim();
        return "true".equalsIgnoreCase(text) || "1".equals(text);
    }
}
