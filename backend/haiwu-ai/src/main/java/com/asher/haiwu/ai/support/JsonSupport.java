package com.asher.haiwu.ai.support;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * JSON 列的读写（API接口文档.md §1.4 第 5 条）。
 *
 * <p>本服务的 JSON 列：{@code TONGUE_RECORD.environment_json}、{@code TONGUE_ANALYSIS} 的
 * {@code constitution_scores} / {@code feature_json} / {@code cause_analysis} / {@code raw_result}。
 * 它们在 DB 里是 {@code json}，在接口上是结构化对象——本类就是这层转换，
 * **VO 层不得直接吐原始字符串**。
 *
 * <p>用的是容器里的 {@link ObjectMapper}（{@code JacksonConfig} 定制过），因此写回时
 * {@code Long}/{@code BigDecimal} 会按对外口径变成字符串，与响应同源。
 *
 * <p>解析失败**不抛异常**：一列脏 JSON 不该让整页报告 500，缺块由前端按空处理（§1.12）。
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
     * 写回 JSON 列。失败抛 {@link IllegalStateException}——写失败会让业务数据静默丢失
     * （例如九维得分没落库，报告页「分析完成但一片空白」），宁可让事务回滚。
     */
    public String write(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("JSON 序列化失败 type=" + value.getClass().getSimpleName(), e);
        }
    }
}
