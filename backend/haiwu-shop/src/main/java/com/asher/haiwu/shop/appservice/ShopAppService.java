package com.asher.haiwu.shop.appservice;

import com.asher.haiwu.common.api.ErrorCode;
import com.asher.haiwu.common.api.PageResult;
import com.asher.haiwu.common.exception.BizException;
import com.asher.haiwu.shop.entity.Shop;
import com.asher.haiwu.shop.service.ShopService;
import com.asher.haiwu.shop.support.JsonSupport;
import com.asher.haiwu.shop.vo.LabelValueVO;
import com.asher.haiwu.shop.vo.ProductCardVO;
import com.asher.haiwu.shop.vo.ShopVO;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 店铺列表 / 详情 / 店内商品（API接口文档.md §4.2.4），免鉴权，只读无事务。
 *
 * <p>{@code followerCount} 恒 0——v1.5 无 {@code USER_FOLLOW} 表，关注能力走 {@code 8202}。
 * {@code qualifications}/{@code notices} 是 JSON 列，整块读写，从不按条件查。
 */
@Service
@RequiredArgsConstructor
public class ShopAppService {

    private static final String STATUS_OPEN = "open";

    private final ShopService shopService;
    private final ProductAppService productAppService;
    private final JsonSupport jsonSupport;

    /** §4.2.4 列表：只下发 {@code status='open'}，种子仅 1 行。 */
    public PageResult<ShopVO> list(int page, int pageSize) {
        Page<Shop> result = shopService.page(Page.of(page, pageSize), Wrappers.<Shop>lambdaQuery()
            .eq(Shop::getStatus, STATUS_OPEN)
            .orderByAsc(Shop::getId));
        List<ShopVO> records = new ArrayList<>(result.getRecords().size());
        result.getRecords().forEach(shop -> records.add(toVO(shop)));
        return PageResult.of(result.getTotal(), page, pageSize, records);
    }

    public ShopVO detail(Long shopId) {
        Shop shop = shopService.getById(shopId);
        if (shop == null || !STATUS_OPEN.equals(shop.getStatus())) {
            throw new BizException(ErrorCode.NOT_FOUND, "店铺不存在或已关闭");
        }
        return toVO(shop);
    }

    /** 店内商品，复用 §4.2.1 的卡片 VO 与排序白名单。 */
    public PageResult<ProductCardVO> products(Long shopId, String sortBy, int page, int pageSize) {
        detail(shopId); // 店铺不存在/关闭时直接报错，避免返回空列表让前端以为「店里没货」
        return productAppService.pageOfShop(shopId, sortBy, page, pageSize);
    }

    private ShopVO toVO(Shop shop) {
        ShopVO vo = new ShopVO();
        vo.setId(shop.getId());
        vo.setShopNo(shop.getShopNo());
        vo.setShopName(shop.getShopName());
        vo.setDisplayName(shop.getDisplayName());
        vo.setBrandName(shop.getBrandName());
        vo.setShopType(shop.getShopType());
        vo.setTagline(shop.getTagline());
        vo.setPlace(shop.getPlace());
        vo.setSinceYear(shop.getSinceYear());
        vo.setFollowerCount(0);
        vo.setPositiveRate(shop.getPositiveRate());
        vo.setShipHours(shop.getShipHours());
        vo.setMainImageFileId(shop.getMainImageFileId());
        vo.setQualifications(jsonSupport.readList(shop.getQualifications(), LabelValueVO.class));
        vo.setNotices(jsonSupport.readList(shop.getNotices(), String.class));
        vo.setStatus(shop.getStatus());
        return vo;
    }
}
