package com.asher.haiwu.shop.support;

import com.asher.haiwu.shop.vo.TimelineNodeVO;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 订单时间轴（API接口文档.md §4.2.10）。
 *
 * <p>三条硬约束：
 * <ul>
 *   <li>{@code nodeCode} 是 v2 §1.8 的**十二值**，不得新增、不得改写含义。{@code refunded} 不在其中，
 *       所以「积分是否已回补」只能另找判据（§5.6 用 Redis 键 {@code points:refund:{orderNo}}）。</li>
 *   <li>同 {@code nodeCode} **幂等：只更新不追加**。催发货 {@code remind_ship} 同日重复只刷新时间，
 *       不会堆出一串节点。</li>
 *   <li>{@code currentIdx} 由前端取 {@code isDone=true} 的最大 {@code sortOrder}，所以
 *       {@code sortOrder} 必须稳定——这里写成常量表，不按插入顺序编号。</li>
 * </ul>
 *
 * <p><b>为什么初始时间轴要带未完成节点</b>：{@code isDone=false} 的节点就是「尚未发生」的展示位，
 * 前端详情页直接按数组渲染步骤条（{@code OrderDetail.vue}），缺了它们用户只看到一个孤零零的
 * 「提交订单」。所以建单时铺满正向路径，状态推进时把对应节点置为已完成。
 *
 * <p>{@code sortOrder} 里 {@code remind_ship} 排在 {@code completed} 之后：它是旁支动作而不是
 * 主流程的一步，若插在中间，催单一次就会把 {@code currentIdx} 推到流程末端。
 */
@Component
@RequiredArgsConstructor
public class TimelineSupport {

    public static final String SUBMIT = "submit";
    public static final String PAY = "pay";
    public static final String PREPARING = "preparing";
    public static final String OUTBOUND = "outbound";
    public static final String TRANSPORT = "transport";
    public static final String DELIVERING = "delivering";
    public static final String RECEIVED = "received";
    public static final String COMPLETED = "completed";
    public static final String TIMEOUT_CLOSE = "timeout_close";
    public static final String CANCELLED = "cancelled";
    public static final String REFUND = "refund";
    public static final String REMIND_SHIP = "remind_ship";

    public static final String OPERATOR_USER = "user";
    public static final String OPERATOR_SYSTEM = "system";
    public static final String OPERATOR_SHOP = "shop";
    public static final String OPERATOR_ADMIN = "admin";

    private static final String REMIND_SHIP_REMARK = "已通知仓库优先处理";

    /** 正向主流程，顺序即 {@code sortOrder}。 */
    private static final List<NodeDef> FORWARD = List.of(
        new NodeDef(SUBMIT, "提交订单", 1),
        new NodeDef(PAY, "支付成功", 2),
        new NodeDef(PREPARING, "商家备货", 3),
        new NodeDef(OUTBOUND, "仓库出库", 4),
        new NodeDef(TRANSPORT, "运输中", 5),
        new NodeDef(DELIVERING, "派送中", 6),
        new NodeDef(RECEIVED, "确认收货", 7),
        new NodeDef(COMPLETED, "交易完成", 8));

    /** 旁支与终态节点：只在真的发生时出现，不预铺。 */
    private static final List<NodeDef> SIDE = List.of(
        new NodeDef(REMIND_SHIP, "催发货", 9),
        new NodeDef(CANCELLED, "订单取消", 10),
        new NodeDef(TIMEOUT_CLOSE, "超时关闭", 10),
        new NodeDef(REFUND, "退款", 11));

    private final JsonSupport jsonSupport;

    /** 建单时的时间轴：正向路径铺满，只有 {@code submit} 已完成。 */
    public String initial() {
        LocalDateTime now = LocalDateTime.now();
        List<TimelineNodeVO> nodes = new ArrayList<>(FORWARD.size());
        for (NodeDef def : FORWARD) {
            nodes.add(node(def, SUBMIT.equals(def.code()), now, OPERATOR_USER, null));
        }
        return jsonSupport.write(nodes);
    }

