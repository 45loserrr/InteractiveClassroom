package com.classroom.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public final class LoginSecuritySupport {

    private static final Pattern IP_TOKEN = Pattern.compile("^[0-9a-fA-F:.*]+$");
    private static final int MAX_WHITELIST_LENGTH = 255;

    private LoginSecuritySupport() {
    }

    public static String normalizeIp(String raw) {
        if (raw == null) {
            return "";
        }
        String ip = raw.trim();
        if (ip.startsWith("[") && ip.contains("]")) {
            ip = ip.substring(1, ip.indexOf(']'));
        }
        int zone = ip.indexOf('%');
        if (zone > 0) {
            ip = ip.substring(0, zone);
        }
        String lower = ip.toLowerCase(Locale.ROOT);
        if (lower.startsWith("::ffff:")) {
            ip = ip.substring(7);
            lower = ip.toLowerCase(Locale.ROOT);
        }
        if (lower.equals("::1") || lower.equals("0:0:0:0:0:0:0:1")) {
            return "127.0.0.1";
        }
        return ip;
    }

    public static List<String> whitelistTokens(String raw) {
        List<String> tokens = new ArrayList<>();
        if (raw == null) {
            return tokens;
        }
        for (String part : raw.split("[,，;；\\s]+")) {
            String token = part.trim();
            if (!token.isEmpty()) {
                tokens.add(token);
            }
        }
        return tokens;
    }

    public static String whitelistError(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        List<String> tokens = whitelistTokens(raw);
        if (tokens.isEmpty()) {
            return null;
        }
        for (String token : tokens) {
            if ("localhost".equalsIgnoreCase(token)) {
                continue;
            }
            if (token.length() > 64 || !IP_TOKEN.matcher(token).matches()) {
                return "登录白名单格式不正确，请填写 IP、IP 前缀（如 192.168.*）或 localhost，多个地址用逗号分隔";
            }
        }
        if (String.join(",", tokens).length() > MAX_WHITELIST_LENGTH) {
            return "登录白名单不能超过 255 个字符";
        }
        return null;
    }

    public static String normalizeWhitelist(String raw) {
        List<String> tokens = whitelistTokens(raw);
        return tokens.isEmpty() ? null : String.join(",", tokens);
    }

    public static boolean allows(String whitelist, String ip) {
        List<String> tokens = whitelistTokens(whitelist);
        if (tokens.isEmpty()) {
            return true;
        }
        String address = normalizeIp(ip);
        if (address.isEmpty()) {
            return false;
        }
        for (String token : tokens) {
            if ("*".equals(token)) {
                return true;
            }
            if ("localhost".equalsIgnoreCase(token)) {
                if ("127.0.0.1".equals(address) || "::1".equals(address) || "0:0:0:0:0:0:0:1".equals(address)) {
                    return true;
                }
                continue;
            }
            if (token.indexOf('*') >= 0) {
                if (wildcardMatches(token, address)) {
                    return true;
                }
            } else if (token.equalsIgnoreCase(address)) {
                return true;
            }
        }
        return false;
    }

    private static boolean wildcardMatches(String token, String address) {
        StringBuilder regex = new StringBuilder("^");
        for (int i = 0; i < token.length(); i++) {
            char c = token.charAt(i);
            if (c == '*') {
                regex.append(".*");
            } else if ("\\.[]{}()+-^$|?".indexOf(c) >= 0) {
                regex.append('\\').append(c);
            } else {
                regex.append(c);
            }
        }
        regex.append('$');
        return Pattern.compile(regex.toString(), Pattern.CASE_INSENSITIVE).matcher(address).matches();
    }

    public static String describeDevice(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return "未知设备";
        }
        String lower = userAgent.trim().toLowerCase(Locale.ROOT);
        String os;
        if (lower.contains("windows")) {
            os = "Windows";
        } else if (lower.contains("android")) {
            os = "Android";
        } else if (lower.contains("iphone") || lower.contains("ipad") || lower.contains("ipod") || lower.contains("ios")) {
            os = "iOS";
        } else if (lower.contains("mac os x") || lower.contains("macintosh")) {
            os = "macOS";
        } else if (lower.contains("linux")) {
            os = "Linux";
        } else {
            os = "未知系统";
        }
        String browser;
        if (lower.contains("miniprogram")) {
            browser = "小程序";
        } else if (lower.contains("micromessenger")) {
            browser = "微信";
        } else if (lower.contains("edg/") || lower.contains("edge/")) {
            browser = "Edge";
        } else if (lower.contains("opr/") || lower.contains("opera")) {
            browser = "Opera";
        } else if (lower.contains("firefox/") || lower.contains("fxios/")) {
            browser = "Firefox";
        } else if (lower.contains("chrome/") || lower.contains("crios/")) {
            browser = "Chrome";
        } else if (lower.contains("safari/")) {
            browser = "Safari";
        } else if (lower.contains("curl/")) {
            browser = "curl";
        } else if (lower.contains("postmanruntime")) {
            browser = "Postman";
        } else if (lower.contains("okhttp") || lower.contains("java/") || lower.contains("python-requests") || lower.contains("axios/")) {
            browser = "程序客户端";
        } else {
            browser = "未知浏览器";
        }
        String device = browser + " · " + os;
        return device.length() > 255 ? device.substring(0, 255) : device;
    }

    public static String locate(String rawIp) {
        String address = normalizeIp(rawIp);
        if (address.isEmpty() || address.startsWith("127.")) {
            return "本地";
        }
        String lower = address.toLowerCase(Locale.ROOT);
        String[] parts = address.split("\\.");
        if (parts.length == 4) {
            try {
                int first = Integer.parseInt(parts[0]);
                int second = Integer.parseInt(parts[1]);
                if (first == 10 || first == 127) {
                    return "局域网";
                }
                if (first == 192 && second == 168) {
                    return "局域网";
                }
                if (first == 172 && second >= 16 && second <= 31) {
                    return "局域网";
                }
                if (first == 169 && second == 254) {
                    return "局域网";
                }
            } catch (NumberFormatException ignored) {
                return "外部网络";
            }
            return "外部网络";
        }
        if (lower.startsWith("fc") || lower.startsWith("fd") || lower.startsWith("fe80")) {
            return "局域网";
        }
        return "外部网络";
    }
}
