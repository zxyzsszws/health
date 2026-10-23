package com.asher.haiwu.shop.support;

/**
 * 展示层文本工具（API接口文档.md §1.10）。
 *
 * <p>订单详情里的收货人手机号**必须在服务端脱敏**，不靠前端遮蔽；快照写入用的是内部接口返回的
 * 明文（{@code AddressSnapshotVO.phone}），两者不冲突：一个进库，一个出接口。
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
}
