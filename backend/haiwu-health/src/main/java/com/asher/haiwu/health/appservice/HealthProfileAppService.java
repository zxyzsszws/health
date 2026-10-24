package com.asher.haiwu.health.appservice;

import com.asher.haiwu.client.UserClient;
import com.asher.haiwu.client.dto.UserBasicsVO;
import com.asher.haiwu.common.api.ErrorCode;
import com.asher.haiwu.common.exception.BizException;
import com.asher.haiwu.health.dto.HealthProfileSaveRequest;
import com.asher.haiwu.health.entity.HealthProfile;
import com.asher.haiwu.health.entity.VitalSignRecord;
import com.asher.haiwu.health.service.HealthProfileService;
import com.asher.haiwu.health.service.VitalSignRecordService;
import com.asher.haiwu.health.support.HealthConstants;
import com.asher.haiwu.health.support.JsonSupport;
import com.asher.haiwu.health.support.ProfileResolver;
import com.asher.haiwu.health.vo.HealthProfileVO;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.time.LocalDate;
import java.time.Period;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 健康档案的建档 / 读取 / 更新（API接口文档.md §4.3.1）。
 *
 * <p>三个对外动作对应三个接口，事务边界都画在这里（路线 §1：appservice 是唯一画事务的地方）。
 *
 * <p><b>两个派生字段在读取时现算</b>：{@code currentWeightKg} 取 {@code VITAL_SIGN_RECORD} 中
 * {@code type='weight'} 的最新一条（档案表没有当前体重列），{@code age} 取 {@code USER.birth_date}
 * 经 §5.2 #7 的内部接口算整岁。用户服务不可用时 {@code age} 降级为 {@code null} 而不是整页 500
 * ——「少一个派生字段」远好过「档案页打不开」。
 *
 * <p><b>体质四字段只读</b>：{@code mainConstitution}/{@code mainSyndrome}/{@code constitutionSource}/
 * {@code constitutionAt} 的写入只走 {@code InternalHealthController} 的回写接口。这里的
 * {@link HealthProfileSaveRequest} 根本没有这四个字段，Jackson 忽略未知属性，前端传了也不生效
 * ——这是「防止前端伪造体质」（§4.3.1）在类型层面的保证，不依赖运行时过滤。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HealthProfileAppService {

    /** 档案派生字段用的体重类型；与 {@link HealthConstants#VITAL_TYPES} 中的一项一致。 */
    private static final String VITAL_WEIGHT = "weight";

    private final HealthProfileService healthProfileService;
    private final VitalSignRecordService vitalSignRecordService;
    private final ProfileResolver profileResolver;
    private final JsonSupport jsonSupport;
    private final UserClient userClient;

    /** §4.3.1 档案详情；无档案返回 {@code null}（接口层转成 {@code code=0, data:null}）。 */
    public HealthProfileVO me(Long userId) {
        HealthProfile profile = profileResolver.find(userId);
        return profile == null ? null : toVO(profile);
    }

    /**
     * §4.3.1 建档。{@code uk_user_id} 幂等 upsert（R11）：已存在时**直接返回现有档案**，不报错。
     *
     * <p>并发建档由唯一键兜底——两个请求同时穿过「先查后插」时，第二个命中
     * {@link DuplicateKeyException}，读回赢家的那份返回，两个调用方看到的是同一个 {@code id}。
     */
    @Transactional
    public HealthProfileVO create(Long userId, HealthProfileSaveRequest request) {
        HealthProfile existing = profileResolver.find(userId);
        if (existing != null) {
            return toVO(existing);
        }
        validate(request);

        HealthProfile profile = new HealthProfile();
        profile.setUserId(userId);
        profile.setGender(resolveGender(request.getGender(), userId));
        profile.setHeightCm(request.getHeightCm());
        profile.setTargetWeightKg(request.getTargetWeightKg());
        profile.setBloodType(trimToNull(request.getBloodType()));
        profile.setAllergyHistory(writeArray(request.getAllergyHistory()));
        profile.setChronicDisease(writeArray(request.getChronicDisease()));
        profile.setMedicalHistory(writeArray(request.getMedicalHistory()));
        profile.setStatus(HealthConstants.PROFILE_STATUS_ACTIVE);

        try {
            healthProfileService.save(profile);
        } catch (DuplicateKeyException e) {
            HealthProfile winner = profileResolver.find(userId);
            if (winner == null) {
                throw e;
            }
            log.info("并发建档命中唯一键，返回已存在的档案 userId={} profileId={}", userId, winner.getId());
            return toVO(winner);
        }
        return toVO(profile);
    }

    /**
     * §4.3.1 更新。{@code null} 表示「不改这一项」，空数组表示「清空」——两者的差别靠
     * {@code null} 与 {@code []} 区分，因此数组字段必须先判 {@code null} 再写。
     *
     * <p>用 {@code lambdaUpdate} 而不是 {@code updateById}：后者按 {@code NOT_NULL} 策略跳过
     * {@code null} 字段，于是「把血型清空」这件事根本表达不出来（传空串会被 trim 成 null 然后跳过）。
     * 显式 {@code .set(..., null)} 才能真的把列写成 NULL。同时全部字段都没传时也能安全跳过，
     * 不会生成一条没有 {@code SET} 子句的非法 SQL。
     */
    @Transactional
    public HealthProfileVO update(Long userId, HealthProfileSaveRequest request) {
        HealthProfile profile = profileResolver.require(userId);
        validate(request);

        boolean changed = request.getGender() != null
            || request.getHeightCm() != null
            || request.getTargetWeightKg() != null
            || request.getBloodType() != null
            || request.getAllergyHistory() != null
            || request.getChronicDisease() != null
            || request.getMedicalHistory() != null;

        if (changed) {
            var update = Wrappers.<HealthProfile>lambdaUpdate()
                .eq(HealthProfile::getId, profile.getId());
            if (request.getGender() != null) {
                update.set(HealthProfile::getGender, request.getGender());
            }
            if (request.getHeightCm() != null) {
                update.set(HealthProfile::getHeightCm, request.getHeightCm());
            }
            if (request.getTargetWeightKg() != null) {
                update.set(HealthProfile::getTargetWeightKg, request.getTargetWeightKg());
            }
            if (request.getBloodType() != null) {
                // 空串 = 清空：trim 成 null 后显式写 NULL，而不是「跳过不改」
                update.set(HealthProfile::getBloodType, trimToNull(request.getBloodType()));
            }
            if (request.getAllergyHistory() != null) {
                update.set(HealthProfile::getAllergyHistory, writeArray(request.getAllergyHistory()));
            }
            if (request.getChronicDisease() != null) {
                update.set(HealthProfile::getChronicDisease, writeArray(request.getChronicDisease()));
            }
            if (request.getMedicalHistory() != null) {
                update.set(HealthProfile::getMedicalHistory, writeArray(request.getMedicalHistory()));
            }
            healthProfileService.update(update);
        }

        HealthProfile refreshed = healthProfileService.getById(profile.getId());
        return toVO(refreshed == null ? profile : refreshed);
    }

    // ------------------------------------------------------------------ 组装

    private HealthProfileVO toVO(HealthProfile profile) {
        HealthProfileVO vo = new HealthProfileVO();
        vo.setId(profile.getId());
        vo.setUserId(profile.getUserId());
        vo.setStatus(profile.getStatus());
        vo.setGender(profile.getGender());
        vo.setHeightCm(profile.getHeightCm());
        vo.setTargetWeightKg(profile.getTargetWeightKg());
        vo.setBloodType(profile.getBloodType());
        vo.setAllergyHistory(jsonSupport.readList(profile.getAllergyHistory(), String.class));
        vo.setChronicDisease(jsonSupport.readList(profile.getChronicDisease(), String.class));
        vo.setMedicalHistory(jsonSupport.readList(profile.getMedicalHistory(), String.class));
        vo.setMainConstitution(profile.getMainConstitution());
        vo.setMainSyndrome(profile.getMainSyndrome());
        vo.setConstitutionSource(profile.getConstitutionSource());
        vo.setConstitutionAt(profile.getConstitutionAt());
        vo.setCreatedAt(profile.getCreatedAt());
        vo.setUpdatedAt(profile.getUpdatedAt());

        VitalSignRecord weight = latestWeight(profile.getId());
        if (weight != null) {
            vo.setCurrentWeightKg(weight.getValue1());
            vo.setWeightSourceMeasuredAt(weight.getMeasuredAt());
        }
        vo.setAge(ageOf(profile.getUserId()));
        return vo;
    }

    private VitalSignRecord latestWeight(Long profileId) {
        return vitalSignRecordService.getOne(Wrappers.<VitalSignRecord>lambdaQuery()
            .eq(VitalSignRecord::getHealthProfileId, profileId)
            .eq(VitalSignRecord::getType, VITAL_WEIGHT)
            .orderByDesc(VitalSignRecord::getMeasuredAt)
            .orderByDesc(VitalSignRecord::getId)
            .last("LIMIT 1"));
    }

    /** §4.3.1：整岁；{@code birthDate} 为空或用户服务不可用时为 {@code null}。 */
    private Integer ageOf(Long userId) {
        UserBasicsVO basics = userBasics(userId);
        LocalDate birthDate = basics == null ? null : basics.getBirthDate();
        if (birthDate == null) {
            return null;
        }
        int age = Period.between(birthDate, LocalDate.now()).getYears();
        return age < 0 ? null : age;
    }

    /** §4.3.1：建档时 {@code gender} 缺省取 {@code USER} 现值；用户服务不可用时落 0（未知）。 */
    private Integer resolveGender(Integer requested, Long userId) {
        if (requested != null) {
            return requested;
        }
        UserBasicsVO basics = userBasics(userId);
        if (basics == null || basics.getGender() == null) {
            return 0;
        }
        return basics.getGender();
    }

    /**
     * §5.2 #7 的唯一调用点。
     *
     * <p>失败**只记日志**：这条边是「补两个派生字段」的，不是档案本身的组成部分。用户服务抖动时
     * 让整页档案 500 属于把小问题放大成大问题——{@code age} 为 {@code null} 时前端只是少显示一行。
     */
    private UserBasicsVO userBasics(Long userId) {
        if (userId == null) {
            return null;
        }
        try {
            return userClient.userBasics(userId).getData();
        } catch (RuntimeException e) {
            log.warn("取用户基础信息失败，档案派生字段降级 userId={} err={}", userId, e.toString());
            return null;
        }
    }

    // ------------------------------------------------------------------ 校验

    /**
     * §4.3.1 的字段校验，统一报 {@code 3002}。
     *
     * <p>这些规则**刻意不用注解**：{@code @Size} 命中会产出 {@code 400}，而文档要求的是
     * {@code 3002}；{@code List<String>} 的元素长度也没有标准注解可用。一处判定、一个码值。
     */
    private void validate(HealthProfileSaveRequest request) {
        String bloodType = trimToNull(request.getBloodType());
        if (bloodType != null && !HealthConstants.BLOOD_TYPES.contains(bloodType)) {
            throw new BizException(ErrorCode.PROFILE_FIELD_INVALID, "血型只能为 A/B/AB/O");
        }
        checkArray(request.getAllergyHistory(), "过敏史");
        checkArray(request.getChronicDisease(), "慢性病");
        checkArray(request.getMedicalHistory(), "既往病史");
    }

    private static void checkArray(List<String> values, String label) {
        if (values == null) {
            return;
        }
        if (values.size() > HealthConstants.ARRAY_MAX_ITEMS) {
            throw new BizException(ErrorCode.PROFILE_FIELD_INVALID,
                label + "最多 " + HealthConstants.ARRAY_MAX_ITEMS + " 项");
        }
        for (String value : values) {
            if (value != null && value.length() > HealthConstants.ARRAY_ELEMENT_MAX_LENGTH) {
                throw new BizException(ErrorCode.PROFILE_FIELD_INVALID,
                    label + "单项最多 " + HealthConstants.ARRAY_ELEMENT_MAX_LENGTH + " 字");
            }
        }
    }

    /** {@code null} 保持 {@code null}（不改），空数组写成 {@code "[]"}（清空）。 */
    private String writeArray(List<String> values) {
        return values == null ? null : jsonSupport.write(values);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
