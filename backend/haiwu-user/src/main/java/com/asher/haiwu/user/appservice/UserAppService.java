package com.asher.haiwu.user.appservice;

import com.asher.haiwu.common.api.ErrorCode;
import com.asher.haiwu.common.exception.BizException;
import com.asher.haiwu.user.dto.UserProfileUpdateRequest;
import com.asher.haiwu.user.entity.User;
import com.asher.haiwu.user.service.UserService;
import com.asher.haiwu.user.support.DisplaySupport;
import com.asher.haiwu.user.vo.MemberStatsVO;
import com.asher.haiwu.user.vo.MemberStatsVO.LevelVO;
import com.asher.haiwu.user.vo.UserProfileVO;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 个人中心资料与会员卡片（API接口文档.md §4.1.1 / §4.1.2 / §4.1.3）。
 */
@Service
@RequiredArgsConstructor
public class UserAppService {

    private static final int NICKNAME_MIN = 1;
    private static final int NICKNAME_MAX = 20;
    private static final List<Integer> GENDER_WHITELIST = List.of(0, 1, 2);

    private final UserService userService;
    private final LevelAppService levelAppService;

    /** §4.1.1：phone 是脱敏展示位；avatarFileId v1.5 恒 0（R12）。 */
    public UserProfileVO me(Long userId) {
        User user = requireUser(userId);
        UserProfileVO vo = new UserProfileVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname());
        vo.setPhone(DisplaySupport.maskPhone(user.getPhone()));
        vo.setEmail(user.getEmail());
        vo.setGender(user.getGender());
        vo.setBirthDate(user.getBirthDate());
        vo.setAvatarFileId(user.getAvatarFileId() == null ? 0L : user.getAvatarFileId());
        vo.setPoints(zero(user.getPoints()));
        vo.setGrowthValue(zero(user.getGrowthValue()));
        String level = levelAppService.levelCodeOf(zero(user.getGrowthValue()));
        vo.setLevelCode(level);
        vo.setLevelName(levelAppService.levelName(level));
        vo.setRegisterSource(user.getRegisterSource());
        vo.setStatus(user.getStatus());
        vo.setLastLoginAt(user.getLastLoginAt());
        vo.setCreatedAt(user.getCreatedAt());
        return vo;
    }

    /**
     * §4.1.2 部分更新：只更新传入的字段，未传的保持原值。
     *
     * <p>points/growthValue/levelCode/status/phone/avatarFileId 在本 DTO 里物理不存在，
     * 前端多传直接被 Jackson 忽略，不报错（§1.10 只读派生字段口径）。
     */
    @Transactional(rollbackFor = Exception.class)
    public void updateMe(Long userId, UserProfileUpdateRequest request) {
        User user = requireUser(userId);
        if (request.getNickname() != null) {
            String nickname = request.getNickname().trim();
            int length = nickname.codePointCount(0, nickname.length());
            if (length < NICKNAME_MIN || length > NICKNAME_MAX) {
                throw new BizException(ErrorCode.NICKNAME_INVALID);
            }
            user.setNickname(nickname);
        }
        if (request.getGender() != null) {
            if (!GENDER_WHITELIST.contains(request.getGender())) {
                throw new BizException(ErrorCode.GENDER_INVALID);
            }
            user.setGender(request.getGender());
        }
        if (request.getBirthDate() != null) {
            if (request.getBirthDate().isAfter(LocalDate.now())) {
                throw new BizException(ErrorCode.BAD_REQUEST, "出生日期不能晚于今天");
            }
            user.setBirthDate(request.getBirthDate());
        }
        if (request.getEmail() != null) {
            // 空串视为清空（email 唯一索引允许 NULL）
            user.setEmail(request.getEmail().isBlank() ? null : request.getEmail().trim());
        }
        try {
            userService.updateById(user);
        } catch (DuplicateKeyException emailTaken) {
            throw new BizException(ErrorCode.CONFLICT, "该邮箱已被使用");
        }
    }

    /**
     * §4.1.3 会员卡片。{@code nextLevel} 在 GOLD 时为 null（前端不画进度目标）；
     * {@code checkinDays} 恒 0（8205，无签到表）。
     */
    public MemberStatsVO memberStats(Long userId) {
        User user = requireUser(userId);
        int growth = zero(user.getGrowthValue());
        String current = levelAppService.levelCodeOf(growth);

        MemberStatsVO vo = new MemberStatsVO();
        vo.setPoints(zero(user.getPoints()));
        vo.setGrowthValue(growth);
        vo.setCurrentLevel(new LevelVO(current, levelAppService.levelName(current), levelAppService.levelNeed(current), null));
        if (LevelAppService.BRONZE.equals(current)) {
            vo.setNextLevel(gapLevel(LevelAppService.SILVER, growth));
        } else if (LevelAppService.SILVER.equals(current)) {
            vo.setNextLevel(gapLevel(LevelAppService.GOLD, growth));
        }
        vo.setLevels(List.of(
            new LevelVO(LevelAppService.BRONZE, levelAppService.levelName(LevelAppService.BRONZE), levelAppService.levelNeed(LevelAppService.BRONZE), null),
            new LevelVO(LevelAppService.SILVER, levelAppService.levelName(LevelAppService.SILVER), levelAppService.levelNeed(LevelAppService.SILVER), null),
            new LevelVO(LevelAppService.GOLD, levelAppService.levelName(LevelAppService.GOLD), levelAppService.levelNeed(LevelAppService.GOLD), null)));
        vo.setCheckinDays(0);
        return vo;
    }

    private LevelVO gapLevel(String code, int growth) {
        int need = levelAppService.levelNeed(code);
        return new LevelVO(code, levelAppService.levelName(code), need, Math.max(0, need - growth));
    }

    /**
     * 本模块的用户读取口径：软删行（已注销）{@code getById} 返回 null → {@code 401}。
     * 头里的 userId 对应用户已不存在，等同于登录态失效，不返回 404 泄露资源信息。
     */
    private User requireUser(Long userId) {
        User user = userService.getById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        return user;
    }

    private static int zero(Integer value) {
        return value == null ? 0 : value;
    }
}
