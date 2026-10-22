package com.asher.haiwu.web.config;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateDeserializer;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateSerializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 全站 JSON 序列化口径，逐条对应 docs/API接口文档.md §1.4 / §1.5 / §1.6（§9 落地清单第 1、2 项）。
 *
 * <p>R3：{@code Long}/{@code long} 包装类型 → 字符串。**只注册包装类型**——{@code long.class} 的
 * 原始类型不注册，否则 {@code PageResult.total}/{@code page}/{@code pageSize} 会被序列化成字符串，
 * 破坏 §1.4 要点 1「分页字段保持 number」。
 *
 * <p>R4：{@code BigDecimal} → 字符串，用 {@code toPlainString()} **保留 DB 原始小数位**
 * （{@code "79.90"} 而不是 {@code "79.9"}）。不用 {@code WRITE_NUMBERS_AS_STRINGS}，那会把
 * {@code Integer} 也变成字符串。
 *
 * <p>R6：{@code datetime} → {@code yyyy-MM-dd HH:mm:ss}、{@code date} → {@code yyyy-MM-dd}，
 * 反序列化接受同格式。不设时区：全链路用 JVM 默认时区（部署为 {@code Asia/Shanghai}），
 * 与 JDBC 的 {@code serverTimezone}、MySQL 容器的 {@code --default-time-zone=+08:00} 三者一致。
 */
@Configuration(proxyBeanMethods = false)
public class JacksonConfig {

    public static final DateTimeFormatter DATETIME_FORMATTER =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer haiwuJacksonCustomizer() {
        return builder -> {
            SimpleModule module = new SimpleModule("haiwu-json-contract");
            module.addSerializer(Long.class, ToStringSerializer.INSTANCE);
            module.addSerializer(BigDecimal.class, PlainBigDecimalSerializer.INSTANCE);
            module.addSerializer(LocalDateTime.class, new LocalDateTimeSerializer(DATETIME_FORMATTER));
            module.addSerializer(LocalDate.class, new LocalDateSerializer(DATE_FORMATTER));
            module.addDeserializer(LocalDateTime.class, new LocalDateTimeDeserializer(DATETIME_FORMATTER));
            module.addDeserializer(LocalDate.class, new LocalDateDeserializer(DATE_FORMATTER));
            builder.modulesToInstall(module);
        };
    }

    /** R3：{@code Long} 一律写成 JSON 字符串，避免 bigint 主键溢出 JS 安全整数。 */
    private static final class ToStringSerializer extends JsonSerializer<Long> {

        private static final ToStringSerializer INSTANCE = new ToStringSerializer();

        @Override
        public void serialize(Long value, JsonGenerator gen, SerializerProvider serializers) throws IOException {
            gen.writeString(String.valueOf(value));
        }
    }

    /** R4：金额/评分等 {@code BigDecimal} 写成字符串且保留 scale，杜绝 JS 浮点误差。 */
    private static final class PlainBigDecimalSerializer extends JsonSerializer<BigDecimal> {

        private static final PlainBigDecimalSerializer INSTANCE = new PlainBigDecimalSerializer();

        @Override
        public void serialize(BigDecimal value, JsonGenerator gen, SerializerProvider serializers)
            throws IOException {
            gen.writeString(value.toPlainString());
        }
    }
}