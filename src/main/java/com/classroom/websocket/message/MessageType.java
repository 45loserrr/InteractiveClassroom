package com.classroom.websocket.message;

/**
 * WebSocket 消息类型常量。
 *
 * <p>与 {@code docs/04-接口契约模板.md §8}、{@code docs/05-系统设计文档.md §5.2} 完全对应。
 * 消息体字段一旦定下就是契约：新增字段允许，删除/改名必须先改文档并通知 M2/M5。
 *
 * @author M4 实时服务
 */
public final class MessageType {

    /** 学生签到成功 → 全房间 */
    public static final String CHECKIN = "CHECKIN";
    /** 教师发布题目 → 全房间 */
    public static final String EXERCISE_PUBLISHED = "EXERCISE_PUBLISHED";
    /** 学生交卷 → 教师端与大屏 */
    public static final String ANSWER_SUBMITTED = "ANSWER_SUBMITTED";
    /** 教师发起抢答 → 全房间 */
    public static final String RACE_STARTED = "RACE_STARTED";
    /** 首个抢答成功 → 全房间（只允许一条） */
    public static final String RACE_FIRST = "RACE_FIRST";
    /** 弹幕（P1，本期不实现） */
    public static final String DANMU = "DANMU";
    /** 课堂结束 → 全房间 */
    public static final String CLASS_CLOSED = "CLASS_CLOSED";

    private MessageType() {
    }
}
