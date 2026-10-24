package com.asher.haiwu.health.mapper;

import com.asher.haiwu.health.entity.VitalSignRecord;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Data;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * VITAL_SIGN_RECORD 的数据访问接口。
 *
 * <p>仪表盘五卡要的是「每种类型最新的两条 + 该类型总数」。用 {@code ROW_NUMBER()} 一次查完
 * （{@code idx_profile_type_time(health_profile_id, type, measured_at)} 覆盖），而不是
 * 5 种类型 × 2 次查询的十条 SQL——P3 的退出标准是「1000 条体征记录下聚合接口 P95 < 200ms」，
 * 十条往返即使每条 5ms 也占掉了四分之一预算。
 */
@Mapper
public interface VitalSignRecordMapper extends BaseMapper<VitalSignRecord> {

    /**
     * 每种类型最新的两条，按类型与名次排序。
     *
     * <p>排序键是 {@code measured_at DESC, id DESC}：同一时刻允许多条（表无唯一键），
     * 用 id 兜底才能让「最新」在重复时间戳下稳定。
     */
    @Select("""
        SELECT id, type, value1, value2, unit, abnormal_state, measured_at, rn, cnt
        FROM (
            SELECT id, type, value1, value2, unit, abnormal_state, measured_at,
                   ROW_NUMBER() OVER (PARTITION BY type ORDER BY measured_at DESC, id DESC) AS rn,
                   COUNT(*) OVER (PARTITION BY type) AS cnt
            FROM VITAL_SIGN_RECORD
            WHERE health_profile_id = #{profileId}
        ) t
        WHERE rn <= 2
        ORDER BY type ASC, rn ASC
        """)
    List<LatestRow> latestTwoPerType(@Param("profileId") Long profileId);

    /** 五卡聚合的行：{@code rn=1} 是最新、{@code rn=2} 是上一次，{@code cnt} 是该类型总数。 */
    @Data
    class LatestRow {

        private Long id;
        private String type;
        private BigDecimal value1;
        private BigDecimal value2;
        private String unit;
        private String abnormalState;
        private LocalDateTime measuredAt;
        private Integer rn;
        private Long cnt;
    }
}
