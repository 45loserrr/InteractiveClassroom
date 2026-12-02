package com.classroom.websocket.message;

import java.util.Map;

/**
 * 交卷推送的强类型载荷（第 2 周）。
 *
 * <p>字段严格对应 {@code docs/04-接口契约模板.md §8} 的 ANSWER_SUBMITTED：
 * exerciseId, submittedCount, totalStudents。只推教师端与大屏（/teacher 子频道）。
 *
 * @param exerciseId      题目 ID
 * @param submittedCount  已交卷人数
 * @param totalStudents   应到人数
 * @author M4 实时服务
 */
public record AnswerPayload(
        long exerciseId,
        int submittedCount,
        int totalStudents) {

    public Map<String, Object> toMap() {
        return Map.of(
                "exerciseId", exerciseId,
                "submittedCount", submittedCount,
                "totalStudents", totalStudents);
    }
}
