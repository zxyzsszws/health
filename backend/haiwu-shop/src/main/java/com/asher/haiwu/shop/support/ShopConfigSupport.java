package com.asher.haiwu.shop.support;

import java.math.BigDecimal;

/**
 * 商城业务阈值常量（API接口文档.md §1.5 / §3.1）。
 *
 * <p><b>为什么是常量而不是读 SYS_CONFIG</b>：这 9 个键的归属服务是 {@code haiwu_user}
 * （路线 §2.3），shop 的数据源只有 {@code haiwu_shop}，直连 {@code haiwu_user.SYS_CONFIG}
 * 违反跨库铁律；而 §2.3 定的 Caffeine 快照 + Redis {@code sysconfig:version} 失效广播需要一条
 * 新的跨服务读链路，§5.2 的调用矩阵是封闭清单，P1 不开这个口子。
 *
 * <p>因此 P1 把值固化为常量，与 {@code mysql/init/01_user.sql} 的 17 键种子**逐值对齐**
 * （{@code SysConfigPublicAppService} 的 fallback 也是同一批数）。P5 接入配置中心时只替换本类的
 * 取值来源，调用方不变。改这里必须同步改种子，否则前后端看到的两套阈值会打架。
 */
public final class ShopConfigSupport {

    private ShopConfigSupport() {
    }

    /** 满额包邮门槛（元） */
    public static final BigDecimal FREE_SHIPPING_THRESHOLD = new BigDecimal("199");
    /** 未达门槛的基础运费（元） */
    public static final BigDecimal BASE_FREIGHT_AMOUNT = new BigDecimal("8");
    /** 次晨达加价（元） */
    public static final BigDecimal DELIVERY_MORNING_EXTRA_FEE = new BigDecimal("12");
    /** 低库存阈值（件） */
    public static final int LOW_STOCK_THRESHOLD = 50;
    /** 购物车行数上限 */
    public static final int CART_MAX_LINES = 50;
    /** 订单支付保留时长（分钟） */
    public static final int ORDER_HOLD_MINUTES = 30;
    /** 积分抵扣起用门槛（分） */
    public static final int POINTS_DEDUCT_MIN_POINTS = 200;
    /** 单笔积分抵扣上限（元） */
    public static final BigDecimal POINTS_DEDUCT_MAX_AMOUNT = new BigDecimal("2.00");
    /** 积分兑换比例：1 元 = 100 分 */
    public static final int POINTS_PER_YUAN = 100;

    /** 单笔最多可用积分数（由上限金额换算） */
    public static final int POINTS_DEDUCT_MAX_POINTS =
        POINTS_DEDUCT_MAX_AMOUNT.multiply(BigDecimal.valueOf(POINTS_PER_YUAN)).intValue();

    /** 单行数量上限（与 CART_ITEM / ORDER_ITEM 的 CHECK 一致） */
    public static final int MAX_LINE_QUANTITY = 999;

    /** 买家备注上限（{@code ORDER_MAIN.remark varchar(60)}） */
    public static final int REMARK_MAX_LENGTH = 60;

    /** 首页主推条数上限（§4.2.2 {@code limit} 1–12） */
    public static final int RECOMMEND_MAX_LIMIT = 12;

    /** 配送方式白名单（DB 有 CHECK，这里只做请求侧校验用） */
    public static final String DELIVERY_EXPRESS = "express";
    public static final String DELIVERY_MORNING = "morning";
    public static final String DELIVERY_PICKUP = "pickup";

    /**
     * 配送时段白名单：DB 无 CHECK（§1.7 要求接口层自带白名单），取值取自
     * {@code frontend/src/views/order/Checkout.vue} 的 {@code slots} 常量。
     */
    public static final java.util.List<String> DELIVERY_SLOTS = java.util.List.of(
        "今日 18-20 时", "明日 9-13 时", "明日 18-21 时");

    /** 支付方式白名单（{@code PAYMENT.pay_type} CHECK 四值） */
    public static final java.util.List<String> PAY_TYPES =
        java.util.List.of("wechat", "alipay", "huabei", "balance");

    /** 订单状态白名单（{@code ORDER_MAIN.status} CHECK 五值） */
    public static final java.util.List<String> ORDER_STATUSES =
        java.util.List.of("pending_pay", "pending_ship", "pending_recv", "completed", "closed");

    /** 商品排序白名单（§4.2.1） */
    public static final java.util.List<String> PRODUCT_SORTS =
        java.util.List.of("composite", "sales", "priceAsc", "priceDesc", "newest");

    /**
     * 首页运营位（§4.2.2），源 {@code SYS_CONFIG.home_config_json}——同样落在 {@code haiwu_user}，
     * shop 读不到，所以照 §3.1 种子逐字镜像一份。
     *
     * <p>{@code quickEntries} 是前端约定的字符串而非 DB 枚举，对应的跳转路由由前端持有；
     * {@code categoryIds} 是裸数字逻辑引用，下发前仍要按 {@code PRODUCT_CATEGORY} 过滤。
     */
    public static final java.util.List<String> HOME_QUICK_ENTRIES =
        java.util.List.of("tongue", "blood-pressure", "tea", "moxa");

    /** 首页楼层：{@code title} + 分类 ID（{@code Long}，下发转字符串由 §1.4 序列化器完成）。 */
    public static final java.util.List<HomeFloor> HOME_FLOORS = java.util.List.of(
        new HomeFloor("当季食养", java.util.List.of(1L, 4L)),
        new HomeFloor("家用监测", java.util.List.of(5L)));

    /** 首页楼层定义（与 {@code home_config_json} 的 {@code floors[]} 同形）。 */
    public record HomeFloor(String title, java.util.List<Long> categoryIds) {
    }
}
