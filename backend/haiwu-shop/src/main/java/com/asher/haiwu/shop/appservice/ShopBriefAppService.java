package com.asher.haiwu.shop.appservice;

import com.asher.haiwu.client.dto.ShopBriefVO;
import com.asher.haiwu.common.api.ErrorCode;
import com.asher.haiwu.common.exception.BizException;
import com.asher.haiwu.shop.entity.Shop;
import com.asher.haiwu.shop.mapper.ShopMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ShopBriefAppService {
    private final ShopMapper shops;
    public List<ShopBriefVO> brief(List<Long> ids) {
        if (ids == null || ids.isEmpty() || ids.size() > 50 || ids.stream().anyMatch(id -> id == null || id <= 0)) throw new BizException(ErrorCode.BAD_REQUEST);
        return shops.selectList(Wrappers.<Shop>lambdaQuery().in(Shop::getId, ids)).stream()
            .map(s -> new ShopBriefVO(s.getId(), s.getDisplayName() == null ? s.getShopName() : s.getDisplayName(), s.getMainImageFileId(), !"open".equals(s.getStatus()))).toList();
    }
}
