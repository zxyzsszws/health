package com.asher.haiwu.community.appservice;

import com.asher.haiwu.client.ShopClient;
import com.asher.haiwu.common.api.ErrorCode;
import com.asher.haiwu.common.api.PageQuery;
import com.asher.haiwu.common.api.PageResult;
import com.asher.haiwu.common.exception.BizException;
import com.asher.haiwu.community.dto.PostPublishRequest;
import com.asher.haiwu.community.dto.PostPublishRequest.RelatedProduct;
import com.asher.haiwu.community.entity.CommunityPost;
import com.asher.haiwu.community.entity.CommunityTopic;
import com.asher.haiwu.community.mapper.CommunityPostMapper;
import com.asher.haiwu.community.mapper.CommunityTopicMapper;
import com.asher.haiwu.community.support.CommunityAuthors;
import com.asher.haiwu.community.support.SensitiveWordGuard;
import com.asher.haiwu.community.vo.CommunityViews.*;
import com.asher.haiwu.web.context.UserContextInterceptor;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@RequiredArgsConstructor
@Slf4j
public class CommunityPostAppService {
    private final CommunityPostMapper posts;
    private final CommunityTopicMapper topics;
    private final SensitiveWordGuard guard;
    private final CommunityAuthors authors;
    private final ShopClient shop;
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final TransactionTemplate transaction;
    @Value("${haiwu.community.tag-max:5}")
    private int tagMax;
    private static final List<String> CONSTITUTIONS = List.of("平和质", "气虚质", "阳虚质", "阴虚质", "痰湿质", "湿热质", "血瘀质", "气郁质", "特禀质");

    public List<Topic> topics() {
        return topics.selectList(Wrappers.<CommunityTopic>lambdaQuery().eq(CommunityTopic::getStatus, "active")
            .orderByAsc(CommunityTopic::getSortOrder, CommunityTopic::getId)).stream()
            .map(t -> new Topic(t.getId(), t.getName(), t.getDescription(), t.getIcon(), t.getPostCount(), t.getTodayPostCount(), t.getSortOrder())).toList();
    }

    public PageResult<Post> feed(PageQuery query, Long topicId, String type, String sortBy) {
        if (type != null && !List.of("share", "qa").contains(type)) throw new BizException(ErrorCode.BAD_REQUEST);
        if (!List.of("latest", "hot").contains(sortBy)) throw new BizException(ErrorCode.BAD_REQUEST);
        var where = Wrappers.<CommunityPost>lambdaQuery().eq(CommunityPost::getStatus, "published")
            .eq(CommunityPost::getAuditStatus, "approved").eq(topicId != null, CommunityPost::getTopicId, topicId)
            .eq(type != null, CommunityPost::getType, type).orderByDesc(CommunityPost::getIsTop);
        if (sortBy.equals("hot")) where.orderByDesc(CommunityPost::getLikeCount, CommunityPost::getCommentCount);
        where.orderByDesc(CommunityPost::getPublishedAt, CommunityPost::getId);
        var page = posts.selectPage(new Page<>(query.getPage(), query.getPageSize()), where);
        return PageResult.of(page.getTotal(), query.getPage(), query.getPageSize(), cards(page.getRecords()));
    }

