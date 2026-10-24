package com.asher.haiwu.ai.mapper;

import com.asher.haiwu.ai.entity.TongueAnalysis;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * TONGUE_ANALYSIS 的数据访问接口。
 */
@Mapper
public interface TongueAnalysisMapper extends BaseMapper<TongueAnalysis> {

    /**
     * 某用户最新一次分析（API接口文档.md §4.4.2 {@code GET /latest}）。
     *
     * <p>用 join 而不是「先查该用户的全部 recordId 再 {@code IN}」：后者的集合随历史增长而膨胀，
     * 而 {@code TONGUE_RECORD.idx_user_capture(user_id, capture_time)} 正好让 join 走索引。
     * 排序键是 {@code analyzed_at DESC, id DESC}——报告页要的是「最近判定出的结果」，
     * 不是「最近采集的那条」（后者可能还没判定）。
     */
    @Select("""
        SELECT a.* FROM TONGUE_ANALYSIS a
        JOIN TONGUE_RECORD r ON r.id = a.tongue_record_id
        WHERE r.user_id = #{userId}
        ORDER BY a.analyzed_at DESC, a.id DESC
        LIMIT 1
        """)
    TongueAnalysis selectLatestByUser(@Param("userId") Long userId);
}
