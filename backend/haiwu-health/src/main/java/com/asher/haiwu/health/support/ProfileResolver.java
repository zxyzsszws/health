package com.asher.haiwu.health.support;

import com.asher.haiwu.common.api.ErrorCode;
import com.asher.haiwu.common.exception.BizException;
import com.asher.haiwu.health.entity.HealthProfile;
import com.asher.haiwu.health.service.HealthProfileService;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 「当前用户的档案」这一查找动作的唯一入口。
 *
 * <p>体征、体检报告、调理方案三个 appservice 都要先解析档案，而 {@code HEALTH_PROFILE.uk_user_id}
 * 决定了一个用户至多一份。把查询收在这里，避免三处各写一遍 {@code eq(userId)} 后某天只改了两处。
 *
 * <p>读接口用 {@link #find}：无档案是正常状态（前端走建档引导），**不报错**；写接口用
 * {@link #require}：没有档案就没有可挂靠的外键，只能 {@code 3001}。
 */
@Component
@RequiredArgsConstructor
public class ProfileResolver {

    private final HealthProfileService healthProfileService;

    /** 按用户取档案；不存在返回 {@code null}。 */
    public HealthProfile find(Long userId) {
        if (userId == null) {
            return null;
        }
        return healthProfileService.getOne(Wrappers.<HealthProfile>lambdaQuery()
            .eq(HealthProfile::getUserId, userId)
            .last("LIMIT 1"));
    }

    /** 按用户取档案；不存在即 {@code 3001}。 */
    public HealthProfile require(Long userId) {
        HealthProfile profile = find(userId);
        if (profile == null) {
            throw new BizException(ErrorCode.PROFILE_NOT_FOUND);
        }
        return profile;
    }

    /** 按主键取档案；不存在即 {@code 3001}（内部回写与方案生成用）。 */
    public HealthProfile requireById(Long profileId) {
        HealthProfile profile = profileId == null ? null : healthProfileService.getById(profileId);
        if (profile == null) {
            throw new BizException(ErrorCode.PROFILE_NOT_FOUND);
        }
        return profile;
    }
}
