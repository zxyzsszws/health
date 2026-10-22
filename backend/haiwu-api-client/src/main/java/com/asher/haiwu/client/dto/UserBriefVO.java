package com.asher.haiwu.client.dto;

import lombok.Data;

/**
 * 跨服务用户摘要（API接口文档.md §5.3）。community 域取帖子/评论作者署名用。
 *
 * <p>**无 {@code avatarUrl}**：文件服务在 v1.5 不存在（R12），{@code avatarFileId} 恒 {@code "0"}，
 * 头像由前端按 userId 走本地映射。
 *
 * <p>{@code initials} 由 user 服务按昵称生成，前端不再自己切字（§8.2）。
 */
@Data
public class UserBriefVO {

    private Long userId;
    private String nickname;
    private Long avatarFileId;
    private Integer gender;
    /** 昵称首字，服务端生成 */
    private String initials;
    private String levelCode;
    private String levelName;
}