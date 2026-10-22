package com.asher.haiwu.user.appservice;

import com.asher.haiwu.common.api.PageQuery;
import com.asher.haiwu.common.api.PageResult;
import com.asher.haiwu.user.entity.UserToken;
import com.asher.haiwu.user.service.UserTokenService;
import com.asher.haiwu.user.vo.UserSessionVO;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 我的会话列表（API接口文档.md §2.6 {@code GET /user-token}）。
 *
 * <p>只返回本人行（{@code user_id} 来自 {@code X-User-Id}，§2.2），已吊销的一并返回并以
 * {@code revokedAt} 区分——账号安全页要展示登录历史。{@code refresh_token_hash} 屏蔽（§1.10）。
 * 吊销走 {@link AuthAppService#revokeSessionById}，本服务不写。
 */
@Service
@RequiredArgsConstructor
public class SessionAppService {

    private final UserTokenService userTokenService;

    public PageResult<UserSessionVO> page(Long userId, PageQuery query) {
        Page<UserToken> page = userTokenService.page(
            Page.of(query.getPage(), query.getPageSize()),
            Wrappers.<UserToken>lambdaQuery()
                .eq(UserToken::getUserId, userId)
                .orderByDesc(UserToken::getCreatedAt)
                .orderByDesc(UserToken::getId));
        List<UserSessionVO> records = page.getRecords().stream().map(SessionAppService::toVO).toList();
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(), records);
    }

    private static UserSessionVO toVO(UserToken row) {
        UserSessionVO vo = new UserSessionVO();
        vo.setId(row.getId());
        vo.setDeviceInfo(row.getDeviceInfo());
        vo.setIp(row.getIp());
        vo.setExpiresAt(row.getExpiresAt());
        vo.setRevokedAt(row.getRevokedAt());
        vo.setLastUsedAt(row.getLastUsedAt());
        vo.setCreatedAt(row.getCreatedAt());
        return vo;
    }
}
