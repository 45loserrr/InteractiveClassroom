package com.classroom.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.classroom.common.Result;
import com.classroom.entity.Message;
import com.classroom.entity.Notice;
import com.classroom.entity.User;
import com.classroom.mapper.MessageMapper;
import com.classroom.mapper.NoticeMapper;
import com.classroom.mapper.UserMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class NoticeService {

    private final NoticeMapper noticeMapper;
    private final MessageMapper messageMapper;
    private final UserMapper userMapper;
    private final MessageCenterService messageCenterService;

    public NoticeService(NoticeMapper noticeMapper, MessageMapper messageMapper,
                         UserMapper userMapper, MessageCenterService messageCenterService) {
        this.noticeMapper = noticeMapper;
        this.messageMapper = messageMapper;
        this.userMapper = userMapper;
        this.messageCenterService = messageCenterService;
    }

    @Transactional(rollbackFor = Exception.class)
    public Result publish(Long id) {
        Notice notice = noticeMapper.selectById(id);
        if (notice == null) {
            return Result.error("通告不存在");
        }
        LocalDateTime now = LocalDateTime.now();
        if (notice.getExpireTime() != null && !notice.getExpireTime().isAfter(now)) {
            return Result.error("通告已过期，请先调整过期时间");
        }
        boolean wasPublished = notice.getStatus() != null && notice.getStatus() == 1;
        notice.setStatus(1);
        if (!wasPublished || notice.getPublishTime() == null) {
            notice.setPublishTime(now);
        }
        notice.setUpdateTime(now);
        noticeMapper.updateById(notice);
        List<User> recipients = recipients(notice.getAudience());
        Set<Long> alreadySent = new HashSet<>();
        List<Message> linked = messageMapper.selectList(new QueryWrapper<Message>()
                .select("receiver_id")
                .eq("link_type", "notice")
                .eq("link_id", notice.getId())
                .eq("biz_type", "notice"));
        for (Message message : linked) {
            if (message.getReceiverId() != null) {
                alreadySent.add(message.getReceiverId());
            }
        }
        String title = notice.getTitle();
        if (title.length() > 100) {
            title = title.substring(0, 99) + "…";
        }
        List<Message> pending = new ArrayList<>();
        Set<Long> receivers = new HashSet<>();
        for (User receiver : recipients) {
            if (alreadySent.contains(receiver.getId())) {
                continue;
            }
            Message message = new Message();
            message.setSenderId(notice.getCreatorId());
            message.setReceiverId(receiver.getId());
            message.setTitle(title);
            message.setContent(notice.getContent());
            message.setIsRead(0);
            message.setCreateTime(now);
            message.setTemplateId(null);
            message.setBizType("notice");
            message.setBizName("公告");
            message.setLinkType("notice");
            message.setLinkId(notice.getId());
            message.setReadTime(null);
            pending.add(message);
            receivers.add(receiver.getId());
        }
        for (Message message : pending) {
            messageMapper.insert(message);
        }
        if (!pending.isEmpty()) {
            messageCenterService.evictAllUnread(receivers);
            messageCenterService.evictStats();
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("noticeId", notice.getId());
        data.put("sent", pending.size());
        data.put("skipped", alreadySent.size());
        data.put("total", recipients.size());
        String text = pending.isEmpty() ? "通告已发布，没有需要新增的通知" : "已发布，送达 " + pending.size() + " 人";
        return Result.ok(text, data);
    }

    @Transactional(rollbackFor = Exception.class)
    public Result withdraw(Long id) {
        Notice notice = noticeMapper.selectById(id);
        if (notice == null) {
            return Result.error("通告不存在");
        }
        if (notice.getStatus() == null || notice.getStatus() != 1) {
            return Result.error("通告未发布");
        }
        notice.setStatus(2);
        notice.setUpdateTime(LocalDateTime.now());
        noticeMapper.updateById(notice);
        return Result.ok("已撤回", null);
    }

    @Transactional(rollbackFor = Exception.class)
    public Result delete(Long id) {
        Notice notice = noticeMapper.selectById(id);
        if (notice == null) {
            return Result.error("通告不存在");
        }
        List<Message> linked = messageMapper.selectList(new QueryWrapper<Message>()
                .select("id", "receiver_id")
                .eq("link_type", "notice")
                .eq("link_id", id)
                .eq("biz_type", "notice"));
        if (!linked.isEmpty()) {
            Set<Long> receivers = new HashSet<>();
            for (Message message : linked) {
                if (message.getReceiverId() != null) {
                    receivers.add(message.getReceiverId());
                }
            }
            messageMapper.delete(new QueryWrapper<Message>()
                    .eq("link_type", "notice")
                    .eq("link_id", id)
                    .eq("biz_type", "notice"));
            messageCenterService.evictAllUnread(receivers);
            messageCenterService.evictStats();
        }
        noticeMapper.deleteById(id);
        return Result.ok("已删除", null);
    }

    public List<User> recipients(String audience) {
        QueryWrapper<User> wrapper = new QueryWrapper<User>().eq("status", 1);
        if ("student".equals(audience)) {
            wrapper.eq("role", "student");
        } else if ("teacher".equals(audience)) {
            wrapper.in("role", List.of("teacher", "admin"));
        } else if ("all".equals(audience)) {
            wrapper.in("role", List.of("student", "teacher", "admin"));
        } else {
            wrapper.in("role", List.of("student", "teacher", "admin"));
        }
        wrapper.orderByAsc("id");
        return userMapper.selectList(wrapper);
    }
}
