package com.asher.haiwu.user.appservice;

import com.asher.haiwu.user.entity.SysConfig;
import com.asher.haiwu.user.service.SysConfigService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * SYS_CONFIG 读取（API接口文档.md §3.1、后端完整路线 §2.3）。
 *
 * <p>本服务是这张表的 owner，读法与四个下游服务对齐路线定稿：**全量拉一次进内存，短 TTL 重载**，
 * 配置类读取不穿透到数据库。下游的 Caffeine + Redis 失效广播留到 P5 同批接入（§2.3 末段），
 * 这里 60 秒 TTL 已把个人中心/等级/地址上限这类读挡在 DB 之外。
 *
 * <p>按 {@code value_type} 解析后对外提供类型化取值：{@code bool} 的 DB 真值是 {@code '1'}（R5）；
 * {@code decimal} 统一 {@code setScale(2)}——§3.1 要求 {@code '199'} 下发为 {@code "199.00"}，
 * 不是保留 DB 原 scale（那是对金额列的 R4 口径，配置键走 §3.1 的显式期望值）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysConfigAppService {

    private static final Duration SNAPSHOT_TTL = Duration.ofSeconds(60);

    private final SysConfigService sysConfigService;
    private final ObjectMapper objectMapper;

    private volatile Map<String, SysConfig> snapshot = Map.of();
    private volatile Instant loadedAt = Instant.EPOCH;

    /** 阈值取不到时的兜底（种子 17 行必然存在；兜底只防半初始化状态的竞态读）。 */
    public static final int FALLBACK_SILVER_GROWTH = 3000;
    public static final int FALLBACK_GOLD_GROWTH = 6000;
    public static final int FALLBACK_ADDRESS_MAX = 20;

    public int getInt(String key, int fallback) {
        SysConfig config = entry(key);
        if (config == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(config.getConfigValue().trim());
        } catch (NumberFormatException badSeed) {
            log.warn("SYS_CONFIG {} 期望 int，实际 '{}'，用兜底 {}", key, config.getConfigValue(), fallback);
            return fallback;
        }
    }

    public BigDecimal getDecimal(String key, BigDecimal fallback) {
        SysConfig config = entry(key);
        if (config == null) {
            return fallback;
        }
        try {
            // HALF_UP：配置值都是 0–2 位小数，等价无损；UNNECESSARY 会在扩 scale 时抛
            return new BigDecimal(config.getConfigValue().trim()).setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException badSeed) {
            log.warn("SYS_CONFIG {} 期望 decimal，实际 '{}'，用兜底 {}", key, config.getConfigValue(), fallback);
            return fallback;
        }
    }

    public boolean getBool(String key, boolean fallback) {
        SysConfig config = entry(key);
        if (config == null) {
            return fallback;
        }
        // R5：DB 真值是 '1' 而非 'true'
        return "1".equals(config.getConfigValue().trim()) || "true".equalsIgnoreCase(config.getConfigValue().trim());
    }

    public String getString(String key, String fallback) {
        SysConfig config = entry(key);
        return config == null ? fallback : config.getConfigValue();
    }

    /** json 键解析成结构化对象；解析失败返回 null（调用方按缺省处理，不让半条坏配置炸整个接口）。 */
    public Map<String, Object> getJson(String key) {
        SysConfig config = entry(key);
        if (config == null) {
            return null;
        }
        try {
            return objectMapper.readValue(config.getConfigValue(), new TypeReference<LinkedHashMap<String, Object>>() {
            });
        } catch (Exception unparseable) {
            log.warn("SYS_CONFIG {} 的 JSON 解析失败：{}", key, unparseable.getMessage());
            return null;
        }
    }

    /** 全量 17 键快照（public 接口按白名单逐键取值用）。 */
    public Map<String, SysConfig> snapshot() {
        ensureFresh();
        return snapshot;
    }

    private SysConfig entry(String key) {
        return ensureFresh().get(key);
    }

    private Map<String, SysConfig> ensureFresh() {
        if (Duration.between(loadedAt, Instant.now()).compareTo(SNAPSHOT_TTL) <= 0 && !snapshot.isEmpty()) {
            return snapshot;
        }
        synchronized (this) {
            if (Duration.between(loadedAt, Instant.now()).compareTo(SNAPSHOT_TTL) <= 0 && !snapshot.isEmpty()) {
                return snapshot;
            }
            Map<String, SysConfig> fresh = new LinkedHashMap<>();
            for (SysConfig config : sysConfigService.list()) {
                fresh.put(config.getConfigKey(), config);
            }
            if (fresh.isEmpty()) {
                // 表还没灌种子（纯编译/未跑库的环境）：保持旧快照不炸，首次请求返回兜底值
                log.warn("SYS_CONFIG 读取为空，沿用上一次快照（大小 {}）", snapshot.size());
                return snapshot;
            }
            snapshot = fresh;
            loadedAt = Instant.now();
            return snapshot;
        }
    }
}
