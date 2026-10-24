package com.asher.haiwu.community.dto;

import lombok.Data;

@Data
public class CommentCreateRequest {
    private String content;
    private Long parentId;
    /** 仅显式 expert 启用专家门禁；author 由服务端派生。 */
    private String role;
    private String expertTitle;
    private String organization;
}
