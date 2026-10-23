package com.asher.haiwu.shop.vo;

import lombok.Data;

/** 物流轨迹项 {@code {time,label,city}}。 */
@Data
public class ExpressTrackVO {

    private String time;
    private String label;
    private String city;
}
