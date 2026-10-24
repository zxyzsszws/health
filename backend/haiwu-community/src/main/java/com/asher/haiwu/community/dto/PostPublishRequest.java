package com.asher.haiwu.community.dto;

import java.util.List;
import lombok.Data;

/** 不接受作者 ID、审核结果或计数器；社区媒体仍按 §4.5.3 降级。 */
@Data
public class PostPublishRequest {
    private String type;
    private String title;
    private String content;
    private Long topicId;
    private List<String> tagNames;
    private String constitution;
    private Boolean disclosed;
    private List<RelatedProduct> relatedProducts;

    public record RelatedProduct(Long productId, Long skuId, String remark) { }
}