    /**
     * 把某节点置为已完成；节点不存在则按 {@link #SIDE} 的排序追加。
     *
     * <p>同 {@code nodeCode} 已存在时**覆盖** {@code happenedAt}/{@code operatorType}/{@code remark}，
     * 不新增一行——这就是「幂等只更新不追加」。
     */
    public String markDone(String timelineJson, String nodeCode, String operatorType, String remark) {
        List<TimelineNodeVO> nodes = parse(timelineJson);
        LocalDateTime now = LocalDateTime.now();
        for (TimelineNodeVO node : nodes) {
            if (nodeCode.equals(node.getNodeCode())) {
                node.setIsDone(Boolean.TRUE);
                node.setHappenedAt(now);
                node.setOperatorType(operatorType);
                if (remark != null) {
                    node.setRemark(remark);
                }
                return jsonSupport.write(nodes);
            }
        }
        NodeDef def = defOf(nodeCode);
        nodes.add(node(def, true, now, operatorType, remark));
        nodes.sort(java.util.Comparator.comparing(TimelineNodeVO::getSortOrder));
        return jsonSupport.write(nodes);
    }

    /**
     * 催发货：{@code remind_ship} 同日重复只刷新时间，跨日再点会刷新同一条节点的时间（不追加）。
     *
     * <p>文档要求「同日重复催单只更新不追加」，节点本身也是幂等的，所以跨日同样只更新——
     * 多堆一个同 {@code nodeCode} 的节点会破坏 {@code currentIdx} 的取值语义。
     */
    public String markRemindShip(String timelineJson) {
        List<TimelineNodeVO> nodes = parse(timelineJson);
        LocalDateTime now = LocalDateTime.now();
        for (TimelineNodeVO node : nodes) {
            if (REMIND_SHIP.equals(node.getNodeCode())) {
                node.setIsDone(Boolean.TRUE);
                node.setHappenedAt(now);
                node.setOperatorType(OPERATOR_USER);
                node.setRemark(REMIND_SHIP_REMARK);
                return jsonSupport.write(nodes);
            }
        }
        NodeDef def = defOf(REMIND_SHIP);
        nodes.add(node(def, true, now, OPERATOR_USER, REMIND_SHIP_REMARK));
        nodes.sort(java.util.Comparator.comparing(TimelineNodeVO::getSortOrder));
        return jsonSupport.write(nodes);
    }

    /** 关闭订单（取消/超时）时，把尚未发生的正向节点删掉，避免详情页还显示「待发货」。 */
    public String closeForwardPending(String timelineJson) {
        List<TimelineNodeVO> nodes = parse(timelineJson);
        nodes.removeIf(node -> !Boolean.TRUE.equals(node.getIsDone()) && isForward(node.getNodeCode()));
        return jsonSupport.write(nodes);
    }

    public List<TimelineNodeVO> parse(String timelineJson) {
        return new ArrayList<>(jsonSupport.readList(timelineJson, TimelineNodeVO.class));
    }

    private static boolean isForward(String nodeCode) {
        return FORWARD.stream().anyMatch(def -> def.code.equals(nodeCode));
    }

    private static NodeDef defOf(String nodeCode) {
        return SIDE.stream().filter(def -> def.code.equals(nodeCode)).findFirst()
            .or(() -> FORWARD.stream().filter(def -> def.code.equals(nodeCode)).findFirst())
            .orElseThrow(() -> new IllegalArgumentException("未知时间轴节点：" + nodeCode));
    }

    private static TimelineNodeVO node(NodeDef def, boolean done, LocalDateTime at, String operatorType, String remark) {
        TimelineNodeVO node = new TimelineNodeVO();
        node.setNodeCode(def.code);
        node.setNodeLabel(def.label);
        node.setIsDone(done);
        node.setHappenedAt(done ? at : null);
        node.setOperatorType(operatorType);
        node.setSortOrder(def.order);
        node.setRemark(remark);
        return node;
    }

    /** 仅用于「今天是否已催过单」这类判断；目前催单不区分日期，保留给对账任务。 */
    public static boolean happenedToday(TimelineNodeVO node) {
        return node.getHappenedAt() != null && node.getHappenedAt().toLocalDate().equals(LocalDate.now());
    }

    private record NodeDef(String code, String label, int order) {
    }
}
