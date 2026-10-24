package com.asher.haiwu.shop.appservice;

import com.asher.haiwu.client.dto.ProductBriefVO;
import com.asher.haiwu.common.api.ErrorCode;
import com.asher.haiwu.common.api.PageResult;
import com.asher.haiwu.common.exception.BizException;
import com.asher.haiwu.shop.entity.Product;
import com.asher.haiwu.shop.entity.ProductCategory;
import com.asher.haiwu.shop.entity.ProductSku;
import com.asher.haiwu.shop.entity.Shop;
import com.asher.haiwu.shop.service.ProductCategoryService;
import com.asher.haiwu.shop.service.ProductService;
import com.asher.haiwu.shop.service.ProductSkuService;
import com.asher.haiwu.shop.service.ShopService;
import com.asher.haiwu.shop.support.JsonSupport;
import com.asher.haiwu.shop.support.ShopConfigSupport;
import com.asher.haiwu.shop.vo.ConstitutionMatchVO;
import com.asher.haiwu.shop.vo.DetailBlockVO;
import com.asher.haiwu.shop.vo.GalleryImageVO;
import com.asher.haiwu.shop.vo.HighlightVO;
import com.asher.haiwu.shop.vo.HomeConfigVO;
import com.asher.haiwu.shop.vo.HomeFloorVO;
import com.asher.haiwu.shop.vo.LabelValueVO;
import com.asher.haiwu.shop.vo.ProductCardVO;
import com.asher.haiwu.shop.vo.ProductDetailVO;
import com.asher.haiwu.shop.vo.ProductSkuVO;
import com.asher.haiwu.shop.vo.ReviewTagVO;
import com.asher.haiwu.shop.vo.ServicePromiseVO;
import com.asher.haiwu.shop.vo.ShopBriefVO;
import com.asher.haiwu.shop.vo.SkuGroupVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 商品列表 / 详情 / 首页聚合（API接口文档.md §4.2.1–§4.2.3），免鉴权，只读无事务。
 *
 * <p>三条贯穿全类的口径：
 * <ul>
 *   <li>对外只见 {@code status='on_sale'} 且未软删的商品（{@code @TableLogic} 已自动过滤
 *       {@code deleted_at}）。</li>
 *   <li>卡片上的 {@code price}/{@code listPrice}/{@code stock} 读 {@code PRODUCT} 的**冗余聚合列**，
 *       不在查询时重算——文档明确「写入只能经商品服务」。</li>
 *   <li>{@code skuCode} 是**最低价 SKU 的编码**（R12 前端本地素材映射 key），需要按商品批量取一次
 *       SKU 再挑最便宜的，不能拿商品 id 顶替。</li>
 * </ul>
 *
 * <p>首页运营位读 {@link ShopConfigSupport#HOME_FLOORS}：{@code home_config_json} 在
 * {@code haiwu_user.SYS_CONFIG}，跨库直读违反铁律且 §5.2 调用矩阵封闭，P1 用常量镜像。
 */
@Service
@RequiredArgsConstructor
public class ProductAppService {

    private static final String STATUS_ON_SALE = "on_sale";
    private static final String STATUS_OFF_SALE = "off_sale";
    private static final String CATEGORY_ACTIVE = "active";
    private static final int KEYWORD_MAX = 50;
    /** 内部摘要单次上限（§5.4：≤50 个）。 */
    private static final int INTERNAL_BRIEF_MAX = 50;
    private static final String SORT_COMPOSITE = "composite";
    private static final String SORT_SALES = "sales";
    private static final String SORT_PRICE_ASC = "priceAsc";
    private static final String SORT_PRICE_DESC = "priceDesc";
    private static final String SORT_NEWEST = "newest";

    private final ProductService productService;
    private final ProductSkuService productSkuService;
    private final ProductCategoryService productCategoryService;
    private final ShopService shopService;
    private final JsonSupport jsonSupport;

    /**
     * §4.2.1 列表。{@code categoryId} 一级含子级、二级精确；不存在的分类返回空分页（不报 2001）。
     */
    public PageResult<ProductCardVO> list(Long categoryId, Long shopId, String keyword, String sortBy,
        int page, int pageSize) {
        LambdaQueryWrapper<Product> wrapper = Wrappers.<Product>lambdaQuery()
            .eq(Product::getStatus, STATUS_ON_SALE);
        if (shopId != null) {
            wrapper.eq(Product::getShopId, shopId);
        }
        if (categoryId != null) {
            List<Long> scope = categoryScope(categoryId);
            if (scope.isEmpty()) {
                return PageResult.of(0, page, pageSize, List.of());
            }
            wrapper.in(Product::getCategoryId, scope);
        }
        if (keyword != null && !keyword.isBlank()) {
            String trimmed = keyword.trim();
            if (trimmed.length() > KEYWORD_MAX) {
                throw new BizException(ErrorCode.BAD_REQUEST, "keyword 需为 1–50 字");
            }
            wrapper.and(w -> w.like(Product::getName, trimmed).or().like(Product::getSubtitle, trimmed));
        }
        applySort(wrapper, sortBy);

        Page<Product> result = productService.page(Page.of(page, pageSize), wrapper);
        return PageResult.of(result.getTotal(), page, pageSize, toCards(result.getRecords()));
    }

    /**
     * §4.2.3 详情。{@code 2001} 不存在/未发布（{@code draft}）；{@code 2002} 已下架，
     * {@code data} 仍带卡片概要，供详情页展示「已下架」文案。
     */
    public ProductDetailVO detail(Long productId) {
        Product product = productService.getById(productId);
        if (product == null) {
            throw new BizException(ErrorCode.PRODUCT_NOT_FOUND);
        }
        if (STATUS_OFF_SALE.equals(product.getStatus())) {
            ProductCardVO card = toCards(List.of(product)).get(0);
            throw new BizException(ErrorCode.PRODUCT_OFF_SALE, ErrorCode.PRODUCT_OFF_SALE.getMessage(), card);
        }
        if (!STATUS_ON_SALE.equals(product.getStatus())) {
            // draft：还没上架的商品对外就是「不存在」，不泄露运营中的草稿。
            throw new BizException(ErrorCode.PRODUCT_NOT_FOUND);
        }

        ProductDetailVO vo = new ProductDetailVO();
        fillCard(vo, product, categoryNames(List.of(product.getCategoryId())),
            lowestPriceSkus(List.of(productId)));
        vo.setDescription(product.getDescription());
        vo.setGallery(jsonSupport.readList(product.getGalleryJson(), GalleryImageVO.class));
        vo.getGallery().forEach(image -> image.setUrl(mediaUrl(image.getFileId())));
        vo.setSkuGroups(jsonSupport.readList(product.getSpecGroupsJson(), SkuGroupVO.class));
        vo.setSkus(skusOf(productId));
        vo.setAttributes(jsonSupport.readList(product.getAttributes(), LabelValueVO.class));
        vo.setServices(jsonSupport.readList(product.getServices(), ServicePromiseVO.class));
        vo.setHighlights(jsonSupport.readList(product.getHighlights(), HighlightVO.class));
        vo.setDetailBlocks(jsonSupport.readList(product.getDetailBlocks(), DetailBlockVO.class));
        vo.setShop(shopBrief(product.getShopId()));
        vo.setReviewTags(jsonSupport.readList(product.getReviewTagsJson(), ReviewTagVO.class));
        vo.setMatching(jsonSupport.readList(product.getMatchingJson(), ConstitutionMatchVO.class));
        vo.setLowStockThreshold(ShopConfigSupport.LOW_STOCK_THRESHOLD);
        return vo;
    }

    /** §4.2.2 首页运营位：分类 ID 下发前校验存在且 {@code active}，不存在直接剔除而不是报错。 */
    public HomeConfigVO homeConfig() {
        Set<Long> activeIds = productCategoryService.list(Wrappers.<ProductCategory>lambdaQuery()
                .eq(ProductCategory::getStatus, CATEGORY_ACTIVE))
            .stream().map(ProductCategory::getId).collect(Collectors.toSet());

        List<HomeFloorVO> floors = new ArrayList<>();
        for (ShopConfigSupport.HomeFloor floor : ShopConfigSupport.HOME_FLOORS) {
            List<String> ids = floor.categoryIds().stream()
                .filter(activeIds::contains)
                .map(String::valueOf)
                .toList();
            if (ids.isEmpty()) {
                continue;
            }
            HomeFloorVO vo = new HomeFloorVO();
            vo.setTitle(floor.title());
            vo.setCategoryIds(ids);
            floors.add(vo);
        }
        HomeConfigVO vo = new HomeConfigVO();
        vo.setQuickEntries(ShopConfigSupport.HOME_QUICK_ENTRIES);
        vo.setFloors(floors);
        return vo;
    }

    /** §4.2.2 首页主推，{@code limit} 1–12，固定 {@code composite} 排序。 */
    public List<ProductCardVO> recommend(Integer limit) {
        int size = limit == null ? 8 : limit;
        if (size < 1 || size > ShopConfigSupport.RECOMMEND_MAX_LIMIT) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                "limit 需在 1–" + ShopConfigSupport.RECOMMEND_MAX_LIMIT + " 之间");
        }
        LambdaQueryWrapper<Product> wrapper = Wrappers.<Product>lambdaQuery()
            .eq(Product::getStatus, STATUS_ON_SALE);
        applySort(wrapper, SORT_COMPOSITE);
        return toCards(productService.page(Page.of(1, size), wrapper).getRecords());
    }

    /**
     * §4.2.2 按体质选品：v1.5 无套组表，**恒返回空数组**（§7 第 12 条降级）。
     * 保留参数是为了让前端调用形态与 v2 一致，不做校验也不读库。
     */
    public List<ProductCardVO> constitutionKit(String constitution) {
        return List.of();
    }

    /** 店内商品（§4.2.4），复用 §4.2.1 的 VO 与排序。 */
    public PageResult<ProductCardVO> pageOfShop(Long shopId, String sortBy, int page, int pageSize) {
        return list(null, shopId, null, sortBy, page, pageSize);
    }

    /**
     * 内部接口 {@code GET /internal/v1/products/brief}（§5.4）：给一组 id 补名称、价格、规格文本与下架标记。
     *
     * <p>服务 #4（community → shop 帖子关联商品）与 #5（health → shop 调理方案选品）共用同一方法
     * ——两条边的语义完全一致，再造一个只差路径的孪生方法会让这里维护两份同样的查询。
     *
     * <p>三条口径：
     * <ul>
     *   <li><b>下架照样返回</b>，{@code offShelf=true}（「失效项标注而非剔除」，§5.2）——调用方要靠
     *       {@code name} 把「已下架」的商品仍展示出来，直接剔除会让方案页少一块。</li>
     *   <li><b>不存在的 id 不出现在结果里</b>：商品已被删除时，调用方拿不到摘要，自行标失效。</li>
     *   <li>{@code skuIds} 省略时每个商品取**最低价 SKU**（与卡片同口径）；指定时按 {@code (productId, skuId)}
     *       精确匹配，商品在售但该 SKU 已下架同样标 {@code offShelf}。</li>
     * </ul>
     *
     * <p>⚠ 这里**不按 {@code status='on_sale'} 过滤商品**——与公开列表相反。内部调用要的是
     * 「这个 id 现在什么状态」，过滤掉就变成了「不存在」。
     */
    public List<ProductBriefVO> productBrief(List<Long> productIds, List<Long> skuIds) {
        if (productIds == null || productIds.isEmpty()) {
            return List.of();
        }
        List<Long> ids = productIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return List.of();
        }
        if (ids.size() > INTERNAL_BRIEF_MAX) {
            throw new BizException(ErrorCode.BAD_REQUEST, "productIds 最多 " + INTERNAL_BRIEF_MAX + " 个");
        }

        List<Product> products = productService.listByIds(ids);
        if (products.isEmpty()) {
            return List.of();
        }
        Map<Long, ProductSku> chosen = chosenSkus(ids, skuIds);

        List<ProductBriefVO> briefs = new ArrayList<>(products.size());
        for (Product product : products) {
            ProductSku sku = chosen.get(product.getId());
            ProductBriefVO brief = new ProductBriefVO();
            brief.setProductId(product.getId());
            brief.setName(product.getName());
            brief.setMainImageFileId(product.getMainImageFileId());
            if (sku != null) {
                brief.setSkuId(sku.getId());
                brief.setSkuName(sku.getSkuName());
                brief.setSpecText(sku.getSpecText());
                brief.setPrice(sku.getPrice());
                brief.setMarketPrice(sku.getMarketPrice());
            } else {
                // 该商品下没有可用的 SKU：回落到商品冗余列，价格取商品级
                brief.setPrice(product.getPrice());
                brief.setMarketPrice(product.getListPrice());
            }
            brief.setOffShelf(!STATUS_ON_SALE.equals(product.getStatus())
                || (sku != null && !STATUS_ON_SALE.equals(sku.getStatus())));
            briefs.add(brief);
        }
        return briefs;
    }

    /**
     * 选 SKU：指定了 {@code skuIds} 的按 id 精确取（**不限状态**，下架也要能返回并标失效）；
     * 未指定的取该商品最低价在售 SKU。
     */
    private Map<Long, ProductSku> chosenSkus(List<Long> productIds, List<Long> skuIds) {
        Map<Long, ProductSku> chosen = new HashMap<>();
        List<Long> explicitIds = skuIds == null
            ? List.of()
            : skuIds.stream().filter(Objects::nonNull).distinct().toList();
        if (!explicitIds.isEmpty()) {
            for (ProductSku sku : productSkuService.listByIds(explicitIds)) {
                if (productIds.contains(sku.getProductId())) {
                    chosen.putIfAbsent(sku.getProductId(), sku);
                }
            }
        }
        // 未指定 SKU 的商品补最低价在售 SKU；已选中的不覆盖
        List<Long> missing = productIds.stream().filter(id -> !chosen.containsKey(id)).toList();
        if (!missing.isEmpty()) {
            chosen.putAll(lowestPriceSkus(missing));
        }
        return chosen;
    }

    /**
     * 分类筛选范围：一级返回自身 + 全部直接子级；二级返回自身。
     *
     * <p>层级只按 {@code parent_id} 判，不看 {@code level}；{@code hidden} 子级不参与聚合。
     */
    private List<Long> categoryScope(Long categoryId) {
        List<ProductCategory> children = productCategoryService.list(Wrappers.<ProductCategory>lambdaQuery()
            .eq(ProductCategory::getParentId, categoryId)
            .eq(ProductCategory::getStatus, CATEGORY_ACTIVE));
        if (children.isEmpty()) {
            return List.of(categoryId);
        }
        List<Long> scope = new ArrayList<>(children.size() + 1);
        scope.add(categoryId);
        children.forEach(child -> scope.add(child.getId()));
        return scope;
    }

    private void applySort(LambdaQueryWrapper<Product> wrapper, String sortBy) {
        String sort = (sortBy == null || sortBy.isBlank()) ? SORT_COMPOSITE : sortBy;
        if (!ShopConfigSupport.PRODUCT_SORTS.contains(sort)) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                "sortBy 需为 " + String.join(" / ", ShopConfigSupport.PRODUCT_SORTS));
        }
        switch (sort) {
            case SORT_SALES -> wrapper.orderByDesc(Product::getSoldCount);
            case SORT_PRICE_ASC -> wrapper.orderByAsc(Product::getPrice);
            case SORT_PRICE_DESC -> wrapper.orderByDesc(Product::getPrice);
            case SORT_NEWEST -> wrapper.orderByDesc(Product::getCreatedAt);
            // composite：运营权重优先，权重相同再按销量。
            default -> wrapper.orderByDesc(Product::getSortWeight).orderByDesc(Product::getSoldCount);
        }
        // 兜底排序保证分页稳定：同一权重/销量的商品不会在两页之间漂移。
        wrapper.orderByDesc(Product::getId);
    }

    private List<ProductCardVO> toCards(List<Product> products) {
        if (products.isEmpty()) {
            return List.of();
        }
        List<Long> ids = products.stream().map(Product::getId).toList();
        Map<Long, String> categories = categoryNames(
            products.stream().map(Product::getCategoryId).filter(Objects::nonNull).distinct().toList());
        Map<Long, ProductSku> skus = lowestPriceSkus(ids);

        List<ProductCardVO> cards = new ArrayList<>(products.size());
        for (Product product : products) {
            ProductCardVO card = new ProductCardVO();
            fillCard(card, product, categories, skus);
            cards.add(card);
        }
        return cards;
    }

    private void fillCard(ProductCardVO card, Product product, Map<Long, String> categories,
        Map<Long, ProductSku> skus) {
        card.setId(product.getId());
        ProductSku cheapest = skus.get(product.getId());
        if (cheapest != null) {
            card.setSkuId(cheapest.getId());
            card.setSkuCode(cheapest.getSkuCode());
        }
        card.setName(product.getName());
        card.setSubtitle(product.getSubtitle());
        card.setCategoryName(categories.get(product.getCategoryId()));
        card.setBrandName(product.getBrandName());
        card.setShopId(product.getShopId());
        card.setPrice(product.getPrice());
        card.setListPrice(product.getListPrice());
        card.setStock(product.getStock());
        card.setSoldCount(product.getSoldCount());
        card.setRating(product.getRating());
        card.setPositiveRate(product.getPositiveRate());
        card.setReviewCount(product.getReviewCount());
        card.setTagNames(jsonSupport.readList(product.getTagNamesJson(), String.class));
        card.setMainImageFileId(product.getMainImageFileId());
        card.setMainImageUrl(mediaUrl(product.getMainImageFileId()));
        card.setImageAlt(product.getImageAlt());
        card.setFreeShipping(product.getFreeShipping() != null && product.getFreeShipping() == 1);
        card.setShipHours(product.getShipHours());
    }

    /**
     * 分类 ID → 展示名。卡片上要的是**一级分类名**（前端 mock 的 {@code category} 就是
     * 养生茶饮 / 药食同源 这类顶级名），所以二级分类向上取到根。
     */
    private Map<Long, String> categoryNames(List<Long> categoryIds) {
        if (categoryIds.isEmpty()) {
            return Map.of();
        }
        List<ProductCategory> rows = productCategoryService.listByIds(categoryIds);
        if (rows.isEmpty()) {
            return Map.of();
        }
        // 二级分类的父级可能不在入参里，单独补查一层（v1.5 只有两级，不会递归）。
        Set<Long> missingParents = rows.stream()
            .map(ProductCategory::getParentId)
            .filter(Objects::nonNull)
            .filter(id -> rows.stream().noneMatch(row -> row.getId().equals(id)))
            .collect(Collectors.toCollection(LinkedHashSet::new));
        List<ProductCategory> parents = missingParents.isEmpty()
            ? List.of()
            : productCategoryService.listByIds(missingParents);
        Map<Long, ProductCategory> byId = new HashMap<>();
        rows.forEach(row -> byId.put(row.getId(), row));
        parents.forEach(row -> byId.put(row.getId(), row));

        Map<Long, String> names = new HashMap<>();
        for (Long id : categoryIds) {
            ProductCategory row = byId.get(id);
            if (row == null) {
                continue;
            }
            ProductCategory parent = row.getParentId() == null ? null : byId.get(row.getParentId());
            names.put(id, parent == null ? row.getName() : parent.getName());
        }
        return names;
    }

    /**
     * 商品 → 最低价在售 SKU。一次批量查完再挑最便宜的，避免 N+1。
     * 没有在售 SKU 的商品不出现在结果里（{@code skuId}/{@code skuCode} 为 null）。
     */
    private Map<Long, ProductSku> lowestPriceSkus(List<Long> productIds) {
        List<ProductSku> skus = productSkuService.list(Wrappers.<ProductSku>lambdaQuery()
            .in(ProductSku::getProductId, productIds)
            .eq(ProductSku::getStatus, STATUS_ON_SALE));
        Map<Long, ProductSku> cheapest = new HashMap<>();
        // 按价格升序后首次出现的那个就是该商品的最低价 SKU。
        skus.stream()
            .sorted(Comparator.comparing(ProductSku::getPrice, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(ProductSku::getId))
            .forEach(sku -> cheapest.putIfAbsent(sku.getProductId(), sku));
        return cheapest;
    }

    private List<ProductSkuVO> skusOf(Long productId) {
        List<ProductSku> skus = productSkuService.list(Wrappers.<ProductSku>lambdaQuery()
            .eq(ProductSku::getProductId, productId)
            .orderByAsc(ProductSku::getPrice)
            .orderByAsc(ProductSku::getId));
        List<ProductSkuVO> vos = new ArrayList<>(skus.size());
        for (ProductSku sku : skus) {
            ProductSkuVO vo = new ProductSkuVO();
            vo.setId(sku.getId());
            vo.setSkuCode(sku.getSkuCode());
            vo.setSkuName(sku.getSkuName());
            vo.setSpecText(sku.getSpecText());
            vo.setSpecPath(sortedSpecPath(sku.getSpecPathJson()));
            vo.setPrice(sku.getPrice());
            vo.setMarketPrice(sku.getMarketPrice());
            vo.setStock(sku.getStock());
            vo.setSales(sku.getSales());
            vo.setWeightGram(sku.getWeightGram());
            vo.setStatus(sku.getStatus());
            vos.add(vo);
        }
        return vos;
    }

    /** {@code specPath} 必须按组名升序——前端 {@code join('|')} 才能唯一定位 SKU（§4.2.3）。 */
    private List<String> sortedSpecPath(String specPathJson) {
        List<String> path = new ArrayList<>(jsonSupport.readList(specPathJson, String.class));
        path.sort(Comparator.comparing(ProductAppService::groupName));
        return path;
    }

    private static String groupName(String segment) {
        int colon = segment.indexOf(':');
        return colon < 0 ? segment : segment.substring(0, colon);
    }

    private String mediaUrl(Long fileId) {
        return fileId == null || fileId == 0 ? null : "/api/v1/shop/media/" + fileId;
    }

    private ShopBriefVO shopBrief(Long shopId) {
        Shop shop = shopService.getById(shopId);
        if (shop == null) {
            return null;
        }
        ShopBriefVO vo = new ShopBriefVO();
        vo.setId(shop.getId());
        vo.setDisplayName(shop.getDisplayName());
        vo.setShopType(shop.getShopType());
        vo.setPositiveRate(shop.getPositiveRate());
        vo.setShipHours(shop.getShipHours());
        // 无 USER_FOLLOW 表，恒 0（§4.2.4）。
        vo.setFollowerCount(0);
        return vo;
    }
}
