package com.asher.haiwu.gateway.auth;

import java.util.regex.Pattern;

/**
 * {@code Method:/path} 形态的白名单匹配：{@code *} 匹配单个路径段，{@code **} 匹配任意段。
 *
 * <p>不用 Spring 的 {@code AntPathMatcher}：它放在 {@code spring-core} 里但语义是「路径」而非
 * 「方法 + 路径」，这里自己编译成正则，行为明确且与 §2.3 表格一一对应。
 */
public final class WhitelistMatcher {

    private final String method;
    private final Pattern pathPattern;

    private WhitelistMatcher(String method, Pattern pathPattern) {
        this.method = method;
        this.pathPattern = pathPattern;
    }

    public static WhitelistMatcher compile(String rule) {
        int split = rule.indexOf(':');
        if (split <= 0) {
            throw new IllegalArgumentException("免鉴权白名单项格式应为 METHOD:/path，实际为 " + rule);
        }
        String method = rule.substring(0, split).trim().toUpperCase();
        String path = rule.substring(split + 1).trim();
        return new WhitelistMatcher(method, Pattern.compile(toRegex(path)));
    }

    public boolean matches(String method, String path) {
        // mine 是本人接口，不能被公开详情的单段通配符意外放行。
        if (path.equals("/api/v1/community/community-post/mine")) return false;
        return this.method.equalsIgnoreCase(method) && pathPattern.matcher(path).matches();
    }

    private static String toRegex(String path) {
        StringBuilder regex = new StringBuilder("^");
        int i = 0;
        while (i < path.length()) {
            char c = path.charAt(i);
            if (c == '*') {
                boolean doubleStar = i + 1 < path.length() && path.charAt(i + 1) == '*';
                if (doubleStar) {
                    regex.append(".*");
                    i += 2;
                } else {
                    regex.append("[^/]*");
                    i += 1;
                }
                continue;
            }
            if ("\\.[]{}()+-^$|?".indexOf(c) >= 0) {
                regex.append('\\');
            }
            regex.append(c);
            i++;
        }
        return regex.append('$').toString();
    }
}
