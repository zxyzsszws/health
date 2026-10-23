package com.asher.haiwu.shop.vo;

import java.math.BigDecimal;
import lombok.Data;

/**
 * 积分抵扣块（API接口文档.md §4.2.6）。
 *
 * <p>{@code suggestedPoints} = 不超 {@code maxAmount} 前提下的最优抵扣值，前端滑块默认值用它。
 * {@code availablePoints} 是用户当前积分余额——shop 不直连 {@code haiwu_user.USER}，由
 * {@code UserClient.pointBalance(userId)} 内部接口（{@code GET /internal/v1/points/{userId}/balance}）取得。
 */
@Data
public class PointDeductVO {

    private Integer availablePoints;
    private Integer minPoints;
    private BigDecimal maxAmount;
    private Integer usedPoints;
    private BigDecimal deductAmount;
    private Integer suggestedPoints;
}
