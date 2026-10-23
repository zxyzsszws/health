package com.asher.haiwu.shop.support;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * JSON 列的读写（API接口文档.md §1.4 第 5 条）。
 *
 * <p>{@code PRODUCT.gallery_json} / {@code spec_groups_json} / {@code attributes} 等列在 DB 里是
 * {@code json}，在接口上是结构化数组——本类就是这层转换，**VO 层不得直接吐原始字符串**。
 *
 * <p>用的是 Spring 容器里的 {@link ObjectMapper}（{@code JacksonConfig} 定制过）：写回时
 * {@code Long} 变字符串、{@code BigDecimal} 变字符串，与对外响应同一口径，因此
 * {@code timeline_json} 里的 {@code happenedAt} 天然就是 {@code yyyy-MM-dd HH:mm:ss}。
 *
 * <p>解析失败**不抛异常**，返回空集合并告警：一列脏 JSON 不该让整页商品详情 500，缺块由前端
 * 按空处理（§1.12「前端容忍未知/缺失字段」）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JsonSupport {

    private final ObjectMapper objectMapper;

    public <T> List<T> readList(String json, Class<T> elementType) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json,
                objectMapper.getTypeFactory().constructCollectionType(List.class, elementType));
        } catch (Exception e) {
            log.warn("JSON 列解析失败，按空集合处理 type={} err={}", elementType.getSimpleName(), e.toString());
            return List.of();
        }
    }

    public <T> T read(String json, Class<T> type) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, type);
        } catch (Exception e) {
            log.warn("JSON 列解析失败，按 null 处理 type={} err={}", type.getSimpleName(), e.toString());
            return null;
        }
    }

    public <T> T read(String json, TypeReference<T> type) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, type);
        } catch (Exception e) {
            log.warn("JSON 列解析失败，按 null 处理 err={}", e.toString());
            return null;
        }
    }

    /**
     * 写回 JSON 列。失败抛 {@link IllegalStateException}——与读不同，写失败会让业务数据静默丢失
     * （例如时间轴没落库，订单看起来「什么都没发生」），宁可让事务回滚。
     */
    public String write(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("JSON 序列化失败 type=" + value.getClass().getSimpleName(), e);
        }
    }
}
