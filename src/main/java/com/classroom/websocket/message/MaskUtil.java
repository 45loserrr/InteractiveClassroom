package com.classroom.websocket.message;

/**
 * 姓名脱敏工具：大屏/广播场景中「张明」→「张*」，「张三丰」→「张*丰」。
 *
 * <p>与 M3 名单接口的脱敏口径保持一致（docs/04 §3.2）。
 * 放在 websocket 包内，M4 不需要改 M3 的 utils 包即可自给自足。
 *
 * @author M4 实时服务
 */
public final class MaskUtil {

    private MaskUtil() {
    }

    public static String mask(String realName) {
        if (realName == null || realName.isBlank()) {
            return "";
        }
        String name = realName.trim();
        int len = name.length();
        if (len == 1) {
            return name + "*";
        }
        if (len == 2) {
            return name.charAt(0) + "*";
        }
        // 三字及以上：保留首尾，中间统一一个 *
        return name.charAt(0) + "*" + name.charAt(len - 1);
    }
}
