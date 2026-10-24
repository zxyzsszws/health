package com.asher.haiwu.user.appservice;

import com.asher.haiwu.client.dto.GrowthGrantRequest;
import com.asher.haiwu.client.dto.PointBalanceVO;
import com.asher.haiwu.client.dto.PointsChangeRequest;
import com.asher.haiwu.client.dto.UserAvailabilityVO;
import com.asher.haiwu.client.dto.UserBasicsVO;
import com.asher.haiwu.client.dto.UserBriefVO;
import com.asher.haiwu.common.api.ErrorCode;
import com.asher.haiwu.common.exception.BizException;
import com.asher.haiwu.user.entity.User;
import com.asher.haiwu.user.mapper.UserMapper;
import com.asher.haiwu.user.service.UserService;
import com.asher.haiwu.user.support.DisplaySupport;
import com.asher.haiwu.user.support.RedisIdempotency;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 内部接口编排（API接口文档.md §5.3 #1/#3 + §5.5 幂等）。
 *
 * <p>与对外接口的两条硬差异（§5.1）：路径 {@code /internal/v1/**} 不经网关路由；{@code userId}
 * **显式入参**，绝不读 {@code X-User-Id}——内部调用方是服务不是用户，头在这里没有语义。
 *
 * <p>积分/成长值的幂等（§5.5）：Redis {@code points:change:{bizType}:{bizId}} 与
 * {@code growth:grant:{bizType}:{bizId}}，{@code SET NX EX 604800}（7 天）。占位成功才是真实变动；
 * 命中已存在的键 → 返回当前余额且 {@code changed=false}，调用方据此区分重复投递。v1.5 没有积分
 * 流水表（{@code 8219}），余额是唯一事实源，幂等键是唯一的防重复加减手段，因此**更新失败时删键**
 * 让调用方可安全重试。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InternalAppService {

    /** §5.3：积分变动 bizType 白名单 */
    private static final Set<String> POINTS_BIZ_TYPES =
        Set.of("order_deduct", "order_refund", "order_reward", "admin_adjust");
    /** §5.3：成长值发放 bizType 白名单（R15 口径确认前调用方不得调用，见 DTO 注释） */
    private static final Set<String> GROWTH_BIZ_TYPES = Set.of("order_receive");
    private static final String GROWTH_GRANT_PREFIX = "growth:grant:";
    private static final int BRIEF_MAX_IDS = 50;

    private final UserService userService;
    private final UserMapper userMapper;
    private final LevelAppService levelAppService;
    private final RedisIdempotency idempotency;

    /**
     * #3 批量取作者署名（community 用）。不存在的 id 不出现在返回列表里（§5.3），
     * 顺序按 DB 返回，调用方按 userId 自行映射。
     */
    public List<UserBriefVO> briefUsers(List<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return List.of();
        }
        if (userIds.size() > BRIEF_MAX_IDS) {
            throw new BizException(ErrorCode.BAD_REQUEST, "userIds 最多 50 个");
        }
        List<Long> distinct = userIds.stream().filter(java.util.Objects::nonNull).distinct().toList();
        List<UserBriefVO> briefs = new ArrayList<>(distinct.size());
        for (User user : userService.listByIds(distinct)) {
            UserBriefVO vo = new UserBriefVO();
            vo.setUserId(user.getId());
            vo.setNickname(user.getNickname());
            vo.setAvatarFileId(user.getAvatarFileId() == null ? 0L : user.getAvatarFileId());
            vo.setGender(user.getGender());
            vo.setInitials(DisplaySupport.initials(user.getNickname()));
            String level = levelAppService.levelCodeOf(zero(user.getGrowthValue()));
            vo.setLevelCode(level);
            vo.setLevelName(levelAppService.levelName(level));
            briefs.add(vo);
        }
        return briefs;
    }

    /**
     * #1 下单前置校验。{@code available = status == 1 && deleted_at IS NULL}。
     *
     * <p>软删行 {@code getById} 查不到（逻辑删除过滤），所以「行在但查不到」= 已注销：
     * 用不带逻辑删除过滤的 {@code exists} 判存在性，两个信号分开返回，shop 侧统一转 {@code 1102}。
     */
    public UserAvailabilityVO checkAvailability(Long userId) {
        User user = userService.getById(userId);
        UserAvailabilityVO vo = new UserAvailabilityVO();
        vo.setUserId(userId);
        if (user != null) {
            vo.setStatus(user.getStatus());
            vo.setDeleted(false);
            vo.setAvailable(Integer.valueOf(1).equals(user.getStatus()));
            return vo;
        }
        boolean rowExists = userMapper.exists(Wrappers.<User>lambdaQuery().eq(User::getId, userId));
        vo.setStatus(null);
        vo.setDeleted(rowExists);
        vo.setAvailable(false);
        return vo;
    }

    /**
     * #1 积分变动：{@code points} 正数发放、负数扣减。
     *
     * <p>扣减用带守卫的 CAS（{@code points + delta >= 0}）而不是先读后写：并发扣分时不允许扣成
     * 负数，靠 SQL 条件而不是靠应用层判断。守卫没命中（影响 0 行）说明余额不足，报 {@code 409}，
     * 并**释放幂等键**——扣不成不该占住这笔业务号。
     */
    @Transactional(rollbackFor = Exception.class)
    public PointBalanceVO changePoints(PointsChangeRequest request) {
        requireBizType(request.getBizType(), POINTS_BIZ_TYPES);
        if (request.getUserId() == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "userId 必填");
        }
        int delta = request.getPoints() == null ? 0 : request.getPoints();
        if (delta == 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "points 不能为 0");
        }
        String key = RedisIdempotency.POINTS_CHANGE_PREFIX + request.getBizType() + ":" + request.getBizId();
        if (!idempotency.tryAcquire(key, "points:" + delta, RedisIdempotency.WEEK)) {
            log.info("积分变动命中幂等键，不重复加减 key={}", key);
            return balance(request.getUserId(), false);
        }
        // delta 是校验过的 int，拼进 SQL 无注入面；MP 的 setSql 不接占位符，只能如此
        boolean updated = userService.update(Wrappers.<User>lambdaUpdate()
            .setSql("points = points + " + delta)
            .eq(User::getId, request.getUserId())
            .apply("points + " + delta + " >= 0"));
        if (!updated) {
            idempotency.release(key);
            User existing = userService.getById(request.getUserId());
            if (existing == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "用户不存在");
            }
            throw new BizException(ErrorCode.CONFLICT, "积分余额不足");
        }
        log.info("积分变动 userId={} delta={} bizType={} bizId={} remark={}",
            request.getUserId(), delta, request.getBizType(), request.getBizId(), request.getRemark());
        return balance(request.getUserId(), true);
    }

    /**
     * #1 成长值只增不减，变动后按 §3.1 阈值回写 {@code USER.level_code}。
     *
     * <p>{@code growth = 0} 视为真实请求但无变动：仍占幂等键、仍回等级，{@code changed=true}
     * 只表示「本次确实执行了发放」，调用方要的是幂等保护，不是数字比较。
     */
    @Transactional(rollbackFor = Exception.class)
    public PointBalanceVO grantGrowth(GrowthGrantRequest request) {
        requireBizType(request.getBizType(), GROWTH_BIZ_TYPES);
        if (request.getUserId() == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "userId 必填");
        }
        int growth = request.getGrowth() == null ? 0 : request.getGrowth();
        if (growth < 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "成长值只增不减，growth 必须 ≥ 0");
        }
        String key = GROWTH_GRANT_PREFIX + request.getBizType() + ":" + request.getBizId();
        if (!idempotency.tryAcquire(key, "growth:" + growth, RedisIdempotency.WEEK)) {
            log.info("成长值发放命中幂等键，不重复累加 key={}", key);
            return balance(request.getUserId(), false);
        }
        User user = userService.getById(request.getUserId());
        if (user == null) {
            idempotency.release(key);
            throw new BizException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        int newGrowth = zero(user.getGrowthValue()) + growth;
        String level = levelAppService.syncLevel(user, newGrowth);
        userService.update(Wrappers.<User>lambdaUpdate()
            .set(User::getGrowthValue, newGrowth)
            .set(User::getLevelCode, level)
            .eq(User::getId, user.getId()));
        log.info("成长值发放 userId={} +{} → {}（{}）bizType={} bizId={}",
            user.getId(), growth, newGrowth, level, request.getBizType(), request.getBizId());
        return balance(user.getId(), true);
    }

    /**
     * #1 积分余额只读（结算预览用）。
     *
     * <p>与 {@link #changePoints} 的区别是**完全不写**：预览是纯计算接口，不能借写接口取数。
     * 用户不存在报 {@code 404}——调用方是已登录用户，查不到说明账号被物理删了，属于异常。
     */
    public PointBalanceVO pointBalance(Long userId) {
        return balance(userId, false);
    }

    /**
     * 当前余额快照。
     *
     * <p>读的是**已提交**的行：本方法在事务内被调用，返回的是自己刚写的值（REPEATABLE READ 下
     * 自己的修改可见）。调用方要的是「变动后的余额」，不是强隔离保证。
     */
    private PointBalanceVO balance(Long userId, boolean changed) {
        User user = userService.getById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        PointBalanceVO vo = new PointBalanceVO();
        vo.setUserId(userId);
        vo.setPoints(zero(user.getPoints()));
        vo.setGrowthValue(zero(user.getGrowthValue()));
        vo.setChanged(changed);
        return vo;
    }

    /**
     * #7 健康域取建档默认值与年龄派生所需的两个字段（§5.2）。
     *
     * <p>与 {@link #pointBalance} 的差异：用户不存在时**返回 {@code null} 而不是 404**。
     * 调用方是「用户正在打开健康档案页」这个场景，账号刚被物理删除时应当看到「无档案」的
     * 正常降级，而不是一个 500 错误页——查不到就当作「没有默认值」。
     */
    public UserBasicsVO userBasics(Long userId) {
        User user = userService.getById(userId);
        if (user == null) {
            log.info("userBasics：用户不存在，返回 null 供调用方降级 userId={}", userId);
            return null;
        }
        UserBasicsVO vo = new UserBasicsVO();
        vo.setUserId(user.getId());
        vo.setGender(user.getGender());
        vo.setBirthDate(user.getBirthDate());
        return vo;
    }

    private static void requireBizType(String bizType, Set<String> whitelist) {
        if (bizType == null || !whitelist.contains(bizType)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "bizType 非法：" + bizType + "，允许 " + whitelist);
        }
    }

    private static int zero(Integer value) {
        return value == null ? 0 : value;
    }
}
