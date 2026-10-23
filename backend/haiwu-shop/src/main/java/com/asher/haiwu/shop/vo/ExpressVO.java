package com.asher.haiwu.shop.vo;

import java.util.List;
import lombok.Data;

/**
 * 物流块（API接口文档.md §4.2.10），源 {@code ORDER_MAIN.express_*} + {@code express_tracks_json}。
 * {@code eta} 是**可读文本**不是 datetime；{@code state} 无 CHECK，服务层自限。
 */
@Data
public class ExpressVO {

    private String company;
    private String no;
    private String state;
    private String eta;
    private List<ExpressTrackVO> tracks;
}
