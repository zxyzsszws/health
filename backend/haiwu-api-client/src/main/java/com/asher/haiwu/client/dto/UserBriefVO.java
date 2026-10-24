package com.asher.haiwu.client.dto;

import lombok.Data;

/**
 * 跨服务用户摘要（API接口文档.md §5.3）。community 域取帖子/评论作者署名用。
 *
 * <p>不新增 URL 字段：媒体扩展后 {@code avatarFileId} 可为真实 ID，community 按非零 ID
 * 组合既有 {@code /api/v1/user/media/{id}}；旧 0 值继续首字占位。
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
