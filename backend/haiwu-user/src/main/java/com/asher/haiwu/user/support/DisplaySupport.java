package com.asher.haiwu.user.support;

/**
 * 展示层文本工具：脱敏与昵称首字母（API接口文档.md §1.10 / §5.3）。
 *
 * <p>{@code initials} 由**服务端**生成（§8.2 要求前端删掉自己的计算），规则取昵称首字符
 * 大写；中文昵称取不到字母时直接返回首字，前端按整字渲染圆形头像。
 */
public final class DisplaySupport {

    private DisplaySupport() {
    }

    /** {@code 13812346620 -> 138****6620}；null / 非 11 位原样返回（脏数据不炸接口）。 */
    public static String maskPhone(String phone) {
        if (phone == null || phone.length() != 11) {
            return phone;
        }
        return phone.substring(0, 3) + "****" + phone.substring(7);
    }

    /** 昵称首字母/首字，空昵称返回空串（前端渲染占位）。 */
    public static String initials(String nickname) {
        if (nickname == null || nickname.isBlank()) {
            return "";
        }
        String trimmed = nickname.trim();
        char first = trimmed.charAt(0);
        return String.valueOf(Character.toUpperCase(first));
    }
}
