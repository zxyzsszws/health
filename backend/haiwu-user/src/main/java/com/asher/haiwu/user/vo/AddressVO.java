package com.asher.haiwu.user.vo;

import java.time.LocalDateTime;
import lombok.Data;

/**
 * 地址对象（§4.1.4）。列表接口返回**明文 phone**——本人编辑回填需要（§1.10：脱敏只针对
 * 展示位与订单快照，「明文只在 GET /address 的编辑回填与下单快照写入时返回」）。
 *
 * <p>生成列 {@code default_uk}、软删标记 {@code deletedAt} 物理不存在于 VO（§1.10）。
 */
@Data
public class AddressVO {

    private Long id;
    private String receiver;
    /** 明文，编辑回填专用（§1.10） */
    private String phone;
    private Long regionId;
    /** REGION.full_name，空格分隔（"浙江省 杭州市 西湖区"） */
    private String regionFullName;
    private String detail;
    private String postcode;
    private String addressTag;
    /** boolean（R5，tinyint 0/1 转布尔） */
    private Boolean isDefault;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
