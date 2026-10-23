package com.asher.haiwu.shop.mapper;

import com.asher.haiwu.shop.entity.OrderMain;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * ORDER_MAIN 的数据访问接口。
 *
 * <p>状态推进一律 CAS（{@code WHERE id=? AND status=?}），影响行数 0 → {@code 2102}。
 * 这既是并发防线也是幂等防线（§4.2.11）：重复点「取消」第二次会因为状态已不是
 * {@code pending_pay} 而自然失败，不需要额外的锁。
 */
@Mapper
public interface OrderMainMapper extends BaseMapper<OrderMain> {

    /** 状态机 CAS：只有当前状态等于 {@code fromStatus} 才推进。 */
    @Update("UPDATE ORDER_MAIN SET status = #{toStatus} WHERE id = #{id} AND status = #{fromStatus}")
    int casStatus(@Param("id") Long id, @Param("fromStatus") String fromStatus,
        @Param("toStatus") String toStatus);

    /** 关闭订单：状态 CAS + 关闭原因/时间同一条语句，避免「已关闭但 closed_at 为 null」。 */
    @Update("""
        UPDATE ORDER_MAIN
        SET status = 'closed', cancel_type = #{cancelType}, cancel_reason = #{cancelReason},
            closed_at = #{closedAt}
        WHERE id = #{id} AND status = #{fromStatus}
        """)
    int closeOrder(@Param("id") Long id, @Param("fromStatus") String fromStatus,
        @Param("cancelType") String cancelType, @Param("cancelReason") String cancelReason,
        @Param("closedAt") LocalDateTime closedAt);

    /** 支付成功推进：{@code pending_pay → pending_ship}，同时落 {@code paid_at} 与支付方式快照。 */
    @Update("""
        UPDATE ORDER_MAIN
        SET status = 'pending_ship', paid_at = #{paidAt}, pay_method = #{payMethod}
        WHERE id = #{id} AND status = 'pending_pay'
        """)
    int markPaid(@Param("id") Long id, @Param("paidAt") LocalDateTime paidAt,
        @Param("payMethod") String payMethod);

    /**
     * 超时关单扫描（§5.6 每分钟一次）：{@code idx_status_deadline(status, pay_deadline_at)} 覆盖。
     *
     * <p>只取 id，不带业务列——真正的关闭要逐单走 CAS + 回补库存，不能用一条
     * {@code UPDATE ... WHERE status='pending_pay' AND ...} 批量关，否则库存回补会漏。
     */
    @Select("""
        SELECT id FROM ORDER_MAIN
        WHERE status = 'pending_pay' AND pay_deadline_at < #{now}
        ORDER BY pay_deadline_at ASC
        LIMIT #{limit}
        """)
    List<Long> findTimeoutIds(@Param("now") LocalDateTime now, @Param("limit") int limit);

    /** 各状态计数（§4.2.9），一次分组查完，避免 5 次 count。 */
    @Select("""
        SELECT status, COUNT(*) AS cnt FROM ORDER_MAIN
        WHERE user_id = #{userId}
        GROUP BY status
        """)
    List<StatusCount> countByStatus(@Param("userId") Long userId);

    /** 分组计数行。 */
    class StatusCount {

        private String status;
        private Long cnt;

        public String getStatus() {
            return status;
        }

        public void setStatus(String status) {
            this.status = status;
        }

        public Long getCnt() {
            return cnt;
        }

        public void setCnt(Long cnt) {
            this.cnt = cnt;
        }
    }
}
