package com.asher.haiwu.shop.appservice;

import com.asher.haiwu.client.UserClient;
import com.asher.haiwu.client.dto.AddressSnapshotVO;
import com.asher.haiwu.client.dto.GrowthGrantRequest;
import com.asher.haiwu.client.dto.OrderCountVO;
import com.asher.haiwu.client.dto.PointBalanceVO;
import com.asher.haiwu.client.dto.PointsChangeRequest;
import com.asher.haiwu.client.dto.UserAvailabilityVO;
import com.asher.haiwu.common.api.ErrorCode;
import com.asher.haiwu.common.api.PageResult;
import com.asher.haiwu.common.exception.BizException;
import com.asher.haiwu.shop.dto.OrderCancelRequest;
import com.asher.haiwu.shop.dto.OrderCreateRequest;
import com.asher.haiwu.shop.dto.OrderPreviewRequest;
import com.asher.haiwu.shop.dto.OrderRemarkRequest;
import com.asher.haiwu.shop.entity.CartItem;
import com.asher.haiwu.shop.entity.OrderItem;
import com.asher.haiwu.shop.entity.OrderMain;
import com.asher.haiwu.shop.entity.Payment;
import com.asher.haiwu.shop.entity.Product;
import com.asher.haiwu.shop.entity.ProductSku;
import com.asher.haiwu.shop.entity.Shop;
import com.asher.haiwu.shop.mapper.OrderMainMapper;
import com.asher.haiwu.shop.mapper.PaymentMapper;
import com.asher.haiwu.shop.mapper.ProductSkuMapper;
import com.asher.haiwu.shop.service.CartItemService;
import com.asher.haiwu.shop.service.OrderItemService;
import com.asher.haiwu.shop.service.OrderMainService;
import com.asher.haiwu.shop.service.PaymentService;
import com.asher.haiwu.shop.service.ProductService;
import com.asher.haiwu.shop.service.ProductSkuService;
import com.asher.haiwu.shop.service.ShopService;
import com.asher.haiwu.shop.support.AmountSupport;
import com.asher.haiwu.shop.support.DisplaySupport;
import com.asher.haiwu.shop.support.JsonSupport;
import com.asher.haiwu.shop.support.OrderNoGenerator;
import com.asher.haiwu.shop.support.RedisIdempotency;
import com.asher.haiwu.shop.support.ShopConfigSupport;
import com.asher.haiwu.shop.support.TimelineSupport;
import com.asher.haiwu.shop.vo.AddressPreviewVO;
import com.asher.haiwu.shop.vo.DeliveryOptionVO;
import com.asher.haiwu.shop.vo.ExpressTrackVO;
import com.asher.haiwu.shop.vo.ExpressVO;
import com.asher.haiwu.shop.vo.InvalidItemVO;
import com.asher.haiwu.shop.vo.InvoiceVO;
import com.asher.haiwu.shop.vo.OrderActionsVO;
import com.asher.haiwu.shop.vo.OrderCardItemVO;
import com.asher.haiwu.shop.vo.OrderCardListVO;
import com.asher.haiwu.shop.vo.OrderCardVO;
import com.asher.haiwu.shop.vo.OrderCreateVO;
import com.asher.haiwu.shop.vo.OrderDetailItemVO;
import com.asher.haiwu.shop.vo.OrderDetailVO;
import com.asher.haiwu.shop.vo.OrderPreviewVO;
import com.asher.haiwu.shop.vo.OrderStatusCountVO;
import com.asher.haiwu.shop.vo.PaymentInfoVO;
import com.asher.haiwu.shop.vo.PointDeductVO;
import com.asher.haiwu.shop.vo.PreviewItemVO;
import com.asher.haiwu.shop.vo.PriceChangedVO;
import com.asher.haiwu.shop.vo.ReceiverVO;
import com.asher.haiwu.shop.vo.TimelineNodeVO;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import com.asher.haiwu.shop.config.HaiwuShopProperties;
import com.asher.haiwu.shop.support.OrderDelaySupport;
import com.asher.haiwu.shop.support.PointsMessagePublisher;
import io.seata.spring.annotation.GlobalTransactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 订单用例（API接口文档.md §4.2.6–§4.2.11），全部限本人。
 *
 * <p>三条跨用例的硬口径：
 * <ul>
 *   <li><b>金额唯一权威是 preview</b>（R8）：下单不信任前端传来的任何金额，只拿
 *       {@code expectedPayAmount} 做一致性比对（{@code 2009}），不等就把最新 preview 塞回
 *       {@code data}，前端据此重渲染而不是自己算差额。</li>
 *   <li><b>状态推进一律 CAS</b>：{@code UPDATE ... WHERE id=? AND status=?}，影响 0 行即
 *       {@code 2102}。这同时是并发防线与幂等防线——重复点「取消」第二次自然失败。</li>
 *   <li><b>库存与积分都是「先扣后补」</b>：下单即扣库存（§4.2.7），取消/超时回补（§4.2.11）。
 *       回补走 {@code restoreStock}，判定依据是 SQL 影响行数，不做先读后写。</li>
 * </ul>
 *
 * <p><b>事务边界（P5 换轨，路线 §P5「替换 P1 的本地事务实现」）</b>：
 * {@link #create} 挂 {@code @GlobalTransactional}——「下单→扣库存→扣分→建单」跨 haiwu_shop 与
 * haiwu_user 两库，由 Seata AT 按各库 {@code undo_log} 反向补偿，任一环节失败两边一起回到一致态。
 * XID 经 Feign 头 {@code TX_XID} 自动传播（SCA 的 {@code SeataFeignClientAutoConfiguration}），
 * 数据源由 {@code enable-auto-data-source-proxy} 自动代理，本类不写一行传播代码。
 *
 * <p>{@link TransactionTemplate} 保留：全局事务管的是「跨库一致性」，本地模板管的还是
 * 「这几条本地写在一个 DB 事务里」，两者是嵌套关系而不是替代关系。区别在于 P1 时代模板之外要
 * 手工 {@code compensatePoints} 兜住远程副作用，现在那部分交给 TC，所以那段补偿代码被删除——
 * 留着会变成双重返还积分。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderAppService {

    private static final String STATUS_ON_SALE = "on_sale";
    private static final String STATUS_PENDING_PAY = "pending_pay";
    private static final String STATUS_PENDING_SHIP = "pending_ship";
    private static final String STATUS_PENDING_RECV = "pending_recv";
    private static final String STATUS_COMPLETED = "completed";
    private static final String STATUS_CLOSED = "closed";

    /**
     * 全局事务超时（毫秒）。留 30s 而不是默认 60s：本事务里最长的是两次 user Feign（各 3s read
     * 超时）加本地写库，30s 已经是「下游全挂也不会更早放手」的上界。TC 侧的
     * {@code transport.serverShutdownWait} 与此无关，真正决定锁持有时间的是这个值——
     * AT 全局锁按 xid+分支持有，超时越长，压测时同一 SKU 的写者排队越久（路线 §6 风险：
     * 「高并发下 AT 全局锁可能成为瓶颈」）。
     */
    private static final int GLOBAL_TX_TIMEOUT_MILLS = 30_000;

    private static final String CANCEL_USER = "user";
    private static final String CANCEL_TIMEOUT = "timeout";
    /** 超时关单原因，落 {@code ORDER_MAIN.cancel_reason}（对用户可见）。 */
    public static final String TIMEOUT_REASON = "支付超时自动关闭";

    private static final String BIZ_DEDUCT = "order_deduct";
    private static final String BIZ_REFUND = "order_refund";
    private static final String BIZ_REWARD = "order_reward";
    /** 成长值 bizType，取值域与 user 侧 {@code GROWTH_BIZ_TYPES} 白名单一致（§5.3） */
    private static final String BIZ_GROWTH_RECEIVE = "order_receive";

    private static final String REASON_OFF_SALE = "off_sale";
    private static final String REASON_OUT_OF_STOCK = "out_of_stock";

    private static final String SOURCE_CART = "cart";
    private static final String SOURCE_DIRECT = "direct";

    /** 幂等占位值：占位成功到订单落库之间，并发重复提交读到它只会收到 409。 */
    private static final String PROCESSING = "processing";
    /** 默认支付方式：{@code PAYMENT.pay_type NOT NULL}，真正的渠道在 prepay 时改写。 */
    private static final String DEFAULT_PAY_TYPE = "wechat";

    private final OrderMainService orderMainService;
    private final OrderItemService orderItemService;
    private final PaymentService paymentService;
    private final CartItemService cartItemService;
    private final ProductService productService;
    private final ProductSkuService productSkuService;
    private final ShopService shopService;

    private final OrderMainMapper orderMainMapper;
    private final PaymentMapper paymentMapper;
    private final ProductSkuMapper productSkuMapper;

    private final UserClient userClient;
    private final TimelineSupport timelineSupport;
    private final JsonSupport jsonSupport;
    private final RedisIdempotency idempotency;
    private final OrderNoGenerator orderNoGenerator;
    private final TransactionTemplate transactionTemplate;
    /**
     * P5：确认收货发放与取消/超时回补改走 MQ（路线 §P5「积分发放异步化」）。
     * 下单扣分不走它——那是全局事务的分支，必须同步 Feign。
     */
    private final PointsMessagePublisher pointsMessagePublisher;
    /** P5：下单成功后投延迟关单消息（TTL + DLX）。 */
    private final OrderDelaySupport orderDelaySupport;
    /** P5：故障注入开关（演示全局回滚用，默认关）。 */
    private final HaiwuShopProperties properties;

    // ------------------------------------------------------------------
    // §4.2.6 预览
    // ------------------------------------------------------------------

    /**
     * 结算预览：纯计算，不锁库存、不写库。
     *
     * <p>{@code addressId} 省略时返回 {@code address: null}——§4.2.6 原意是「取默认地址」，
     * 但 §5.2 的调用矩阵是封闭清单，{@code UserClient} 只提供按 id 取快照，没有「取默认地址」
     * 这条边。前端 {@code Checkout.vue} 本来就要求先选地址才能提交，因此这里如实返回 null
     * 让前端引导新建，而不是偷偷借 {@code changePoints} 之类的写接口绕路。
     */
    public OrderPreviewVO preview(Long userId, OrderPreviewRequest request) {
        AddressPreviewVO address = null;
        if (request.getAddressId() != null) {
            AddressSnapshotVO snapshot = addressSnapshot(request.getAddressId(), userId);
            address = toAddressPreview(snapshot);
        }
        return buildPreview(userId, request, address);
    }

    // ------------------------------------------------------------------
    // §4.2.7 下单
    // ------------------------------------------------------------------

    /**
     * 下单（§4.2.7）。
     *
     * <p>执行顺序刻意与文档的编号不同，理由写在这里免得后来者「修正」回去：
     * <ol>
     *   <li>{@code clientToken} 占位（Redis {@code SETNX EX 10min}），命中即回放首次结果；</li>
     *   <li>重算并比对 {@code expectedPayAmount}（{@code 2009} 带最新 preview）；</li>
     *   <li><b>先扣积分</b>（§5.5 规则 #2）。文档 §4.2.7 把扣积分列在第 5 步，但扣积分要靠
     *       {@code orderNo} 做幂等键，而 {@code orderNo} 又必须随订单一起落库，所以只能先算号、
     *       先扣分、再建单；建单失败在同方法内回补，幂等键保证回补不会重复；</li>
     *   <li>本地事务：逐行扣库存 → 写 {@code ORDER_MAIN}/{@code ORDER_ITEM}/{@code PAYMENT}
     *       → 清掉已下单的购物车行；</li>
     *   <li>把占位值改写成订单号，让 10 分钟内的重复提交能回放首次结果。</li>
     * </ol>
     *
     * <p>{@code source=cart} 时清空已下单的勾选行，与前端 {@code cart.removeSelected()} 对齐：
     * 前端会自己再删一次，服务端不删则用户在别的设备上还能看到已下单的行。
     */
    @GlobalTransactional(name = "haiwu-shop-order-create", rollbackFor = Exception.class,
        timeoutMills = GLOBAL_TX_TIMEOUT_MILLS)
    public OrderCreateVO create(Long userId, OrderCreateRequest request) {
        String tokenKey = RedisIdempotency.ORDER_CLIENT_TOKEN_PREFIX + userId + ":"
            + request.getClientToken();
        if (!idempotency.tryAcquire(tokenKey, PROCESSING, RedisIdempotency.ORDER_CLIENT_TOKEN_TTL)) {
            String first = idempotency.get(tokenKey);
            if (first == null || PROCESSING.equals(first)) {
                throw new BizException(ErrorCode.CONFLICT, "订单正在处理中，请勿重复提交");
            }
            return replay(userId, first);
        }
        try {
            OrderCreateVO vo = doCreate(userId, request);
            idempotency.replace(tokenKey, vo.getOrderNo(), RedisIdempotency.ORDER_CLIENT_TOKEN_TTL);
            return vo;
        } catch (RuntimeException e) {
            // 占位成功但没建成单必须释放，否则用户拿着同一个 clientToken 重试永远被判重复
            idempotency.release(tokenKey);
            throw e;
        }
    }

    private OrderCreateVO doCreate(Long userId, OrderCreateRequest request) {
        UserAvailabilityVO availability = userClient.checkAvailability(userId).getData();
        if (availability == null || !Boolean.TRUE.equals(availability.getAvailable())) {
            throw new BizException(ErrorCode.ACCOUNT_DISABLED);
        }
        if (request.getAddressId() == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请选择收货地址");
        }
        AddressSnapshotVO snapshot = addressSnapshot(request.getAddressId(), userId);

        Assessment assessment = assess(userId, request);
        if (assessment.valid().isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "没有可结算的商品");
        }
        rejectInvalid(assessment.invalid());

        OrderPreviewVO preview = buildPreview(userId, request, toAddressPreview(snapshot));
        BigDecimal expected = parseMoney(request.getExpectedPayAmount());
        if (expected.compareTo(preview.getPayAmount()) != 0) {
            throw new BizException(ErrorCode.AMOUNT_MISMATCH, ErrorCode.AMOUNT_MISMATCH.getMessage(), preview);
        }

        validateInvoice(request);

        int usedPoints = preview.getPointDeduct().getUsedPoints();
        BigDecimal pointDeductAmount = preview.getPointDeduct().getDeductAmount();
        String orderNo = orderNoGenerator.nextOrderNo();
        if (usedPoints > 0) {
            changePoints(userId, -usedPoints, BIZ_DEDUCT, orderNo, "下单抵扣");
        }
        injectPaymentFailureIfEnabled(orderNo);

        // P5：本地事务 + 手工回补换成 Seata AT 全局事务。persist 抛异常时 TC 会按 undo_log 反向
        // 补偿 user 侧那条扣分分支，所以这里**不能再调 compensatePoints**——那是 P1 时代的
        // 「已知全局事务不可用」的替代品，留着会变成双重返还（用户白拿回积分）。
        OrderMain order = transactionTemplate.execute(status -> persist(userId, request, assessment,
            snapshot, preview, orderNo, usedPoints, pointDeductAmount));
        if (order == null) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "订单创建失败");
        }
        // P5：投一条延迟关单消息（30 分钟 hold + 60s 缓冲后经 DLX 到期，由 OrderCloseConsumer 执行）。
        // 放在建单之后、返回之前：消息 TTL 远大于全局事务提交耗时，不存在「消息先到、单还没提交」的
        // 竞态；即使后面 replace 幂等键失败或全局提交阶段出错，消费端 CAS 也是「关不掉就 ack」，
        // 不会误关一张不存在的单。
        orderDelaySupport.scheduleClose(order.getId());
        return toCreateVO(order);
    }

    /** 本地事务体：扣库存 → 主单 → 明细 → 支付单 → 清购物车。任何一步失败整体回滚。 */
    private OrderMain persist(Long userId, OrderCreateRequest request, Assessment assessment,
        AddressSnapshotVO snapshot, OrderPreviewVO preview, String orderNo, int usedPoints,
        BigDecimal pointDeductAmount) {
        for (Line line : assessment.valid()) {
            if (productSkuMapper.deductStock(line.skuId(), line.quantity()) == 0) {
                // 影响 0 行 = 库存不足（并发下单把最后一件抢走了），整体回滚
                throw new BizException(ErrorCode.STOCK_INSUFFICIENT);
            }
        }

        LocalDateTime now = LocalDateTime.now();
        OrderMain order = new OrderMain();
        order.setOrderNo(orderNo);
        order.setUserId(userId);
        order.setShopId(assessment.valid().get(0).product().getShopId());
        order.setStatus(STATUS_PENDING_PAY);
        order.setGoodsAmount(preview.getGoodsAmount());
        order.setDiscountAmount(preview.getDiscountAmount());
        order.setPointDeductAmount(pointDeductAmount);
        order.setUsedPoints(usedPoints);
        order.setFreightAmount(preview.getFreightAmount());
        order.setPayAmount(preview.getPayAmount());
        order.setRefundedAmount(AmountSupport.zero());
        order.setDeliveryType(previewDeliveryType(request));
        order.setDeliverySlot(request.getDeliverySlot());
        order.setReceiverName(snapshot.getReceiver());
        order.setReceiverPhone(snapshot.getPhone());
        order.setReceiverRegionText(snapshot.getRegionText());
        order.setReceiverDetail(snapshot.getDetail());
        order.setAddressId(snapshot.getAddressId());
        order.setRemark(trimToNull(request.getRemark()));
        order.setTimelineJson(timelineSupport.initial());
        order.setInvoiceTitleType(emptyToNull(request.getInvoiceTitleType()));
        order.setInvoiceTitle(trimToNull(request.getInvoiceTitle()));
        order.setInvoiceTaxNo(trimToNull(request.getInvoiceTaxNo()));
        order.setPayDeadlineAt(now.plusMinutes(ShopConfigSupport.ORDER_HOLD_MINUTES));
        orderMainService.save(order);

        BigDecimal freightShare = preview.getFreightAmount();
        List<Line> lines = assessment.valid();
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            BigDecimal unitPrice = AmountSupport.money(line.sku().getPrice());
            BigDecimal subtotal = AmountSupport.multiply(unitPrice, line.quantity());
            BigDecimal linePay = AmountSupport.money(subtotal);
            // 运费不分摊到行（§1.5 只要求 SUM(pay_amount) 与整单一致时才分摊），
            // v1.5 把运费留在主单：行实付 = 单价 × 数量 − 行优惠（行优惠恒 0）。
            OrderItem item = new OrderItem();
            item.setOrderId(order.getId());
            item.setProductId(line.product().getId());
            item.setProductName(line.product().getName());
            item.setSkuId(line.sku().getId());
            item.setSkuCode(line.sku().getSkuCode());
            item.setSpecText(line.sku().getSpecText());
            item.setCoverFileId(line.product().getMainImageFileId());
            item.setImageAlt(line.product().getImageAlt());
            item.setCategoryId(line.product().getCategoryId());
            item.setPrice(unitPrice);
            item.setUnitPrice(unitPrice);
            item.setQuantity(line.quantity());
            item.setSubtotal(subtotal);
            item.setDiscountAmount(AmountSupport.zero());
            item.setPayAmount(linePay);
            item.setRefundedAmount(AmountSupport.zero());
            orderItemService.save(item);
        }

        Payment payment = new Payment();
        payment.setOrderId(order.getId());
        payment.setPayNo(orderNoGenerator.nextPayNo());
        payment.setPayType(DEFAULT_PAY_TYPE);
        payment.setInstallmentTerms(0);
        payment.setAmount(preview.getPayAmount());
        payment.setRefundAmount(AmountSupport.zero());
        payment.setStatus("pending");
        // out_trade_no 即回调幂等键；mock 渠道下直接复用 pay_no，prepay 不再换号
        payment.setOutTradeNo(payment.getPayNo());
        payment.setExpireAt(order.getPayDeadlineAt());
        paymentService.save(payment);

        if (SOURCE_CART.equals(request.getSource())) {
            Set<Long> orderedSkuIds = lines.stream().map(Line::skuId).collect(Collectors.toSet());
            cartItemService.remove(Wrappers.<CartItem>lambdaQuery()
                .eq(CartItem::getUserId, userId)
                .in(CartItem::getSkuId, orderedSkuIds));
        }
        log.info("下单成功 userId={} orderNo={} payAmount={} freight={} usedPoints={}",
            userId, orderNo, preview.getPayAmount(), freightShare, usedPoints);
        return order;
    }

    /** 幂等命中：按订单号回放首次结果。订单被物理删掉的极端情况退化成 409，不返回半截数据。 */
    private OrderCreateVO replay(Long userId, String orderNo) {
        OrderMain order = orderMainService.getOne(Wrappers.<OrderMain>lambdaQuery()
            .eq(OrderMain::getOrderNo, orderNo)
            .eq(OrderMain::getUserId, userId), false);
        if (order == null) {
            throw new BizException(ErrorCode.CONFLICT, "订单正在处理中，请稍后重试");
        }
        return toCreateVO(order);
    }

    private OrderCreateVO toCreateVO(OrderMain order) {
        Payment payment = paymentMapper.selectByOrderId(order.getId());
        OrderCreateVO vo = new OrderCreateVO();
        vo.setId(order.getId());
        vo.setOrderNo(order.getOrderNo());
        vo.setStatus(order.getStatus());
        vo.setPayAmount(order.getPayAmount());
        vo.setPayDeadlineAt(order.getPayDeadlineAt());
        vo.setPayNo(payment == null ? null : payment.getPayNo());
        return vo;
    }

    // ------------------------------------------------------------------
    // §4.2.8 列表 / §4.2.9 计数 / §4.2.10 详情
    // ------------------------------------------------------------------

    /** 订单列表：排序固定 {@code created_at DESC}，一次批量取明细与店铺名，不做 N+1。 */
    public PageResult<OrderCardListVO> list(Long userId, String status, int page, int pageSize) {
        if (status != null && !status.isBlank() && !ShopConfigSupport.ORDER_STATUSES.contains(status)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "status 取值非法");
        }
        Page<OrderMain> result = orderMainService.page(Page.of(page, pageSize),
            Wrappers.<OrderMain>lambdaQuery()
                .eq(OrderMain::getUserId, userId)
                .eq(status != null && !status.isBlank(), OrderMain::getStatus, status)
                .orderByDesc(OrderMain::getCreatedAt)
                .orderByDesc(OrderMain::getId));

        List<OrderMain> orders = result.getRecords();
        if (orders.isEmpty()) {
            return PageResult.of(result.getTotal(), result.getCurrent(), result.getSize(), List.of());
        }
        Map<Long, List<OrderItem>> itemsByOrder = itemsOf(
            orders.stream().map(OrderMain::getId).collect(Collectors.toList()));
        Map<Long, String> shopNames = shopNames(orders);

        List<OrderCardListVO> records = new ArrayList<>(orders.size());
        for (OrderMain order : orders) {
            List<OrderItem> items = itemsByOrder.getOrDefault(order.getId(), List.of());
            OrderCardListVO vo = new OrderCardListVO();
            fillCard(vo, order, items, shopNames.get(order.getShopId()));
            vo.setItems(items.stream().map(OrderAppService::toCardItem).collect(Collectors.toList()));
            records.add(vo);
        }
        return PageResult.of(result.getTotal(), result.getCurrent(), result.getSize(), records);
    }

    /** 状态计数（§4.2.9）：一次 {@code GROUP BY} 查完，{@code all} 是各行之和。 */
    public OrderStatusCountVO statusCount(Long userId) {
        OrderStatusCountVO vo = new OrderStatusCountVO();
        int all = 0;
        for (OrderMainMapper.StatusCount row : orderMainMapper.countByStatus(userId)) {
            int cnt = row.getCnt() == null ? 0 : row.getCnt().intValue();
            all += cnt;
            switch (row.getStatus()) {
                case STATUS_PENDING_PAY -> vo.setPendingPay(cnt);
                case STATUS_PENDING_SHIP -> vo.setPendingShip(cnt);
                case STATUS_PENDING_RECV -> vo.setPendingRecv(cnt);
                case STATUS_COMPLETED -> vo.setCompleted(cnt);
                case STATUS_CLOSED -> vo.setClosed(cnt);
                default -> log.warn("未知订单状态计入 all 但不进分项 status={} userId={}", row.getStatus(), userId);
            }
        }
        vo.setAll(all);
        vo.setPendingPay(orZero(vo.getPendingPay()));
        vo.setPendingShip(orZero(vo.getPendingShip()));
        vo.setPendingRecv(orZero(vo.getPendingRecv()));
        vo.setCompleted(orZero(vo.getCompleted()));
        vo.setClosed(orZero(vo.getClosed()));
        return vo;
    }

    /**
     * 个人中心的订单计数（API接口文档.md §5.4 #6，供 {@code user → shop} 内部调用）。
     *
     * <p>与对外的 {@link #statusCount} 是两套口径，**故意不复用**：对外 §4.2.9 的订单页 tab 需要
     * `all` 与 `closed`（「已关闭」也是一个 tab），个人中心只要「有几单待办」，已关闭的单不占角标。
     * 契约 §5.4 把内部 DTO 钉成 `total` + 四项，字段名与集合都不同，硬套会让两边都失真。
     *
     * <p>查询走同一张 {@code GROUP BY}，多出的 `closed` 行在这里直接丢弃。
     */
    public OrderCountVO orderCount(Long userId) {
        OrderCountVO vo = new OrderCountVO();
        int total = 0;
        for (OrderMainMapper.StatusCount row : orderMainMapper.countByStatus(userId)) {
            int cnt = row.getCnt() == null ? 0 : row.getCnt().intValue();
            total += cnt;
            switch (row.getStatus()) {
                case STATUS_PENDING_PAY -> vo.setPendingPay(cnt);
                case STATUS_PENDING_SHIP -> vo.setPendingShip(cnt);
                case STATUS_PENDING_RECV -> vo.setPendingRecv(cnt);
                case STATUS_COMPLETED -> vo.setCompleted(cnt);
                // closed 计入 total 但不单列：个人中心没有「已关闭」角标
                default -> log.debug("订单计数：状态 {} 只计入 total（userId={}）", row.getStatus(), userId);
            }
        }
        vo.setTotal(total);
        vo.setPendingPay(orZero(vo.getPendingPay()));
        vo.setPendingShip(orZero(vo.getPendingShip()));
        vo.setPendingRecv(orZero(vo.getPendingRecv()));
        vo.setCompleted(orZero(vo.getCompleted()));
        return vo;
    }

    /** 订单详情（§4.2.10）：收件人手机号在这里**必须脱敏**，明文只用于写入快照。 */
    public OrderDetailVO detail(Long userId, Long orderId) {
        OrderMain order = requireOwnedOrder(userId, orderId);
        List<OrderItem> items = orderItemService.list(Wrappers.<OrderItem>lambdaQuery()
            .eq(OrderItem::getOrderId, orderId)
            .orderByAsc(OrderItem::getId));

        OrderDetailVO vo = new OrderDetailVO();
        fillCard(vo, order, items, shopName(order.getShopId()));

        ReceiverVO receiver = new ReceiverVO();
        receiver.setName(order.getReceiverName());
        receiver.setPhone(DisplaySupport.maskPhone(order.getReceiverPhone()));
        receiver.setRegionText(order.getReceiverRegionText());
        receiver.setDetail(order.getReceiverDetail());
        vo.setReceiver(receiver);

        vo.setItems(items.stream().map(OrderAppService::toDetailItem).collect(Collectors.toList()));
        vo.setTimeline(timelineSupport.parse(order.getTimelineJson()));
        vo.setExpress(toExpress(order));
        vo.setPayment(toPaymentInfo(paymentMapper.selectByOrderId(orderId)));
        vo.setInvoice(toInvoice(order));
        vo.setCancelType(order.getCancelType());
        vo.setCancelReason(order.getCancelReason());
        vo.setDeliveryType(order.getDeliveryType());
        vo.setDeliverySlot(order.getDeliverySlot());
        vo.setRemark(order.getRemark());
        vo.setUsedPoints(order.getUsedPoints());
        vo.setParentOrderNo(order.getParentOrderNo());
        vo.setPaidAt(order.getPaidAt());
        vo.setShippedAt(order.getShippedAt());
        vo.setReceivedAt(order.getReceivedAt());
        vo.setCompletedAt(order.getCompletedAt());
        vo.setClosedAt(order.getClosedAt());
        return vo;
    }

    // ------------------------------------------------------------------
    // §4.2.11 订单动作
    // ------------------------------------------------------------------

    /**
     * 取消订单：{@code pending_pay}，或 {@code pending_ship} 且未发货。
     *
     * <p>本地事务只包「关单 + 关支付单 + 回补库存 + 时间轴」，积分回补放在提交之后：关单的 CAS
     * 才是防重复的闸门，先回补积分再关单会留下「积分已退、单还开着」的窗口，用户既能继续支付
     * 又白拿回积分。回补失败只告警不阻断——对账任务会补。
     */
    public void cancel(Long userId, Long orderId, OrderCancelRequest request) {
        OrderMain order = requireOwnedOrder(userId, orderId);
        if (!isCancelable(order)) {
            throw new BizException(ErrorCode.ORDER_STATE_CONFLICT);
        }
        String reason = cancelReason(request);
        String fromStatus = order.getStatus();
        List<OrderItem> items = itemsOf(List.of(orderId)).getOrDefault(orderId, List.of());

        transactionTemplate.executeWithoutResult(status -> {
            if (orderMainMapper.closeOrder(orderId, fromStatus, CANCEL_USER, reason, LocalDateTime.now()) == 0) {
                throw new BizException(ErrorCode.ORDER_STATE_CONFLICT);
            }
            paymentMapper.closePending(orderId);
            restoreStock(items);
            String timeline = timelineSupport.closeForwardPending(
                timelineSupport.markDone(order.getTimelineJson(), TimelineSupport.CANCELLED,
                    TimelineSupport.OPERATOR_USER, reason));
            orderMainService.update(Wrappers.<OrderMain>lambdaUpdate()
                .set(OrderMain::getTimelineJson, timeline)
                .eq(OrderMain::getId, orderId));
        });
        refundPoints(order);
    }

    /**
     * 确认收货：{@code pending_recv → completed}，时间轴同时置 {@code received} 与 {@code completed}。
     *
     * <p>积分按 §4.2.13 发放（{@code floor(payAmount × 100)}）。<b>成长值不发</b>：R15 把
     * 「1 元 = 1 成长值」定为待产品确认的口径，确认前不得实现发放逻辑，这里只留待接点。
     */
    public void confirmReceipt(Long userId, Long orderId) {
        OrderMain order = requireOwnedOrder(userId, orderId);
        if (!STATUS_PENDING_RECV.equals(order.getStatus())) {
            throw new BizException(ErrorCode.ORDER_STATE_CONFLICT);
        }
        LocalDateTime now = LocalDateTime.now();
        String timeline = timelineSupport.markDone(
            timelineSupport.markDone(order.getTimelineJson(), TimelineSupport.RECEIVED,
                TimelineSupport.OPERATOR_USER, null),
            TimelineSupport.COMPLETED, TimelineSupport.OPERATOR_USER, null);
        boolean updated = orderMainService.update(Wrappers.<OrderMain>lambdaUpdate()
            .set(OrderMain::getStatus, STATUS_COMPLETED)
            .set(OrderMain::getReceivedAt, now)
            .set(OrderMain::getCompletedAt, now)
            .set(OrderMain::getTimelineJson, timeline)
            .eq(OrderMain::getId, orderId)
            .eq(OrderMain::getStatus, STATUS_PENDING_RECV));
        if (!updated) {
            throw new BizException(ErrorCode.ORDER_STATE_CONFLICT);
        }

        int reward = AmountSupport.money(order.getPayAmount()).intValue()
            * ShopConfigSupport.POINTS_PER_YUAN;
        if (reward > 0) {
            // P5：确认收货的积分发放改异步（路线 §P5「积分发放异步化」）。
            // 这里**不能**纳入全局事务：状态 CAS 已经提交，此时把发放失败抛出去会让用户
            // 看到一个「失败」但状态已变的响应。异步 + 挂账标记 + 补偿扫描是这条链路的口径，
            // 幂等由 user 侧 points:change:order_reward:{orderNo} 保证重复投递只加一次。
            PointsChangeRequest grant = new PointsChangeRequest();
            grant.setUserId(userId);
            grant.setPoints(reward);
            grant.setBizType(BIZ_REWARD);
            grant.setBizId(order.getOrderNo());
            grant.setRemark("确认收货积分");
            if (!pointsMessagePublisher.publish(grant)) {
                log.warn("确认收货积分消息未进入 broker，等待补偿重投 orderNo={} reward={}",
                    order.getOrderNo(), reward);
            }
        }
        // R15（§4.2.13，产品已确认）：成长值按 1 元 = 1 成长值，与积分的 1 元 = 100 分**不同基数**。
        // 基数相同会让 30 元订单直接冲上银卡（门槛 3000），等级体系失效。
        grantGrowth(userId, AmountSupport.money(order.getPayAmount()).intValue(),
            order.getOrderNo());
    }

    /** 催发货：不推进状态，只刷 {@code remind_ship} 节点；同节点幂等（只更新不追加）。 */
    public void remindShip(Long userId, Long orderId) {
        OrderMain order = requireOwnedOrder(userId, orderId);
        if (!STATUS_PENDING_SHIP.equals(order.getStatus())) {
            throw new BizException(ErrorCode.ORDER_STATE_CONFLICT);
        }
        orderMainService.update(Wrappers.<OrderMain>lambdaUpdate()
            .set(OrderMain::getTimelineJson, timelineSupport.markRemindShip(order.getTimelineJson()))
            .eq(OrderMain::getId, orderId));
    }

    /** 改备注：{@code pending_pay} / {@code pending_ship} 可改，超 60 字 {@code 2109}。 */
    public void updateRemark(Long userId, Long orderId, OrderRemarkRequest request) {
        OrderMain order = requireOwnedOrder(userId, orderId);
        if (!STATUS_PENDING_PAY.equals(order.getStatus())
            && !STATUS_PENDING_SHIP.equals(order.getStatus())) {
            throw new BizException(ErrorCode.ORDER_STATE_CONFLICT);
        }
        String remark = trimToNull(request.getRemark());
        if (remark != null && remark.length() > ShopConfigSupport.REMARK_MAX_LENGTH) {
            throw new BizException(ErrorCode.ORDER_REMARK_TOO_LONG);
        }
        orderMainService.update(Wrappers.<OrderMain>lambdaUpdate()
            .set(OrderMain::getRemark, remark)
            .eq(OrderMain::getId, orderId));
    }

    /**
     * 超时关单（§5.6 每分钟扫描的落点）。返回 {@code true} 表示本次真的关掉了。
     *
     * <p>与用户取消共用 {@code closeOrder} 的 CAS：支付回调与超时任务同时到达时只有一方能推进
     * {@code pending_pay → ...}，另一方影响 0 行直接放弃，不需要分布式锁。
     */
    public boolean closeByTimeout(Long orderId) {
        OrderMain order = orderMainService.getById(orderId);
        if (order == null || !STATUS_PENDING_PAY.equals(order.getStatus())) {
            return false;
        }
        List<OrderItem> items = itemsOf(List.of(orderId)).getOrDefault(orderId, List.of());
        Boolean closed = transactionTemplate.execute(status -> {
            if (orderMainMapper.closeOrder(orderId, STATUS_PENDING_PAY, CANCEL_TIMEOUT,
                TIMEOUT_REASON, LocalDateTime.now()) == 0) {
                return false;
            }
            paymentMapper.closePending(orderId);
            restoreStock(items);
            String timeline = closeTimeline(order, TimelineSupport.TIMEOUT_CLOSE,
                TimelineSupport.OPERATOR_SYSTEM, TIMEOUT_REASON);
            orderMainService.update(Wrappers.<OrderMain>lambdaUpdate()
                .set(OrderMain::getTimelineJson, timeline)
                .eq(OrderMain::getId, orderId));
            return true;
        });
        if (Boolean.TRUE.equals(closed)) {
            refundPoints(order);
            log.info("超时关单完成 orderNo={} userId={}", order.getOrderNo(), order.getUserId());
        }
        return Boolean.TRUE.equals(closed);
    }

    // ------------------------------------------------------------------
    // 供 PaymentAppService / 超时任务复用的能力
    // ------------------------------------------------------------------

    /** 取本人订单：不存在 {@code 2101}，不是本人 {@code 2103}（不泄露「单号存在但归别人」）。 */
    public OrderMain requireOwnedOrder(Long userId, Long orderId) {
        OrderMain order = orderMainService.getById(orderId);
        if (order == null) {
            throw new BizException(ErrorCode.ORDER_NOT_FOUND);
        }
        if (!Objects.equals(order.getUserId(), userId)) {
            throw new BizException(ErrorCode.ORDER_NOT_OWNER);
        }
        return order;
    }

    /** 取消资格：{@code pending_pay} 随时可取消；{@code pending_ship} 仅限尚未发货。 */
    public static boolean isCancelable(OrderMain order) {
        if (STATUS_PENDING_PAY.equals(order.getStatus())) {
            return true;
        }
        return STATUS_PENDING_SHIP.equals(order.getStatus()) && order.getShippedAt() == null;
    }

    /**
     * 回补抵扣积分；{@code usedPoints=0} 时不发消息（用户侧会拒绝 0 变动）。
     *
     * <p>P5：取消与超时关单两条路都从这里走，都是「状态 CAS 已在本地事务里提交」之后的事，
     * 所以改投 MQ 而不是同步 Feign（路线 §P5「积分发放异步化」）。回补丢了不影响订单一致性，
     * 只影响积分到账时效，由 {@code PointsCompensationJob} 扫挂账标记重投；
     * 重复投由 user 侧幂等键吃掉。
     */
    public void refundPoints(OrderMain order) {
        int used = order.getUsedPoints() == null ? 0 : order.getUsedPoints();
        if (used <= 0) {
            return;
        }
        PointsChangeRequest refund = new PointsChangeRequest();
        refund.setUserId(order.getUserId());
        refund.setPoints(used);
        refund.setBizType(BIZ_REFUND);
        refund.setBizId(order.getOrderNo());
        refund.setRemark("取消/超时回补抵扣积分");
        if (!pointsMessagePublisher.publish(refund)) {
            log.warn("回补积分消息未进入 broker，等待补偿重投 orderNo={} points={}",
                order.getOrderNo(), used);
        }
    }

    /** 回补库存；按 {@code ORDER_ITEM} 快照逐行加回，{@code sales} 同步减回。 */
    public void restoreStock(List<OrderItem> items) {
        for (OrderItem item : items) {
            productSkuMapper.restoreStock(item.getSkuId(), item.getQuantity() == null ? 0 : item.getQuantity());
        }
    }

    /** 订单明细，按 {@code order_id} 分组。 */
    public Map<Long, List<OrderItem>> itemsOf(List<Long> orderIds) {
        if (orderIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, List<OrderItem>> grouped = new LinkedHashMap<>();
        for (OrderItem item : orderItemService.list(Wrappers.<OrderItem>lambdaQuery()
            .in(OrderItem::getOrderId, orderIds)
            .orderByAsc(OrderItem::getId))) {
            grouped.computeIfAbsent(item.getOrderId(), key -> new ArrayList<>()).add(item);
        }
        return grouped;
    }

    /** 时间轴改写辅助：关单场景统一「置终态节点 + 删未发生的正向节点」。 */
    public String closeTimeline(OrderMain order, String nodeCode, String operatorType, String remark) {
        return timelineSupport.closeForwardPending(
            timelineSupport.markDone(order.getTimelineJson(), nodeCode, operatorType, remark));
    }

    // ------------------------------------------------------------------
    // 内部：评估 / 预览组装
    // ------------------------------------------------------------------

    /**
     * 解析待结算行并逐行判定有效性。
     *
     * <p>{@code source=cart} 取本人 {@code checked=1} 的行；{@code source=direct} 只认
     * {@code skuId}+{@code quantity}（{@code skuIds} 是套组场景，v1.5 未开通，传了也忽略）。
     * 失效行不抛异常，进 {@code invalid[]} 让前端逐行标注——预览要能渲染出「这一行买不了」。
     */
    private Assessment assess(Long userId, OrderPreviewRequest request) {
        String source = request.getSource();
        List<Line> candidates = new ArrayList<>();
        if (SOURCE_CART.equals(source)) {
            List<CartItem> rows = cartItemService.list(Wrappers.<CartItem>lambdaQuery()
                .eq(CartItem::getUserId, userId)
                .eq(CartItem::getChecked, 1)
                .orderByDesc(CartItem::getAddedAt)
                .orderByDesc(CartItem::getId));
            Map<Long, ProductSku> skus = byId(productSkuService.listByIds(
                rows.stream().map(CartItem::getSkuId).collect(Collectors.toSet())), ProductSku::getId);
            Set<Long> productIds = rows.stream()
                .map(row -> {
                    ProductSku sku = skus.get(row.getSkuId());
                    return sku == null ? row.getProductId() : sku.getProductId();
                })
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
            Map<Long, Product> products = byId(productService.listByIds(productIds), Product::getId);
            for (CartItem row : rows) {
                ProductSku sku = skus.get(row.getSkuId());
                Long productId = sku == null ? row.getProductId() : sku.getProductId();
                candidates.add(new Line(row.getSkuId(), orZero(row.getQuantity()), row.getAddedPrice(),
                    sku, products.get(productId)));
            }
        } else if (SOURCE_DIRECT.equals(source)) {
            if (request.getSkuId() == null) {
                throw new BizException(ErrorCode.BAD_REQUEST, "source=direct 时 skuId 必填");
            }
            if (request.getQuantity() == null) {
                throw new BizException(ErrorCode.BAD_REQUEST, "source=direct 时 quantity 必填");
            }
            ProductSku sku = productSkuService.getById(request.getSkuId());
            Product product = sku == null ? null : productService.getById(sku.getProductId());
            candidates.add(new Line(request.getSkuId(), request.getQuantity(), null, sku, product));
        } else {
            throw new BizException(ErrorCode.BAD_REQUEST, "source 仅支持 cart / direct");
        }

        List<Line> valid = new ArrayList<>(candidates.size());
        List<InvalidItemVO> invalid = new ArrayList<>();
        List<PriceChangedVO> priceChanged = new ArrayList<>();
        for (Line line : candidates) {
            if (line.quantity() < 1 || line.quantity() > ShopConfigSupport.MAX_LINE_QUANTITY) {
                throw new BizException(ErrorCode.QUANTITY_INVALID);
            }
            String reason = invalidReason(line);
            if (reason != null) {
                InvalidItemVO row = new InvalidItemVO();
                row.setSkuId(line.skuId());
                row.setReason(reason);
                invalid.add(row);
                continue;
            }
            valid.add(line);
            if (line.addedPrice() != null && line.addedPrice().compareTo(line.sku().getPrice()) != 0) {
                PriceChangedVO changed = new PriceChangedVO();
                changed.setSkuId(line.skuId());
                changed.setPreviousPrice(AmountSupport.money(line.addedPrice()));
                changed.setCurrentPrice(AmountSupport.money(line.sku().getPrice()));
                priceChanged.add(changed);
            }
        }
        return new Assessment(valid, invalid, priceChanged);
    }

    private static String invalidReason(Line line) {
        if (line.sku() == null || !STATUS_ON_SALE.equals(line.sku().getStatus())) {
            return REASON_OFF_SALE;
        }
        if (line.product() == null || !STATUS_ON_SALE.equals(line.product().getStatus())) {
            return REASON_OFF_SALE;
        }
        int stock = line.sku().getStock() == null ? 0 : line.sku().getStock();
        return stock < line.quantity() ? REASON_OUT_OF_STOCK : null;
    }

    /** 下单时把 {@code invalid[]} 翻成错误码：库存不足优先，因为它是唯一「等一等可能就好了」的情形。 */
    private static void rejectInvalid(List<InvalidItemVO> invalid) {
        if (invalid.isEmpty()) {
            return;
        }
        boolean outOfStock = invalid.stream().anyMatch(row -> REASON_OUT_OF_STOCK.equals(row.getReason()));
        throw new BizException(outOfStock ? ErrorCode.STOCK_INSUFFICIENT : ErrorCode.SKU_OFF_SALE);
    }

    private OrderPreviewVO buildPreview(Long userId, OrderPreviewRequest request, AddressPreviewVO address) {
        Assessment assessment = assess(userId, request);
        String deliveryType = previewDeliveryType(request);
        assertDeliverySlot(request.getDeliverySlot());

        List<PreviewItemVO> items = new ArrayList<>(assessment.valid().size());
        BigDecimal goodsAmount = AmountSupport.zero();
        for (Line line : assessment.valid()) {
            BigDecimal price = AmountSupport.money(line.sku().getPrice());
            BigDecimal subtotal = AmountSupport.multiply(price, line.quantity());
            PreviewItemVO item = new PreviewItemVO();
            item.setSkuId(line.skuId());
            item.setProductId(line.product().getId());
            item.setName(line.product().getName());
            item.setSpecText(line.sku().getSpecText());
            item.setPrice(price);
            item.setQuantity(line.quantity());
            item.setSubtotal(subtotal);
            items.add(item);
            goodsAmount = goodsAmount.add(subtotal);
        }
        goodsAmount = AmountSupport.money(goodsAmount);

        BigDecimal discountAmount = AmountSupport.zero();
        BigDecimal net = goodsAmount.subtract(discountAmount);
        PointDeductVO pointDeduct = pointDeduct(userId, request.getUsedPoints(), net);
        BigDecimal freightAmount = items.isEmpty()
            ? AmountSupport.zero()
            : AmountSupport.freight(goodsAmount, discountAmount, deliveryType);

        OrderPreviewVO vo = new OrderPreviewVO();
        vo.setAddress(address);
        vo.setItems(items);
        vo.setGoodsAmount(goodsAmount);
        vo.setDiscountAmount(discountAmount);
        vo.setPointDeduct(pointDeduct);
        vo.setFreightAmount(freightAmount);
        vo.setPayAmount(AmountSupport.payAmount(goodsAmount, discountAmount,
            pointDeduct.getDeductAmount(), freightAmount));
        vo.setFreeShipping(items.isEmpty() || freightAmount.signum() == 0);
        vo.setThresholdGap(AmountSupport.thresholdGap(goodsAmount, discountAmount));
        vo.setDeliveryOptions(deliveryOptions());
        vo.setDeliverySlots(ShopConfigSupport.DELIVERY_SLOTS);
        vo.setCoupons(List.of()); // 8203，券能力未开通
        vo.setInvoiceEnabled(true);
        vo.setPayDeadlineMinutes(ShopConfigSupport.ORDER_HOLD_MINUTES);
        vo.setPriceChanged(assessment.priceChanged());
        vo.setInvalid(assessment.invalid());
        return vo;
    }

    /**
     * 积分抵扣块。
     *
     * <p>{@code usedPoints} 的合法值只有 0 与 100 的整数倍、且落在 [200, 200]——下限 200 分与上限
     * 2.00 元同时成立，所以非 0 就是 200。看起来只剩一个值，但这正是 §1.5 定死的口径，不能因为
     * 「只有一个值」就放宽校验：放宽会让前端滑块传 150 分时除不尽、产生分位以下残值。
     *
     * <p>{@code suggestedPoints} 还要再受「本单商品金额」约束：0.50 元的单子没法抵 2.00 元，
     * 这时建议值回落到 0 而不是让整单变成负数。
     */
    private PointDeductVO pointDeduct(Long userId, Integer requested, BigDecimal net) {
        int available = availablePoints(userId);
        int cap = Math.min(available, ShopConfigSupport.POINTS_DEDUCT_MAX_POINTS);
        while (cap >= ShopConfigSupport.POINTS_DEDUCT_MIN_POINTS
            && AmountSupport.pointDeductAmount(cap).compareTo(net) > 0) {
            cap -= ShopConfigSupport.POINTS_PER_YUAN;
        }
        if (cap < ShopConfigSupport.POINTS_DEDUCT_MIN_POINTS) {
            cap = 0;
        }

        int used = requested == null ? 0 : requested;
        if (used < 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "usedPoints 不能为负数");
        }
        if (used > 0) {
            if (used % ShopConfigSupport.POINTS_PER_YUAN != 0) {
                throw new BizException(ErrorCode.BAD_REQUEST, "积分抵扣需为 100 分的整数倍");
            }
            if (used < ShopConfigSupport.POINTS_DEDUCT_MIN_POINTS) {
                throw new BizException(ErrorCode.BAD_REQUEST,
                    "积分抵扣最少 " + ShopConfigSupport.POINTS_DEDUCT_MIN_POINTS + " 分");
            }
            if (used > ShopConfigSupport.POINTS_DEDUCT_MAX_POINTS) {
                throw new BizException(ErrorCode.BAD_REQUEST,
                    "积分抵扣最多 " + ShopConfigSupport.POINTS_DEDUCT_MAX_POINTS + " 分");
            }
            if (used > available) {
                throw new BizException(ErrorCode.BAD_REQUEST, "积分余额不足");
            }
            if (used > cap) {
                throw new BizException(ErrorCode.BAD_REQUEST, "本单可用积分不足");
            }
        }

        PointDeductVO vo = new PointDeductVO();
        vo.setAvailablePoints(available);
        vo.setMinPoints(ShopConfigSupport.POINTS_DEDUCT_MIN_POINTS);
        vo.setMaxAmount(AmountSupport.money(ShopConfigSupport.POINTS_DEDUCT_MAX_AMOUNT));
        vo.setUsedPoints(used);
        vo.setDeductAmount(AmountSupport.pointDeductAmount(used));
        vo.setSuggestedPoints(cap);
        return vo;
    }

    /** 积分余额：shop 不直连 {@code haiwu_user.USER}，走 {@code UserClient} 只读接口（§5.3）。 */
    private int availablePoints(Long userId) {
        PointBalanceVO balance = userClient.pointBalance(userId).getData();
        if (balance == null || balance.getPoints() == null) {
            return 0;
        }
        return Math.max(balance.getPoints(), 0);
    }

    private static List<DeliveryOptionVO> deliveryOptions() {
        // 文案里的门槛与运费取常量而不是写死字符串：阈值改动后这里跟着变，不会留下旧数字。
        String expressNote = "满 " + ShopConfigSupport.FREE_SHIPPING_THRESHOLD.stripTrailingZeros().toPlainString()
            + " 包邮，否则 " + ShopConfigSupport.BASE_FREIGHT_AMOUNT.stripTrailingZeros().toPlainString() + " 元";
        return List.of(
            deliveryOption(ShopConfigSupport.DELIVERY_EXPRESS, "普通快递", AmountSupport.zero(), expressNote),
            deliveryOption(ShopConfigSupport.DELIVERY_MORNING, "次晨达",
                AmountSupport.money(ShopConfigSupport.DELIVERY_MORNING_EXTRA_FEE),
                "今日下单，次日 12 点前送达"),
            deliveryOption(ShopConfigSupport.DELIVERY_PICKUP, "门店自提", AmountSupport.zero(),
                "杭州西湖文三路店"));
    }

    private static DeliveryOptionVO deliveryOption(String type, String label, BigDecimal extraFee, String note) {
        DeliveryOptionVO vo = new DeliveryOptionVO();
        vo.setType(type);
        vo.setLabel(label);
        vo.setExtraFee(extraFee);
        vo.setNote(note);
        return vo;
    }

    /** 配送方式白名单：DB 有 CHECK，请求侧先挡，避免把非法值带到 SQL 约束才报 400。 */
    private static String previewDeliveryType(OrderPreviewRequest request) {
        String type = request.getDeliveryType();
        if (type == null || type.isBlank()) {
            return ShopConfigSupport.DELIVERY_EXPRESS;
        }
        if (!ShopConfigSupport.DELIVERY_EXPRESS.equals(type)
            && !ShopConfigSupport.DELIVERY_MORNING.equals(type)
            && !ShopConfigSupport.DELIVERY_PICKUP.equals(type)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "deliveryType 取值非法");
        }
        return type;
    }

    /** 配送时段白名单：DB 无 CHECK，只能由服务层挡（§1.7）。 */
    private static void assertDeliverySlot(String slot) {
        if (slot != null && !slot.isBlank() && !ShopConfigSupport.DELIVERY_SLOTS.contains(slot)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "deliverySlot 取值非法");
        }
    }

    /** 发票跨字段规则：{@code company} 时抬头与税号必填（{@code 2107}）。 */
    private static void validateInvoice(OrderCreateRequest request) {
        String titleType = emptyToNull(request.getInvoiceTitleType());
        if (titleType == null) {
            return;
        }
        if ("company".equals(titleType)
            && (isBlank(request.getInvoiceTitle()) || isBlank(request.getInvoiceTaxNo()))) {
            throw new BizException(ErrorCode.INVOICE_PARAMS_INVALID);
        }
    }

    // ------------------------------------------------------------------
    // 内部：VO 组装
    // ------------------------------------------------------------------

    private void fillCard(OrderCardVO vo, OrderMain order, List<OrderItem> items, String shopName) {
        vo.setId(order.getId());
        vo.setOrderNo(order.getOrderNo());
        vo.setStatus(order.getStatus());
        vo.setShopId(order.getShopId());
        vo.setShopName(shopName);
        vo.setItemKinds((int) items.stream().map(OrderItem::getSkuId).distinct().count());
        vo.setTotalQuantity(items.stream().mapToInt(item -> orZero(item.getQuantity())).sum());
        vo.setGoodsAmount(AmountSupport.money(order.getGoodsAmount()));
        vo.setDiscountAmount(AmountSupport.money(order.getDiscountAmount()));
        vo.setPointDeductAmount(AmountSupport.money(order.getPointDeductAmount()));
        vo.setFreightAmount(AmountSupport.money(order.getFreightAmount()));
        vo.setPayAmount(AmountSupport.money(order.getPayAmount()));
        vo.setCreatedAt(order.getCreatedAt());
        vo.setPayDeadlineAt(order.getPayDeadlineAt());
        vo.setActions(actions(order));
    }

    /** 动作由服务端按状态机算，前端只读（§4.2.8）。{@code canRefund} 恒 false（{@code 8201}）。 */
    private static OrderActionsVO actions(OrderMain order) {
        OrderActionsVO vo = new OrderActionsVO();
        vo.setCanPay(STATUS_PENDING_PAY.equals(order.getStatus()));
        vo.setCanCancel(isCancelable(order));
        vo.setCanConfirm(STATUS_PENDING_RECV.equals(order.getStatus()));
        vo.setCanRemindShip(STATUS_PENDING_SHIP.equals(order.getStatus()));
        vo.setCanRefund(false);
        return vo;
    }

    private static OrderCardItemVO toCardItem(OrderItem item) {
        OrderCardItemVO vo = new OrderCardItemVO();
        vo.setSkuId(item.getSkuId());
        vo.setName(item.getProductName());
        vo.setSpecText(item.getSpecText());
        vo.setUnitPrice(item.getUnitPrice());
        vo.setQuantity(item.getQuantity());
        vo.setCoverFileId(item.getCoverFileId());
        vo.setImageAlt(item.getImageAlt());
        return vo;
    }

    private static OrderDetailItemVO toDetailItem(OrderItem item) {
        OrderDetailItemVO vo = new OrderDetailItemVO();
        vo.setProductId(item.getProductId());
        vo.setSkuId(item.getSkuId());
        vo.setSkuCode(item.getSkuCode());
        vo.setName(item.getProductName());
        vo.setSpecText(item.getSpecText());
        vo.setCategoryId(item.getCategoryId());
        vo.setPrice(item.getPrice());
        vo.setUnitPrice(item.getUnitPrice());
        vo.setQuantity(item.getQuantity());
        vo.setSubtotal(item.getSubtotal());
        vo.setDiscountAmount(item.getDiscountAmount());
        vo.setPayAmount(item.getPayAmount());
        vo.setRefundedAmount(item.getRefundedAmount());
        vo.setCoverFileId(item.getCoverFileId());
        vo.setImageAlt(item.getImageAlt());
        return vo;
    }

    private static PaymentInfoVO toPaymentInfo(Payment payment) {
        if (payment == null) {
            return null;
        }
        PaymentInfoVO vo = new PaymentInfoVO();
        vo.setPayNo(payment.getPayNo());
        vo.setPayType(payment.getPayType());
        vo.setInstallmentTerms(payment.getInstallmentTerms());
        vo.setStatus(payment.getStatus());
        vo.setAmount(payment.getAmount());
        vo.setPaidAmount(payment.getPaidAmount());
        vo.setRefundAmount(payment.getRefundAmount());
        vo.setChannelTradeNo(payment.getChannelTradeNo());
        vo.setPaidAt(payment.getPaidAt());
        return vo;
    }

    /** 发票块：只落快照三列，没填就返回 null（前端据此隐藏整块）。 */
    private static InvoiceVO toInvoice(OrderMain order) {
        if (order.getInvoiceTitleType() == null) {
            return null;
        }
        InvoiceVO vo = new InvoiceVO();
        vo.setTitleType(order.getInvoiceTitleType());
        vo.setTitle(order.getInvoiceTitle());
        vo.setTaxNo(order.getInvoiceTaxNo());
        return vo;
    }

    /** 物流块：没有运单号就返回 null；{@code eta} 是运营写的可读文本，不做时间解析。 */
    private ExpressVO toExpress(OrderMain order) {
        if (order.getExpressNo() == null && order.getExpressCompany() == null) {
            return null;
        }
        ExpressVO vo = new ExpressVO();
        vo.setCompany(order.getExpressCompany());
        vo.setNo(order.getExpressNo());
        vo.setState(order.getExpressState());
        vo.setEta(order.getExpressEta());
        // 轨迹列由运营/第三方回调写入，元素形状与 ExpressTrackVO 同形
        vo.setTracks(jsonSupport.readList(order.getExpressTracksJson(), ExpressTrackVO.class));
        return vo;
    }

    private Map<Long, String> shopNames(List<OrderMain> orders) {
        Set<Long> shopIds = orders.stream().map(OrderMain::getShopId).filter(Objects::nonNull)
            .collect(Collectors.toSet());
        if (shopIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> names = new LinkedHashMap<>();
        for (Shop shop : shopService.listByIds(shopIds)) {
            names.put(shop.getId(), shop.getDisplayName());
        }
        return names;
    }

    private String shopName(Long shopId) {
        if (shopId == null) {
            return null;
        }
        Shop shop = shopService.getById(shopId);
        return shop == null ? null : shop.getDisplayName();
    }

    private AddressSnapshotVO addressSnapshot(Long addressId, Long userId) {
        AddressSnapshotVO snapshot = userClient.addressSnapshot(addressId, userId).getData();
        if (snapshot == null) {
            throw new BizException(ErrorCode.ADDRESS_NOT_OWNER);
        }
        return snapshot;
    }

    private static AddressPreviewVO toAddressPreview(AddressSnapshotVO snapshot) {
        AddressPreviewVO vo = new AddressPreviewVO();
        vo.setId(snapshot.getAddressId());
        vo.setReceiver(snapshot.getReceiver());
        // 预览是编辑回填场景，手机号明文（§1.10 例外）；订单详情才脱敏
        vo.setPhone(snapshot.getPhone());
        vo.setRegionFullName(snapshot.getRegionText());
        vo.setDetail(snapshot.getDetail());
        // AddressSnapshotVO 没有 addressTag 列，字段保留为 null 以维持线上形状
        vo.setAddressTag(null);
        return vo;
    }

    /**
     * 同步扣/发积分（§5.3 {@code changePoints}，Feign 调用）。
     *
     * <p>P5 之后只剩**一个**调用方：下单扣分。那条必须在 {@link GlobalTransactional} 里当分支
     * 参与方——异步化会让「扣了积分但建单失败」退化成只能靠补偿扫描发现的最终一致，
     * 而路线 §P5 明确要求下单链路全局回滚。发放/回补两类非核心链路已改走
     * {@link PointsMessagePublisher}，不要再往这里加调用。
     */
    private void changePoints(Long userId, int delta, String bizType, String bizId, String remark) {
        PointsChangeRequest request = new PointsChangeRequest();
        request.setUserId(userId);
        request.setPoints(delta);
        request.setBizType(bizType);
        request.setBizId(bizId);
        request.setRemark(remark);
        userClient.changePoints(request);
    }

    /**
     * 发放成长值（§5.3 {@code grantGrowth}，R15 口径：1 元 = 1 成长值）。
     *
     * <p>幂等键在 user 侧（{@code growth:{bizType}:{bizId}} → {@code order_receive:{orderNo}}），
     * shop 不需要自己防重：重复调用会命中幂等键返回 {@code changed=false}，不重复累加。
     *
     * <p>失败**只记日志不抛**，与积分发放同一处理：用户已经确认收货、订单状态已 CAS 推进，
     * 此时把异常抛出去会让调用方看到一个「失败」但状态已变的响应。漏发的成长值由 §5.6 的对账
     * 任务兜底，日志里有 {@code traceId} 与 {@code orderNo} 可追。
     */
    private void grantGrowth(Long userId, int growth, String orderNo) {
        if (growth <= 0) {
            return;
        }
        try {
            GrowthGrantRequest request = new GrowthGrantRequest();
            request.setUserId(userId);
            request.setGrowth(growth);
            request.setBizType(BIZ_GROWTH_RECEIVE);
            request.setBizId(orderNo);
            userClient.grantGrowth(request);
        } catch (RuntimeException e) {
            log.error("确认收货成长值发放失败，需人工对账 orderNo={} growth={} err={}",
                orderNo, growth, e.toString());
        }
    }

    /**
     * P5 故障注入点（{@code haiwu.fault.payment-failure=true} 时生效，默认关闭）。
     *
     * <p>路线 §P5 退出标准要的是「注入支付失败后订单与库存被全局回滚到一致态（可演示用例）」。
     * 位置刻意放在**扣分成功之后、本地建单之前**：此刻 user 库已经提交了「积分减少」的分支，
     * shop 库还什么都没写。抛出去之后 TC 必须把 user 那条分支按 {@code undo_log} 反向补偿回去，
     * 同时 shop 保持干净——两边都能核对才算通过。
     *
     * <p>用 {@link IllegalStateException} 而不是 {@code BizException}：业务异常会被
     * {@code GlobalExceptionHandler} 转成 HTTP 200 的正常响应，看起来像「用户自己的问题」，
     * 而这里要验的是全局回滚，抛出系统异常更符合真实支付网关故障的形状。
     */
    private void injectPaymentFailureIfEnabled(String orderNo) {
        if (!properties.getFault().isPaymentFailure()) {
            return;
        }
        log.warn("故障注入已触发：模拟支付失败以演示全局回滚 orderNo={}", orderNo);
        throw new IllegalStateException("故障注入：模拟支付失败（haiwu.fault.payment-failure=true）");
    }

    private static String cancelReason(OrderCancelRequest request) {
        if (request == null) {
            return null;
        }
        String text = trimToNull(request.getReasonText());
        if (text != null) {
            return text;
        }
        return trimToNull(request.getReasonCode());
    }

    private static BigDecimal parseMoney(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "expectedPayAmount 必填");
        }
        try {
            return AmountSupport.money(new BigDecimal(raw.trim()));
        } catch (NumberFormatException e) {
            throw new BizException(ErrorCode.BAD_REQUEST, "expectedPayAmount 格式非法");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String emptyToNull(String value) {
        return isBlank(value) ? null : value.trim();
    }

    private static int orZero(Integer value) {
        return value == null ? 0 : value;
    }

    private static <T> Map<Long, T> byId(List<T> rows, Function<T, Long> idOf) {
        Map<Long, T> map = new LinkedHashMap<>();
        rows.forEach(row -> map.put(idOf.apply(row), row));
        return map;
    }

    /** 待结算行：{@code sku}/{@code product} 可能为 null（已删除），由 {@link #invalidReason} 判定。 */
    private record Line(Long skuId, int quantity, BigDecimal addedPrice, ProductSku sku, Product product) {
    }

    /** 评估结果：有效行、失效行、价格变动提示。 */
    private record Assessment(List<Line> valid, List<InvalidItemVO> invalid,
        List<PriceChangedVO> priceChanged) {
    }
}
