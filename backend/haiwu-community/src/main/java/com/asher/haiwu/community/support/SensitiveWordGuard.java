package com.asher.haiwu.community.support;

import com.asher.haiwu.common.api.ErrorCode;
import com.asher.haiwu.common.exception.BizException;
import com.asher.haiwu.community.entity.SensitiveWord;
import com.asher.haiwu.community.mapper.SensitiveWordMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class SensitiveWordGuard {
    private final SensitiveWordMapper mapper;
    private final boolean enabled;
    private volatile List<SensitiveWord> words = List.of();
    private volatile long expiresAt;

    public SensitiveWordGuard(SensitiveWordMapper mapper,
        @Value("${haiwu.community.banned-claims-enabled:true}") boolean enabled) {
        this.mapper = mapper;
        this.enabled = enabled;
    }

    public void check(String text, String scope) {
        if (!enabled) return;
        if (System.nanoTime() >= expiresAt) reload();
        var hits = words.stream().filter(w -> Arrays.asList(w.getScope().split(",")).contains(scope))
            .filter(w -> text.contains(w.getWord())).toList();
        if (hits.isEmpty()) return;
        var hitWords = hits.stream().map(SensitiveWord::getWord).distinct().toList();
        boolean review = hits.stream().anyMatch(w -> !"reject".equals(w.getAction()));
        throw new BizException(ErrorCode.SENSITIVE_WORD_REJECTED,
            review ? "内容需人工复核，本期未开通审核队列" : "内容包含违规表述，请修改后重试",
            Map.of("hitWords", hitWords, "suggestions", List.of("请描述具体观察与持续时间，不作疗效承诺")));
    }

    private synchronized void reload() {
        if (System.nanoTime() < expiresAt) return;
        words = List.copyOf(mapper.selectList(Wrappers.<SensitiveWord>lambdaQuery().eq(SensitiveWord::getEnabled, 1)));
        expiresAt = System.nanoTime() + java.time.Duration.ofSeconds(60).toNanos();
    }
}