    public PageResult<Mine> mine(PageQuery query, String status) {
        Long user = UserContextInterceptor.current().requireUserId();
        if (status != null && !List.of("draft", "published", "hidden", "deleted", "pending", "rejected").contains(status)) {
            throw new BizException(ErrorCode.BAD_REQUEST);
        }
        // mine 必须包含软删行，不能复用 MyBatis-Plus 默认的逻辑删除查询。
        String condition = "user_id=?";
        var args = new ArrayList<Object>(); args.add(user);
        if (status != null) {
            condition += List.of("pending", "rejected").contains(status) ? " AND audit_status=?" : " AND status=?";
            args.add(status);
        }
        long total = jdbc.queryForObject("SELECT COUNT(*) FROM COMMUNITY_POST WHERE " + condition, Long.class, args.toArray());
        args.add(query.getPageSize()); args.add((long) (query.getPage() - 1) * query.getPageSize());
        var rows = jdbc.query("SELECT * FROM COMMUNITY_POST WHERE " + condition + " ORDER BY created_at DESC,id DESC LIMIT ? OFFSET ?",
            new org.springframework.jdbc.core.BeanPropertyRowMapper<>(CommunityPost.class), args.toArray());
        var cards = cards(rows);
        var result = new ArrayList<Mine>();
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i); var mine = new Mine(); BeanUtils.copyProperties(cards.get(i), mine);
            mine.setStatus(row.getStatus()); mine.setAuditStatus(row.getAuditStatus()); mine.setAuditReason(row.getAuditReason());
            mine.setHitWords(row.getAuditWords() == null ? List.of() : List.of(row.getAuditWords().split(",")));
            result.add(mine);
        }
        return PageResult.of(total, query.getPage(), query.getPageSize(), result);
    }

    public Detail detail(Long id) {
        var post = visible(id);
        jdbc.update("UPDATE COMMUNITY_POST SET view_count=view_count+1 WHERE id=? AND status='published' AND audit_status='approved' AND deleted_at IS NULL", id);
        var result = new Detail(); BeanUtils.copyProperties(cards(List.of(post)).get(0), result);
        result.setViewCount(post.getViewCount() + 1); result.setContent(post.getContent());
        result.setTagNames(read(post.getTagNamesJson(), new TypeReference<List<String>>() { }));
        result.setRelatedProducts(products(references(post), false));
        result.setStatus(post.getStatus()); result.setPublishedAt(post.getPublishedAt());
        result.setLastCommentAt(post.getLastCommentAt()); result.setDisclosed(post.getDisclosed() == 1);
        result.setAnswers(List.of()); // 控制器用评论用例补齐，避免用例间循环依赖。
        return result;
    }

    public Published publish(PostPublishRequest request) {
        Long user = UserContextInterceptor.current().requireUserId();
        if (request == null || !List.of("share", "qa").contains(Objects.toString(request.getType(), ""))) throw new BizException(ErrorCode.BAD_REQUEST);
        String title = text(request.getTitle()), content = text(request.getContent());
        if (length(title) < 6 || length(title) > 40) throw new BizException(ErrorCode.POST_TITLE_INVALID);
        if (length(content) < 20 || length(content) > 1000) throw new BizException(ErrorCode.POST_CONTENT_INVALID);
        if (!Boolean.TRUE.equals(request.getDisclosed())) throw new BizException(ErrorCode.POST_DISCLOSE_REQUIRED);
        var tags = request.getTagNames() == null ? List.<String>of() : request.getTagNames();
        if (tags.size() > tagMax || tags.stream().anyMatch(t -> t == null || text(t).isEmpty() || length(t) > 8)) throw new BizException(ErrorCode.POST_TAG_INVALID);
        String constitution = text(request.getConstitution());
        if (!constitution.isEmpty() && !CONSTITUTIONS.contains(constitution)) throw new BizException(ErrorCode.BAD_REQUEST, "体质标签非法");
        var refs = request.getRelatedProducts() == null ? List.<RelatedProduct>of() : request.getRelatedProducts();
        if (refs.size() > 3) throw new BizException(ErrorCode.POST_RELATED_PRODUCT_LIMIT);
        if (refs.stream().anyMatch(r -> r == null || r.productId() == null || r.productId() <= 0 || (r.skuId() != null && r.skuId() <= 0) || length(text(r.remark())) > 255)) throw new BizException(ErrorCode.BAD_REQUEST);
        if (refs.stream().map(RelatedProduct::productId).distinct().count() != refs.size()) throw new BizException(ErrorCode.BAD_REQUEST, "关联商品不可重复");
        if (request.getTopicId() == null) throw new BizException(ErrorCode.TOPIC_INVALID);
        guard.check(title + "\n" + content + "\n" + String.join(" ", tags), "post");
        products(refs, true); // 远程只读在本地事务之前，不持有数据库锁等待网络。
        return transaction.execute(tx -> {
            var topic = topics.selectOne(Wrappers.<CommunityTopic>lambdaQuery().eq(CommunityTopic::getId, request.getTopicId()).last("FOR UPDATE"));
            if (topic == null || !"active".equals(topic.getStatus())) throw new BizException(ErrorCode.TOPIC_INVALID);
            var post = new CommunityPost();
            post.setUserId(user); post.setTopicId(topic.getId()); post.setType(request.getType());
            post.setTitle(title); post.setContent(content);
            post.setSummary(content.substring(0, content.offsetByCodePoints(0, Math.min(200, length(content)))));
            post.setConstitutionTag(constitution.isEmpty() ? null : constitution); post.setDisclosed(1);
            post.setTagNamesJson(write(tags)); post.setRelatedProductIdsJson(write(refs));
            post.setStatus("published"); post.setAuditStatus("approved"); post.setAuditedAt(LocalDateTime.now());
            post.setPublishedAt(LocalDateTime.now()); post.setIsTop(0);
            post.setViewCount(0); post.setLikeCount(0); post.setCommentCount(0); post.setFavoriteCount(0); post.setAnswerCount(0);
            posts.insert(post);
            jdbc.update("UPDATE COMMUNITY_TOPIC SET post_count=post_count+1 WHERE id=?", topic.getId());
            return new Published(post.getId(), post.getType(), post.getTitle(), post.getStatus(), post.getAuditStatus(), post.getPublishedAt());
        });
    }

    public void delete(Long id) {
        Long user = UserContextInterceptor.current().requireUserId();
        transaction.executeWithoutResult(tx -> {
            var post = posts.selectOne(Wrappers.<CommunityPost>lambdaQuery().eq(CommunityPost::getId, id).last("FOR UPDATE"));
            if (post == null) throw new BizException(ErrorCode.POST_NOT_FOUND);
            if (!user.equals(post.getUserId())) throw new BizException(ErrorCode.POST_NOT_AUTHOR);
            jdbc.update("UPDATE COMMUNITY_POST SET status='deleted',deleted_at=NOW() WHERE id=?", id);
            if ("published".equals(post.getStatus()) && "approved".equals(post.getAuditStatus())) {
                jdbc.update("UPDATE COMMUNITY_TOPIC SET post_count=GREATEST(post_count-1,0) WHERE id=?", post.getTopicId());
            }
        });
    }

    public CommunityPost visible(Long id) {
        if (id == null || id <= 0) throw new BizException(ErrorCode.POST_NOT_FOUND);
        var post = posts.selectById(id);
        if (post == null || !"published".equals(post.getStatus()) || !"approved".equals(post.getAuditStatus())) throw new BizException(ErrorCode.POST_NOT_FOUND);
        return post;
    }

    private List<Post> cards(List<CommunityPost> rows) {
        if (rows.isEmpty()) return List.of();
        authors.load(rows.stream().map(CommunityPost::getUserId).toList());
        var topicNames = new HashMap<Long, String>();
        topics.selectByIds(rows.stream().map(CommunityPost::getTopicId).distinct().toList()).forEach(t -> topicNames.put(t.getId(), t.getName()));
        Long viewer = UserContextInterceptor.current().getUserId();
        Set<Long> likes = targets("USER_LIKE", viewer, rows), favorites = targets("USER_FAVORITE", viewer, rows);
        return rows.stream().map(p -> {
            var card = new Post(); card.setId(p.getId()); card.setType(p.getType()); card.setTitle(p.getTitle());
            card.setSummary(p.getSummary()); card.setAuthor(authors.author(p.getUserId(), p.getConstitutionTag()));
            card.setCreatedAt(p.getCreatedAt()); card.setLikeCount(p.getLikeCount()); card.setCommentCount(p.getCommentCount());
            card.setFavoriteCount(p.getFavoriteCount()); card.setViewCount(p.getViewCount());
            card.setAnsweredCount("qa".equals(p.getType()) ? p.getAnswerCount() : null);
            card.setTopicId(p.getTopicId()); card.setTopicName(topicNames.get(p.getTopicId())); card.setTop(p.getIsTop() == 1);
            card.setRelatedProductCount(references(p).size()); card.setLiked(likes.contains(p.getId())); card.setFavorited(favorites.contains(p.getId()));
            return card;
        }).toList();
    }

    private Set<Long> targets(String table, Long user, List<CommunityPost> rows) {
        if (user == null) return Set.of();
        String placeholders = String.join(",", Collections.nCopies(rows.size(), "?"));
        var args = new ArrayList<Object>(); args.add(user); rows.forEach(p -> args.add(p.getId()));
        return new HashSet<>(jdbc.queryForList("SELECT target_id FROM " + table + " WHERE user_id=? AND target_type='post' AND target_id IN (" + placeholders + ")", Long.class, args.toArray()));
    }

    private List<RelatedProduct> references(CommunityPost post) {
        return read(post.getRelatedProductIdsJson(), new TypeReference<List<RelatedProduct>>() { });
    }

    public List<Product> products(List<RelatedProduct> refs, boolean requireSellable) {
        if (refs.isEmpty()) return List.of();
        try {
            var response = shop.productBrief(refs.stream().map(RelatedProduct::productId).distinct().toList(),
                refs.stream().map(RelatedProduct::skuId).filter(Objects::nonNull).distinct().toList());
            if (response == null || response.getCode() != 0 || response.getData() == null) throw new BizException(ErrorCode.PRODUCT_NOT_FOUND);
            return refs.stream().map(ref -> {
                var product = response.getData().stream().filter(p -> p.getProductId().equals(ref.productId()) && (ref.skuId() == null || ref.skuId().equals(p.getSkuId()))).findFirst().orElse(null);
                boolean off = product == null || Boolean.TRUE.equals(product.getOffShelf());
                if (requireSellable && product == null) throw new BizException(ErrorCode.PRODUCT_NOT_FOUND);
                if (requireSellable && off) throw new BizException(ErrorCode.PRODUCT_OFF_SALE);
                return new Product(ref.productId(), ref.skuId() == null && product != null ? product.getSkuId() : ref.skuId(), ref.remark(),
                    product == null ? "商品已失效" : product.getName(), product == null ? null : product.getPrice(),
                    product == null ? null : product.getName(), product == null ? null : product.getMainImageFileId(), off);
            }).toList();
        } catch (RuntimeException failure) {
            if (requireSellable) throw failure;
            log.warn("关联商品暂不可用，保留引用并标记失效");
            return refs.stream().map(r -> new Product(r.productId(), r.skuId(), r.remark(), "商品暂不可用", null, null, null, true)).toList();
        }
    }

    private <T> List<T> read(String value, TypeReference<List<T>> type) {
        if (value == null || value.isBlank()) return List.of();
        try { return json.readValue(value, type); }
        catch (java.io.IOException invalid) { throw new IllegalStateException("社区 JSON 数据损坏", invalid); }
    }
    private String write(Object value) {
        try { return json.writeValueAsString(value); }
        catch (com.fasterxml.jackson.core.JsonProcessingException invalid) { throw new IllegalStateException(invalid); }
    }
    private static String text(String value) { return value == null ? "" : value.trim(); }
    private static int length(String value) { return value.codePointCount(0, value.length()); }
}
