package com.asher.haiwu.shop.appservice;

import com.asher.haiwu.common.api.ErrorCode;
import com.asher.haiwu.common.exception.BizException;
import com.asher.haiwu.shop.dto.CartAddRequest;
import com.asher.haiwu.shop.dto.CartBatchRemoveRequest;
import com.asher.haiwu.shop.dto.CartCheckedRequest;
import com.asher.haiwu.shop.dto.CartMergeRequest;
import com.asher.haiwu.shop.dto.CartQuantityRequest;
import com.asher.haiwu.shop.entity.CartItem;
import com.asher.haiwu.shop.entity.Product;
import com.asher.haiwu.shop.entity.ProductSku;
import com.asher.haiwu.shop.entity.Shop;
import com.asher.haiwu.shop.mapper.CartItemMapper;
import com.asher.haiwu.shop.service.CartItemService;
import com.asher.haiwu.shop.service.ProductService;
import com.asher.haiwu.shop.service.ProductSkuService;
import com.asher.haiwu.shop.service.ShopService;
import com.asher.haiwu.shop.support.AmountSupport;
import com.asher.haiwu.shop.support.ShopConfigSupport;
import com.asher.haiwu.shop.vo.CartGroupVO;
import com.asher.haiwu.shop.vo.CartLineVO;
import com.asher.haiwu.shop.vo.CartSummaryVO;
import com.asher.haiwu.shop.vo.CartVO;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 购物车（API接口文档.md §4.2.5），全部限本人。
 *
 * <p>三条硬口径：
 * <ul>
 *   <li>{@code CART_ITEM} 只存 {@code sku_id}/{@code quantity}/{@code checked}，展示字段每次实时
 *       取商品表——所以 {@code GET} 是聚合接口，商品改名改价立刻反映。</li>
 *   <li>汇总金额**只算 {@code checked=1} 且商品/SKU 均在售的行**；失效行留在 {@code lines} 里
 *       但 {@code checked} 强制 false，让前端置灰提示。</li>
 *   <li>写入一律走 {@link CartItemMapper#upsert} 或带 {@code user_id} 条件的 CAS 语句，
 *       越权与不存在都表现为影响行数 0，不泄露「别人的购物车里有没有这件」。</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class CartAppService {

    private static final String STATUS_ON_SALE = "on_sale";
    private static final String STATUS_OFF_SALE = "off_sale";
    private static final int CHECKED = 1;
    private static final int UNCHECKED = 0;

    private final CartItemService cartItemService;
    private final CartItemMapper cartItemMapper;
    private final ProductService productService;
    private final ProductSkuService productSkuService;
    private final ShopService shopService;

    /** 整车载荷：按 {@code PRODUCT.shop_id} 分组，汇总按 {@code checked=1} 的有效行计算。 */
    public CartVO view(Long userId) {
        List<CartItem> rows = cartItemService.list(Wrappers.<CartItem>lambdaQuery()
            .eq(CartItem::getUserId, userId)
            .orderByDesc(CartItem::getAddedAt)
            .orderByDesc(CartItem::getId));
        if (rows.isEmpty()) {
            return emptyCart();
        }

        Map<Long, ProductSku> skus = byId(productSkuService.listByIds(
            rows.stream().map(CartItem::getSkuId).collect(Collectors.toSet())), ProductSku::getId);
        // SKU 可能已被物理删除（CART_ITEM 的 FK 是逻辑引用），此时 productId 取 CART_ITEM 冗余列。
        Map<Long, Product> products = byId(productService.listByIds(
            rows.stream().map(row -> productIdOf(row, skus)).filter(java.util.Objects::nonNull)
                .collect(Collectors.toSet())), Product::getId);
        Map<Long, Shop> shops = byId(shopService.listByIds(
            products.values().stream().map(Product::getShopId).filter(java.util.Objects::nonNull)
                .collect(Collectors.toSet())), Shop::getId);

        Map<Long, CartGroupVO> groups = new LinkedHashMap<>();
        List<CartLineVO> validLines = new ArrayList<>();
        for (CartItem row : rows) {
            ProductSku sku = skus.get(row.getSkuId());
            Product product = products.get(productIdOf(row, skus));
            CartLineVO line = toLine(row, sku, product);
            if (line.getChecked()) {
                validLines.add(line);
            }
            Long shopId = product == null ? null : product.getShopId();
            // 商品被物理删除时没有 shop_id 可归组，落到 shopId=null 的「失效商品」组，前端同样置灰。
            CartGroupVO group = groups.computeIfAbsent(shopId, key -> {
                CartGroupVO created = new CartGroupVO();
                created.setShopId(key);
                Shop shop = key == null ? null : shops.get(key);
                created.setShopName(shop == null ? null : shop.getDisplayName());
                created.setShopType(shop == null ? null : shop.getShopType());
                created.setLines(new ArrayList<>());
                return created;
            });
            group.getLines().add(line);
        }

        CartVO vo = new CartVO();
        vo.setGroups(new ArrayList<>(groups.values()));
        vo.setSummary(summary(rows, validLines));
        return vo;
    }

    /**
     * 加购：{@code uk_user_sku} upsert 累加。
     *
     * <p>行数上限只对**新增 SKU** 生效；已存在的行累加不占新行。
     */
    @Transactional(rollbackFor = Exception.class)
    public void add(Long userId, CartAddRequest request) {
        ProductSku sku = requireOnSaleSku(request.getSkuId());
        Product product = requireOnSaleProduct(sku.getProductId());
        int quantity = request.getQuantity();
        if (quantity < 1 || quantity > ShopConfigSupport.MAX_LINE_QUANTITY) {
            throw new BizException(ErrorCode.QUANTITY_INVALID);
        }

        CartItem existing = cartItemMapper.selectOne(userId, sku.getId());
        if (existing == null && cartItemMapper.countByUser(userId) >= ShopConfigSupport.CART_MAX_LINES) {
            throw new BizException(ErrorCode.CART_LINE_LIMIT_EXCEEDED);
        }
        int merged = (existing == null ? 0 : existing.getQuantity()) + quantity;
        assertQuantityWithinStock(merged, sku);

        cartItemMapper.upsert(userId, product.getId(), sku.getId(), quantity, CHECKED, sku.getPrice());
    }

    /** 改数量：不累加，直接覆盖。数量范围 1–min(stock,999)，否则 {@code 2008}。 */
    @Transactional(rollbackFor = Exception.class)
    public void updateQuantity(Long userId, Long skuId, CartQuantityRequest request) {
        ProductSku sku = requireOnSaleSku(skuId);
        int quantity = request.getQuantity();
        if (quantity < 1 || quantity > ShopConfigSupport.MAX_LINE_QUANTITY) {
            throw new BizException(ErrorCode.QUANTITY_INVALID);
        }
        assertQuantityWithinStock(quantity, sku);
        if (cartItemMapper.updateQuantity(userId, skuId, quantity) == 0) {
            throw new BizException(ErrorCode.SKU_NOT_FOUND);
        }
    }

    /** 勾选单行。已下架的行不允许被勾选（{@code 2004}），避免失效商品混进结算。 */
    @Transactional(rollbackFor = Exception.class)
    public void updateChecked(Long userId, Long skuId, CartCheckedRequest request) {
        int checked = Boolean.TRUE.equals(request.getChecked()) ? CHECKED : UNCHECKED;
        if (checked == CHECKED) {
            ProductSku sku = productSkuService.getById(skuId);
            if (sku == null) {
                throw new BizException(ErrorCode.SKU_NOT_FOUND);
            }
            if (!STATUS_ON_SALE.equals(sku.getStatus())) {
                throw new BizException(ErrorCode.SKU_OFF_SALE);
            }
            Product product = productService.getById(sku.getProductId());
            if (product != null && !STATUS_ON_SALE.equals(product.getStatus())) {
                throw new BizException(ErrorCode.PRODUCT_OFF_SALE);
            }
        }
        if (cartItemMapper.updateChecked(userId, skuId, checked) == 0) {
            throw new BizException(ErrorCode.SKU_NOT_FOUND);
        }
    }

    /**
     * 全选/全不选。只改**在售**的行：全选时把失效行也勾上会让 {@code summary} 与页面显示不一致，
     * 而失效行本来就该被排除在结算之外。
     */
    @Transactional(rollbackFor = Exception.class)
    public void updateCheckedAll(Long userId, CartCheckedRequest request) {
        int checked = Boolean.TRUE.equals(request.getChecked()) ? CHECKED : UNCHECKED;
        if (checked == UNCHECKED) {
            cartItemMapper.updateCheckedAll(userId, UNCHECKED);
            return;
        }
        List<CartItem> rows = cartItemService.list(Wrappers.<CartItem>lambdaQuery()
            .eq(CartItem::getUserId, userId));
        for (CartItem row : rows) {
            ProductSku sku = productSkuService.getById(row.getSkuId());
            if (sku != null && STATUS_ON_SALE.equals(sku.getStatus())) {
                cartItemMapper.updateChecked(userId, row.getSkuId(), CHECKED);
            }
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void remove(Long userId, Long skuId) {
        // 删不存在的行不报错：用户重复点删除是常态，幂等比精确报错更有用。
        cartItemService.remove(Wrappers.<CartItem>lambdaQuery()
            .eq(CartItem::getUserId, userId)
            .eq(CartItem::getSkuId, skuId));
    }

    @Transactional(rollbackFor = Exception.class)
    public void batchRemove(Long userId, CartBatchRemoveRequest request) {
        cartItemService.remove(Wrappers.<CartItem>lambdaQuery()
            .eq(CartItem::getUserId, userId)
            .in(CartItem::getSkuId, request.getSkuIds()));
    }

    /**
     * 登录后合并本地车：冲突按数量相加，**全有或全无**。
     *
     * <p>先算出合并后的总行数，超 {@code cart_max_lines} 直接 {@code 2006} 且一行不写——
     * 部分合并会让用户以为本地车已经同步完，比直接失败更难排查。
     */
    @Transactional(rollbackFor = Exception.class)
    public void merge(Long userId, CartMergeRequest request) {
        Map<Long, Integer> incoming = new LinkedHashMap<>();
        for (CartMergeRequest.Item item : request.getItems()) {
            incoming.merge(item.getSkuId(), item.getQuantity(), Integer::sum);
        }

        List<CartItem> existing = cartItemService.list(Wrappers.<CartItem>lambdaQuery()
            .eq(CartItem::getUserId, userId));
        Map<Long, CartItem> existingBySku = byId(existing, CartItem::getSkuId);
        Set<Long> resultSkus = new java.util.HashSet<>(existingBySku.keySet());
        resultSkus.addAll(incoming.keySet());
        if (resultSkus.size() > ShopConfigSupport.CART_MAX_LINES) {
            throw new BizException(ErrorCode.CART_LINE_LIMIT_EXCEEDED);
        }

        for (Map.Entry<Long, Integer> entry : incoming.entrySet()) {
            ProductSku sku = requireOnSaleSku(entry.getKey());
            Product product = requireOnSaleProduct(sku.getProductId());
            int quantity = entry.getValue();
            CartItem hit = existingBySku.get(entry.getKey());
            int merged = (hit == null ? 0 : hit.getQuantity()) + quantity;
            assertQuantityWithinStock(merged, sku);
            cartItemMapper.upsert(userId, product.getId(), sku.getId(), quantity, CHECKED, sku.getPrice());
        }
    }

    private ProductSku requireOnSaleSku(Long skuId) {
        ProductSku sku = productSkuService.getById(skuId);
        if (sku == null) {
            throw new BizException(ErrorCode.SKU_NOT_FOUND);
        }
        if (!STATUS_ON_SALE.equals(sku.getStatus())) {
            throw new BizException(ErrorCode.SKU_OFF_SALE);
        }
        return sku;
    }

    private Product requireOnSaleProduct(Long productId) {
        Product product = productService.getById(productId);
        if (product == null) {
            throw new BizException(ErrorCode.PRODUCT_NOT_FOUND);
        }
        if (STATUS_OFF_SALE.equals(product.getStatus())) {
            throw new BizException(ErrorCode.PRODUCT_OFF_SALE);
        }
        if (!STATUS_ON_SALE.equals(product.getStatus())) {
            throw new BizException(ErrorCode.PRODUCT_NOT_FOUND);
        }
        return product;
    }

    /** 数量上限取 {@code min(stock, 999)}；库存为 0 时任何数量都不合法。 */
    private static void assertQuantityWithinStock(int quantity, ProductSku sku) {
        int stock = sku.getStock() == null ? 0 : sku.getStock();
        int cap = Math.min(stock, ShopConfigSupport.MAX_LINE_QUANTITY);
        if (quantity < 1 || quantity > cap) {
            throw new BizException(ErrorCode.QUANTITY_INVALID);
        }
    }

    private CartLineVO toLine(CartItem row, ProductSku sku, Product product) {
        CartLineVO line = new CartLineVO();
        line.setSkuId(row.getSkuId());
        line.setProductId(product == null ? row.getProductId() : product.getId());
        line.setSkuCode(sku == null ? null : sku.getSkuCode());
        line.setName(product == null ? null : product.getName());
        line.setSpecText(sku == null ? null : sku.getSpecText());
        line.setPrice(sku == null ? null : sku.getPrice());
        line.setAddedPrice(row.getAddedPrice());
        line.setPriceDropAmount(priceDrop(row.getAddedPrice(), sku == null ? null : sku.getPrice()));
        line.setQuantity(row.getQuantity());
        line.setStock(sku == null ? 0 : sku.getStock());
        line.setProductStatus(product == null ? STATUS_OFF_SALE : product.getStatus());
        line.setSkuStatus(sku == null ? STATUS_OFF_SALE : sku.getStatus());
        line.setMainImageFileId(product == null ? null : product.getMainImageFileId());
        line.setImageAlt(product == null ? null : product.getImageAlt());
        line.setFreeShipping(product != null && product.getFreeShipping() != null
            && product.getFreeShipping() == 1);
        // 任一为 off_sale（含商品被物理删除）就强制未勾选：失效行绝不参与结算。
        boolean valid = STATUS_ON_SALE.equals(line.getProductStatus())
            && STATUS_ON_SALE.equals(line.getSkuStatus());
        line.setChecked(valid && row.getChecked() != null && row.getChecked() == CHECKED);
        return line;
    }

    /** {@code addedPrice − price}，正数表示降价；只有真的降价才给正数，涨价不给负数。 */
    private static BigDecimal priceDrop(BigDecimal addedPrice, BigDecimal price) {
        if (addedPrice == null || price == null) {
            return AmountSupport.zero();
        }
        BigDecimal drop = AmountSupport.money(addedPrice).subtract(AmountSupport.money(price));
        return drop.signum() > 0 ? drop : AmountSupport.zero();
    }

    /**
     * 汇总：{@code count} 是全部行数量之和，{@code selectedCount}/{@code goodsAmount} 只算有效勾选行。
     *
     * <p>购物车不做积分抵扣（{@code pointDeductAmount} 恒 0），积分抵扣只发生在结算预览。
     */
    private CartSummaryVO summary(List<CartItem> allRows, List<CartLineVO> validLines) {
        BigDecimal goodsAmount = validLines.stream()
            .map(line -> AmountSupport.multiply(line.getPrice(), line.getQuantity()))
            .reduce(AmountSupport.zero(), BigDecimal::add);
        goodsAmount = AmountSupport.money(goodsAmount);
        BigDecimal discountAmount = AmountSupport.zero();
        BigDecimal pointDeductAmount = AmountSupport.zero();
        BigDecimal freightAmount = validLines.isEmpty()
            ? AmountSupport.zero()
            : AmountSupport.freight(goodsAmount, discountAmount, ShopConfigSupport.DELIVERY_EXPRESS);

        CartSummaryVO summary = new CartSummaryVO();
        summary.setCount(allRows.stream().mapToInt(CartItem::getQuantity).sum());
        summary.setSelectedCount(validLines.stream().mapToInt(CartLineVO::getQuantity).sum());
        summary.setGoodsAmount(goodsAmount);
        summary.setDiscountAmount(discountAmount);
        summary.setPointDeductAmount(pointDeductAmount);
        summary.setFreightAmount(freightAmount);
        summary.setPayAmount(AmountSupport.payAmount(goodsAmount, discountAmount, pointDeductAmount, freightAmount));
        summary.setFreeShipping(validLines.isEmpty() || freightAmount.signum() == 0);
        summary.setThresholdGap(AmountSupport.thresholdGap(goodsAmount, discountAmount));
        summary.setCartMaxLines(ShopConfigSupport.CART_MAX_LINES);
        summary.setLowStockThreshold(ShopConfigSupport.LOW_STOCK_THRESHOLD);
        summary.setApplicableCoupons(List.of()); // 8203，券能力未开通
        return summary;
    }

    private static CartVO emptyCart() {
        CartVO vo = new CartVO();
        vo.setGroups(List.of());
        CartSummaryVO summary = new CartSummaryVO();
        summary.setCount(0);
        summary.setSelectedCount(0);
        summary.setGoodsAmount(AmountSupport.zero());
        summary.setDiscountAmount(AmountSupport.zero());
        summary.setPointDeductAmount(AmountSupport.zero());
        summary.setFreightAmount(AmountSupport.zero());
        summary.setPayAmount(AmountSupport.zero());
        summary.setFreeShipping(true);
        summary.setThresholdGap(AmountSupport.thresholdGap(AmountSupport.zero(), AmountSupport.zero()));
        summary.setCartMaxLines(ShopConfigSupport.CART_MAX_LINES);
        summary.setLowStockThreshold(ShopConfigSupport.LOW_STOCK_THRESHOLD);
        summary.setApplicableCoupons(List.of());
        vo.setSummary(summary);
        return vo;
    }

    private static Long productIdOf(CartItem row, Map<Long, ProductSku> skus) {
        ProductSku sku = skus.get(row.getSkuId());
        return sku == null ? row.getProductId() : sku.getProductId();
    }

    private static <T> Map<Long, T> byId(List<T> rows, Function<T, Long> idOf) {
        Map<Long, T> map = new LinkedHashMap<>();
        rows.forEach(row -> map.put(idOf.apply(row), row));
        return map;
    }
}
