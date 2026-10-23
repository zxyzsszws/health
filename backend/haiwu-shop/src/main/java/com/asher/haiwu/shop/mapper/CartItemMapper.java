package com.asher.haiwu.shop.mapper;

import com.asher.haiwu.shop.entity.CartItem;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * CART_ITEM 的数据访问接口。
 *
 * <p>三条手写 SQL 都是 {@code uk_user_sku} 唯一键的并发兜底：
 * <ul>
 *   <li>{@link #upsert}：加购/合并的唯一写入口。先 SELECT 再 INSERT 会在两个并发请求之间产生
 *       重复键异常，必须交给 {@code ON DUPLICATE KEY UPDATE} 让 DB 做原子累加（§1.11）。</li>
 *   <li>{@link #updateQuantity}/{@link #updateChecked}：带 {@code user_id} 条件的行级写，
 *       越权与不存在都表现为影响行数 0。</li>
 * </ul>
 */
@Mapper
public interface CartItemMapper extends BaseMapper<CartItem> {

    /**
     * 加购：重复则数量累加。
     *
     * <p>{@code added_price} 只在首次插入时写——用户「比加入时降 ¥N」的比较基准应当是他第一次
     * 加这件商品时的价格，重复加购刷新基准会让降价提示永远为 0。
     *
     * <p>不在此处校验数量上限：累加后可能超过 999，调用方需先读再判（见
     * {@code CartAppService.add}）。并发下极端越界由 CHECK 约束兜底成 400。
     */
    @Insert("""
        INSERT INTO CART_ITEM (user_id, product_id, sku_id, quantity, checked, added_price)
        VALUES (#{userId}, #{productId}, #{skuId}, #{quantity}, #{checked}, #{addedPrice})
        ON DUPLICATE KEY UPDATE quantity = quantity + VALUES(quantity), checked = VALUES(checked)
        """)
    int upsert(@Param("userId") Long userId,
        @Param("productId") Long productId,
        @Param("skuId") Long skuId,
        @Param("quantity") int quantity,
        @Param("checked") int checked,
        @Param("addedPrice") java.math.BigDecimal addedPrice);

    @Select("SELECT * FROM CART_ITEM WHERE user_id = #{userId} AND sku_id = #{skuId}")
    CartItem selectOne(@Param("userId") Long userId, @Param("skuId") Long skuId);

    @Update("UPDATE CART_ITEM SET quantity = #{quantity} WHERE user_id = #{userId} AND sku_id = #{skuId}")
    int updateQuantity(@Param("userId") Long userId, @Param("skuId") Long skuId, @Param("quantity") int quantity);

    @Update("UPDATE CART_ITEM SET checked = #{checked} WHERE user_id = #{userId} AND sku_id = #{skuId}")
    int updateChecked(@Param("userId") Long userId, @Param("skuId") Long skuId, @Param("checked") int checked);

    @Update("UPDATE CART_ITEM SET checked = #{checked} WHERE user_id = #{userId}")
    int updateCheckedAll(@Param("userId") Long userId, @Param("checked") int checked);

    @Select("SELECT COUNT(*) FROM CART_ITEM WHERE user_id = #{userId}")
    int countByUser(@Param("userId") Long userId);
}
