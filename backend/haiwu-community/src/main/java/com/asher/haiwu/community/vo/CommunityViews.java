package com.asher.haiwu.community.vo;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Data;

/** 对外 VO 不暴露实体与审核内部列；Long 保持公共 Jackson 字符串协议。 */
public final class CommunityViews {
    private CommunityViews() { }
    public record Topic(Long id, String name, String description, String icon, int postCount,
                        int todayPostCount, int sortOrder) { }
    public record Author(Long userId, String name, String tag, String avatarUrl) { }
    public record Product(Long productId, Long skuId, String remark, String name, BigDecimal price,
                          String imageAlt, Long mainImageFileId, boolean offShelf) { }
    public record Published(Long id, String type, String title, String status, String auditStatus,
                            LocalDateTime publishedAt) { }
    @Data
    public static class Post {
        private Long id;
        private String type;
        private String title;
        private String summary;
        private Author author;
        private LocalDateTime createdAt;
        private int likeCount;
        private int commentCount;
        private int favoriteCount;
        private int viewCount;
        private Integer answeredCount;
        private Long topicId;
        private String topicName;
        private List<Object> media = List.of();
        @com.fasterxml.jackson.annotation.JsonProperty("isTop")
        private boolean isTop;
        private int relatedProductCount;
        private boolean liked;
        private boolean favorited;
    }
    @Data
    @lombok.EqualsAndHashCode(callSuper = true)
    public static class Detail extends Post {
        private String content;
        private List<String> tagNames;
        private List<Product> relatedProducts;
        private String status;
        private LocalDateTime publishedAt;
        private LocalDateTime lastCommentAt;
        private boolean disclosed;
        private List<Comment> answers;
    }
    @Data
    @lombok.EqualsAndHashCode(callSuper = true)
    public static class Mine extends Post {
        private String status;
        private String auditStatus;
        private String auditReason;
        private List<String> hitWords;
    }
    @Data
    public static class Comment {
        private Long id;
        private Long postId;
        private Long parentId;
        private Long rootId;
        private int floorNo;
        private int replyNo;
        private String role;
        private Author author;
        private String expertTitle;
        private String organization;
        private String content;
        private int likeCount;
        private boolean liked;
        private int replyCount;
        private boolean accepted;
        private String status;
        private LocalDateTime createdAt;
        private List<Comment> children = List.of();
    }
}
