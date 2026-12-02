package com.classroom.websocket.message;

import java.util.List;
import java.util.Map;

/**
 * 发题推送的强类型载荷（第 2 周）。
 *
 * <p>字段严格对应 {@code docs/04-接口契约模板.md §8} 的 EXERCISE_PUBLISHED：
 * exerciseId, type, stem, options, durationSeconds。本类只存在于 websocket 包，
 * M4 不依赖 M3 的 DTO 类型，避免跨模块耦合；M3 传入 Map 或 POJO 都能适配。
 *
 * @param exerciseId      题目 ID
 * @param type            题型（single / multiple / judge 等，由 M3 定义）
 * @param stem            题干
 * @param options         选项列表（每项可为字符串或 {key,text} Map）
 * @param durationSeconds 答题倒计时秒数
 * @author M4 实时服务
 */
public record ExercisePayload(
        long exerciseId,
        String type,
        String stem,
        List<?> options,
        int durationSeconds) {

    /** 把载荷转成有序 Map，供 WsMessage.payload(...) 链式构造。 */
    public Map<String, Object> toMap() {
        return Map.of(
                "exerciseId", exerciseId,
                "type", type == null ? "" : type,
                "stem", stem == null ? "" : stem,
                "options", options == null ? List.of() : options,
                "durationSeconds", durationSeconds);
    }
}
