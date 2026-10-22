package com.asher.haiwu.user.appservice;

import com.asher.haiwu.user.entity.UserToken;
import com.asher.haiwu.user.entity.VerificationCode;
import com.asher.haiwu.user.service.UserTokenService;
import com.asher.haiwu.user.service.VerificationCodeService;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 失败路径上的安全写操作，独立事务提交。
 *
 * <p>为什么不能留在 {@code AuthAppService} 里：那边的方法都是 {@code @Transactional(rollbackFor =
 * Exception.class)}，而失败路径的写法是「先写库、再抛 {@code BizException}」——抛异常即回滚，
 * 写下的东西会被一起撤销。这里的两处写入恰恰是防暴力破解与重放保护的唯一落地动作，
 * 必须用 {@code REQUIRES_NEW} 保证在调用方回滚后仍然生效：
 *
 * <ul>
 *   <li>验证码错码时 {@code attempts} 自增、达上限置 {@code expired}（§2.5）——否则计数永远为 0，
 *       可以无限次猜码；</li>
 *   <li>refreshToken 重放时吊销该用户全部会话（§2.1）——否则「重放即全部下线」只是句注释。</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthGuardAppService {

    private static final String STATUS_EXPIRED = "expired";

    private final VerificationCodeService verificationCodeService;
    private final UserTokenService userTokenService;

    /**
     * 错码计数 +1，达到上限把该条作废。返回自增后的次数，调用方据此决定报 {@code 1002} 还是 {@code 1003}。
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public int recordFailedAttempt(VerificationCode code) {
        int attempts = (code.getAttempts() == null ? 0 : code.getAttempts()) + 1;
        VerificationCode patch = new VerificationCode();
        patch.setId(code.getId());
        patch.setAttempts(attempts);
        if (attempts >= (code.getMaxAttempts() == null ? 0 : code.getMaxAttempts())) {
            patch.setStatus(STATUS_EXPIRED);
        }
        verificationCodeService.updateById(patch);
        return attempts;
    }

    /** 把一条验证码置为 expired（已过期、已用、超次等场景）。 */
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void markExpired(VerificationCode code) {
        if (STATUS_EXPIRED.equals(code.getStatus())) {
            return;
        }
        VerificationCode patch = new VerificationCode();
        patch.setId(code.getId());
        patch.setStatus(STATUS_EXPIRED);
        verificationCodeService.updateById(patch);
    }

    /**
     * 吊销该用户全部未吊销会话。重放检测专用：检测到旧 refreshToken 被再次使用，视为令牌已泄露，
     * 强制该用户所有设备重新登录。
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public int revokeAllSessions(Long userId) {
        UserToken patch = new UserToken();
        patch.setRevokedAt(LocalDateTime.now());
        int revoked = userTokenService.getBaseMapper().update(patch, Wrappers.<UserToken>lambdaUpdate()
            .eq(UserToken::getUserId, userId)
            .isNull(UserToken::getRevokedAt));
        log.warn("refreshToken 重放，userId={} 吊销全部会话 {} 条", userId, revoked);
        return revoked;
    }
}
