package com.asher.haiwu.shop.vo;

import java.util.List;
import lombok.Data;

/** 首页运营位（API接口文档.md §4.2.2），源 {@code SYS_CONFIG.home_config_json}。 */
@Data
public class HomeConfigVO {

    private List<String> quickEntries;
    private List<HomeFloorVO> floors;
}
