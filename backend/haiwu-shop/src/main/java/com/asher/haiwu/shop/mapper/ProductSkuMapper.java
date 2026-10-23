package com.asher.haiwu.shop.mapper;

import com.asher.haiwu.shop.entity.ProductSku;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

/**
 * PRODUCT_SKU 的数据访问接口。
 *
 * <p>库存扣减/回补都必须走带守卫的 CAS（§1.11）：先读后写会在并发下单时超卖，判定依据只能是
 * SQL 影响行数。
 */
@Mapper
public interface ProductSkuMapper extends BaseMapper<ProductSku> {

    /**
     * 扣库存：{@code stock >= quantity} 才扣，影响 0 行即库存不足（{@code 2005}）。
     *
     * <p>{@code sales} 同步累加——已售是展示口径，与库存同一条语句维护才不会出现「扣了库存但
     * 销量没动」的错位。
     */
    @Update("""
        UPDATE PRODUCT_SKU
        SET stock = stock - #{quantity}, sales = sales + #{quantity}
        WHERE id = #{skuId} AND stock >= #{quantity}
        """)
    int deductStock(@Param("skuId") Long skuId, @Param("quantity") int quantity);

    /** 回补库存（取消/超时关单）：{@code sales} 同步减回，不减到负数。 */
    @Update("""
        UPDATE PRODUCT_SKU
        SET stock = stock + #{quantity}, sales = GREATEST(sales - #{quantity}, 0)
        WHERE id = #{skuId}
        """)
    int restoreStock(@Param("skuId") Long skuId, @Param("quantity") int quantity);
}
