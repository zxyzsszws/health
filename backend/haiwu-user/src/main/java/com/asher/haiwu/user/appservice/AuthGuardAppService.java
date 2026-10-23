package com.asher.haiwu.user.appservice;

import com.asher.haiwu.user.entity.UserToken;
import com.asher.haiwu.user.service.UserTokenService;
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
 * 写下的东西会被一起撤销。这里的写入是重放保护的唯一落地动作，必须用 {@code REQUIRES_NEW}
 * 保证在调用方回滚后仍然生效：refreshToken 重放时吊销该用户全部会话（§2.1），否则
 * 「重放即全部下线」只是句注释。
 *
 * <p>验证码的失败计数与作废已不在本类：v1.5 起验证码存 Redis，计数与删除在一次 Lua 里原子完成
 * （{@code VerificationCodeStore}），Redis 不参与调用方的事务，天然不会随回滚丢失。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthGuardAppService {

    private final UserTokenService userTokenService;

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
