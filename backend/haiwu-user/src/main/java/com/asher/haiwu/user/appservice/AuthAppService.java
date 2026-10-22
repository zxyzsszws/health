package com.asher.haiwu.user.appservice;

import com.asher.haiwu.common.api.ErrorCode;
import com.asher.haiwu.common.exception.BizException;
import com.asher.haiwu.user.config.HaiwuUserProperties;
import com.asher.haiwu.user.dto.LoginRequest;
import com.asher.haiwu.user.dto.RefreshRequest;
import com.asher.haiwu.user.dto.VerificationCodeRequest;
import com.asher.haiwu.user.entity.User;
import com.asher.haiwu.user.entity.UserToken;
import com.asher.haiwu.user.entity.VerificationCode;
import com.asher.haiwu.user.security.JwtTokenIssuer;
import com.asher.haiwu.user.security.RefreshTokenCodec;
import com.asher.haiwu.user.service.RoleQueryService;
import com.asher.haiwu.user.service.UserService;
import com.asher.haiwu.user.service.UserTokenService;
import com.asher.haiwu.user.service.VerificationCodeService;
import com.asher.haiwu.user.support.DisplaySupport;
import com.asher.haiwu.user.support.VerificationCodeSender;
import com.asher.haiwu.user.vo.AuthUserVO;
import com.asher.haiwu.user.vo.CaptchaSendVO;
import com.asher.haiwu.user.vo.LoginResponseVO;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 鉴权与会话编排（API接口文档.md §2.1 / §2.5 / §2.6）。
 *
 * <p>令牌模型：access 是 30 分钟 JWT（不落库），refresh 是 30 天不透明串（只存 SHA-256 摘要）。
 * 刷新即轮换；已吊销的 token 被再次使用视为重放 → 吊销该用户全部会话 + {@code 1103}。
 *
 * <p>{@code USER.status} 的网关侧缓存（§2.4）不在本模块写入：v1.5 没有任何改变 status 的用户侧
 * 接口（禁用属运营后台，本期未开通），所以这里不需要删键。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthAppService {

    /** v1.5 唯一开放的验证码场景（§2.5：其余四值保留取值但不开放接口）。 */
    public static final String SCENE_LOGIN = "login";

    private static final String STATUS_SENT = "sent";
    private static final String STATUS_VERIFIED = "verified";
    private static final String STATUS_USED = "used";
    private static final int CODE_MAX_ATTEMPTS = 5;
    /** USER_TOKEN.device_info 列宽，超长截断（§2.6） */
    private static final int DEVICE_INFO_MAX = 255;

    private final HaiwuUserProperties properties;
    private final UserService userService;
    private final UserTokenService userTokenService;
    private final VerificationCodeService verificationCodeService;
    private final RoleQueryService roleQueryService;
    private final LevelAppService levelAppService;
    private final JwtTokenIssuer jwtTokenIssuer;
    private final VerificationCodeSender codeSender;
    private final AuthGuardAppService authGuardAppService;

    // ---------------------------------------------------------------- 验证码

    public CaptchaSendVO sendVerificationCode(VerificationCodeRequest request, String clientIp) {
        String scene = request.getScene() == null ? "" : request.getScene().trim();
        if (!SCENE_LOGIN.equals(scene)) {
            // register / reset_password / bind_phone / delete_account：取值保留，接口未开通
            throw new BizException(ErrorCode.CAPTCHA_SCENE_NOT_ENABLED);
        }
        Duration ttl = properties.getCaptcha().getTtl();
        long intervalSeconds = properties.getCaptcha().getTargetInterval().toSeconds();

        VerificationCode latest = latestCode(request.getTarget(), scene);
        if (latest != null) {
            long elapsed = Duration.between(latest.getCreatedAt(), LocalDateTime.now()).getSeconds();
            if (elapsed < intervalSeconds) {
                throw new BizException(ErrorCode.CAPTCHA_TOO_FREQUENT,
                    ErrorCode.CAPTCHA_TOO_FREQUENT.getMessage(),
                    // 秒数不是主键/外键，用 int 避免被 §1.4 的 Long→string 序列化器转成字符串
                    Map.of("retryAfterSeconds", (int) Math.max(1, intervalSeconds - elapsed)));
            }
        }
        int ipLimit = properties.getCaptcha().getIpHourLimit();
        Long ipCount = verificationCodeService.count(Wrappers.<VerificationCode>lambdaQuery()
            .eq(VerificationCode::getSendIp, clientIp)
            .ge(VerificationCode::getCreatedAt, LocalDateTime.now().minusHours(1)));
        if (ipCount != null && ipCount >= ipLimit) {
            throw new BizException(ErrorCode.CAPTCHA_TOO_FREQUENT,
                ErrorCode.CAPTCHA_TOO_FREQUENT.getMessage(), Map.of("retryAfterSeconds", 3600));
        }

        String code = String.format("%06d", ThreadLocalRandom.current().nextInt(1_000_000));
        VerificationCode entity = new VerificationCode();
        entity.setTarget(request.getTarget());
        entity.setScene(scene);
        entity.setCodeHash(RefreshTokenCodec.codeHash(code));
        // §2.5：code_text 仅 dev/test 写入，生产必须 NULL；任何环境都不经接口下发
        entity.setCodeText(codeSender.storeCodeText() ? code : null);
        entity.setStatus(STATUS_SENT);
        entity.setAttempts(0);
        entity.setMaxAttempts(CODE_MAX_ATTEMPTS);
        entity.setSendIp(clientIp);
        entity.setExpiresAt(LocalDateTime.now().plus(ttl));
        verificationCodeService.save(entity);
        codeSender.send(request.getTarget(), scene, code);
        return new CaptchaSendVO(Math.toIntExact(ttl.toSeconds()), Math.toIntExact(intervalSeconds));
    }

    // ---------------------------------------------------------------- 登录

    @Transactional(rollbackFor = Exception.class)
    public LoginResponseVO login(LoginRequest request, String clientIp) {
        VerificationCode code = consumeCode(request.getPhone(), SCENE_LOGIN, request.getCode());
        code.setStatus(STATUS_USED);
        code.setVerifiedAt(LocalDateTime.now());
        verificationCodeService.updateById(code);

        Account account = ensureAccount(request.getPhone());
        User user = account.user();
        if (Integer.valueOf(0).equals(user.getStatus())) {
            throw new BizException(ErrorCode.ACCOUNT_DISABLED);
        }
        LocalDateTime now = LocalDateTime.now();
        user.setLastLoginAt(now);
        userService.updateById(user);

        List<String> roles = roleQueryService.roleCodesOf(user.getId());
        IssuedSession session = issueSession(user, request.getDeviceInfo(), clientIp, now);
        return buildLoginResponse(user, roles, session.refreshToken(), account.created());
    }

    /**
     * 首登即注册（R11）：按 phone 查不到就建号。
     *
     * <p>{@code nickname} 在 DB 是 NOT NULL，而验证码登录没有昵称输入入口，用「用户 + 手机号后四位」
     * 兜底（如 {@code 用户6620}），个人中心可改。撞 {@code uk_phone} 有两种可能：并发建号（重试读到了
     * 对方写的行），或该手机号曾注销（软删行仍占唯一索引）——后者 v1.5 没有恢复入口（§2.5
     * {@code delete_account} 场景未开通），如实报 {@code 409}。
     */
    private Account ensureAccount(String phone) {
        User existing = userService.getOne(Wrappers.<User>lambdaQuery().eq(User::getPhone, phone), false);
        if (existing != null) {
            return new Account(existing, false);
        }
        User created = new User();
        created.setPhone(phone);
        created.setNickname("用户" + phone.substring(phone.length() - 4));
        created.setGender(0);
        created.setPoints(0);
        created.setGrowthValue(0);
        created.setLevelCode(LevelAppService.BRONZE);
        created.setRegisterSource("app");
        created.setStatus(1);
        created.setAvatarFileId(0L);
        try {
            userService.save(created);
        } catch (DuplicateKeyException race) {
            User concurrent = userService.getOne(Wrappers.<User>lambdaQuery().eq(User::getPhone, phone), false);
            if (concurrent == null) {
                throw new BizException(ErrorCode.CONFLICT, "该手机号已注销，暂不支持重新注册");
            }
            return new Account(concurrent, false);
        }
        roleQueryService.grantDefaultRole(created.getId());
        log.info("验证码首登建号 userId={} phone={}", created.getId(), DisplaySupport.maskPhone(phone));
        return new Account(created, true);
    }

    // ---------------------------------------------------------------- 刷新 / 退出

    /**
     * 轮换刷新（§2.1）。旧 refreshToken 立即吊销并返回新的；已吊销的被再次使用视为重放，
     * 吊销该用户全部会话。
     */
    @Transactional(rollbackFor = Exception.class)
    public LoginResponseVO refresh(RefreshRequest request, String clientIp) {
        String raw = request.getRefreshToken().trim();
        if (!raw.startsWith(RefreshTokenCodec.PREFIX)) {
            // 拿 accessToken（JWT）来调 refresh
            throw new BizException(ErrorCode.TOKEN_TYPE_MISMATCH);
        }
        UserToken presented = userTokenService.getOne(Wrappers.<UserToken>lambdaQuery()
            .eq(UserToken::getRefreshTokenHash, RefreshTokenCodec.hash(raw)), false);
        if (presented == null) {
            // 摘要查不到：伪造或已被清理，与重放同口径
            throw new BizException(ErrorCode.REFRESH_TOKEN_REVOKED);
        }
        if (presented.getRevokedAt() != null) {
            // 独立事务：本方法随后抛异常会回滚，吊销必须自己提交，否则重放保护等于没有
            authGuardAppService.revokeAllSessions(presented.getUserId());
            throw new BizException(ErrorCode.REFRESH_TOKEN_REVOKED);
        }
        if (presented.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new BizException(ErrorCode.REFRESH_TOKEN_EXPIRED);
        }
        User user = userService.getById(presented.getUserId());
        if (user == null) {
            // 用户已注销（软删）：会话一并失效
            authGuardAppService.revokeAllSessions(presented.getUserId());
            throw new BizException(ErrorCode.REFRESH_TOKEN_REVOKED);
        }
        if (Integer.valueOf(0).equals(user.getStatus())) {
            throw new BizException(ErrorCode.ACCOUNT_DISABLED);
        }

        LocalDateTime now = LocalDateTime.now();
        presented.setRevokedAt(now);
        userTokenService.updateById(presented);
        IssuedSession next = issueSession(user, presented.getDeviceInfo(), clientIp, now);
        return buildLoginResponse(user, roleQueryService.roleCodesOf(user.getId()), next.refreshToken(), false);
    }

    /**
     * 退出登录：吊销当前会话，行保留作会话审计（§2.1）。
     *
     * <p>access token 只标识用户、不标识会话，所以吊销必须带 refreshToken——契约没钉参数位置，
     * 这里定在请求体（与 {@code /auth/refresh} 一致）。不属于自己的、已吊销的一律静默成功，
     * 避免用错误响应探测他人会话。
     */
    @Transactional(rollbackFor = Exception.class)
    public void logout(RefreshRequest request, Long userId) {
        UserToken token = userTokenService.getOne(Wrappers.<UserToken>lambdaQuery()
            .eq(UserToken::getRefreshTokenHash, RefreshTokenCodec.hash(request.getRefreshToken().trim())), false);
        if (token != null && token.getUserId().equals(userId)) {
            revoke(token);
        }
    }

    /** 供 {@code DELETE /user-token/{id}} 用：只认本人的会话，其余静默成功。 */
    @Transactional(rollbackFor = Exception.class)
    public void revokeSessionById(Long sessionId, Long userId) {
        UserToken token = userTokenService.getById(sessionId);
        if (token != null && token.getUserId().equals(userId)) {
            revoke(token);
        }
    }

    private void revoke(UserToken token) {
        if (token.getRevokedAt() == null) {
            token.setRevokedAt(LocalDateTime.now());
            userTokenService.updateById(token);
        }
    }

    // ---------------------------------------------------------------- 校验与签发

    /**
     * 验证码比对：无记录/错码 {@code 1002}、过期 {@code 1001}、超次 {@code 1003}。
     *
     * <p>{@code attempts} 只在比对失败时自增，命中上限即把该条置 {@code expired}
     * （§2.5「超限作废该条并需重新发送」）。
     */
    private VerificationCode consumeCode(String target, String scene, String code) {
        VerificationCode latest = latestCode(target, scene);
        if (latest == null) {
            throw new BizException(ErrorCode.CAPTCHA_MISMATCH);
        }
        if (!STATUS_SENT.equals(latest.getStatus())
            || latest.getExpiresAt().isBefore(LocalDateTime.now())) {
            authGuardAppService.markExpired(latest);
            throw new BizException(ErrorCode.CAPTCHA_EXPIRED);
        }
        if (nullToZero(latest.getAttempts()) >= nullToZero(latest.getMaxAttempts())) {
            authGuardAppService.markExpired(latest);
            throw new BizException(ErrorCode.CAPTCHA_ATTEMPTS_EXCEEDED);
        }
        if (!RefreshTokenCodec.codeHash(code).equals(latest.getCodeHash())) {
            // 独立事务自增：本方法随后抛异常，计数若跟着回滚就永远停在 0，可以无限次猜码
            int attempts = authGuardAppService.recordFailedAttempt(latest);
            throw new BizException(attempts >= nullToZero(latest.getMaxAttempts())
                ? ErrorCode.CAPTCHA_ATTEMPTS_EXCEEDED
                : ErrorCode.CAPTCHA_MISMATCH);
        }
        latest.setStatus(STATUS_VERIFIED);
        return latest;
    }

    /** 最近一条：{@code idx_target_scene_time} 覆盖，按 id 倒序取一条（同 target+scene 只有最新一条可用）。 */
    private VerificationCode latestCode(String target, String scene) {
        return verificationCodeService.getOne(Wrappers.<VerificationCode>lambdaQuery()
            .eq(VerificationCode::getTarget, target)
            .eq(VerificationCode::getScene, scene)
            .orderByDesc(VerificationCode::getId)
            .last("limit 1"), false);
    }

    /** 落库的是摘要，返回的是明文——两者绝不共用一个字段，避免明文被当成 hash 回写。 */
    private IssuedSession issueSession(User user, String deviceInfo, String ip, LocalDateTime now) {
        String refreshToken = RefreshTokenCodec.generate();
        UserToken row = new UserToken();
        row.setUserId(user.getId());
        row.setRefreshTokenHash(RefreshTokenCodec.hash(refreshToken));
        row.setDeviceInfo(truncate(deviceInfo, DEVICE_INFO_MAX));
        row.setIp(ip);
        row.setExpiresAt(now.plus(properties.getAuth().getRefreshTokenTtl()));
        row.setLastUsedAt(now);
        userTokenService.save(row);
        return new IssuedSession(row, refreshToken);
    }

    private LoginResponseVO buildLoginResponse(User user, List<String> roles, String refreshToken, boolean newAccount) {
        LoginResponseVO response = new LoginResponseVO();
        response.setAccessToken(jwtTokenIssuer.issue(
            user.getId(), user.getNickname(), levelAppService.levelCodeOf(nullToZero(user.getGrowthValue())), roles));
        response.setRefreshToken(refreshToken);
        response.setTokenType("Bearer");
        // §1.4 的 Long→string 序列化器只管主键/外键；有效期是秒数，必须是裸数字
        response.setExpiresIn(Math.toIntExact(jwtTokenIssuer.getExpiresIn()));
        response.setUser(toAuthUser(user, newAccount, false));
        return response;
    }

    private AuthUserVO toAuthUser(User user, boolean newAccount, boolean loggedIn) {
        AuthUserVO vo = new AuthUserVO();
        vo.setId(user.getId());
        vo.setNickname(user.getNickname());
        vo.setPhone(DisplaySupport.maskPhone(user.getPhone()));
        String level = levelAppService.levelCodeOf(nullToZero(user.getGrowthValue()));
        vo.setLevelCode(level);
        vo.setLevelName(levelAppService.levelName(level));
        vo.setPoints(nullToZero(user.getPoints()));
        vo.setGrowthValue(nullToZero(user.getGrowthValue()));
        vo.setNewAccount(newAccount);
        vo.setLoggedIn(loggedIn);
        return vo;
    }

    /** {@code GET /auth/me}：与登录响应的 {@code user} 同形，另含 {@code loggedIn}（§2.6）。 */
    public AuthUserVO currentUser(Long userId) {
        User user = userService.getById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        return toAuthUser(user, false, true);
    }

    private static int nullToZero(Integer value) {
        return value == null ? 0 : value;
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    private record Account(User user, boolean created) {
    }

    /** 签发结果：落库的会话行 + 只在这一处可见一次的 refresh 明文（§1.10）。 */
    private record IssuedSession(UserToken row, String refreshToken) {
    }
}
