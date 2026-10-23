package com.asher.haiwu.shop.vo;

import java.util.List;
import lombok.Data;

/** 首页楼层：{@code categoryIds} 下发前已剔除不存在或非 active 的分类（§4.2.2）。 */
@Data
public class HomeFloorVO {

    private String title;
    private List<String> categoryIds;
}
