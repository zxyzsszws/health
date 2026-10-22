package com.asher.haiwu.user.vo;

import java.time.LocalDateTime;
import lombok.Data;

/**
 * 我的会话列表条目（§2.6 GET /user-token）。
 *
 * <p>{@code refresh_token_hash} 是凭据，屏蔽（§1.10）；明文令牌任何接口都不回显。
 * {@code revokedAt} 有值即已吊销，前端可据此区分「当前会话 / 历史会话」。
 */
@Data
public class UserSessionVO {

    private Long id;
    private String deviceInfo;
    private String ip;
    private LocalDateTime expiresAt;
    private LocalDateTime revokedAt;
    private LocalDateTime lastUsedAt;
    private LocalDateTime createdAt;
}
