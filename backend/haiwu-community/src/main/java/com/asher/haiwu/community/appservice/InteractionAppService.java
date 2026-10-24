package com.asher.haiwu.community.appservice;

import com.asher.haiwu.client.ShopClient;
import com.asher.haiwu.common.api.*;
import com.asher.haiwu.common.exception.BizException;
import com.asher.haiwu.community.dto.InteractionRequest;
import com.asher.haiwu.community.dto.PostPublishRequest.RelatedProduct;
import com.asher.haiwu.community.entity.UserFavorite;
import com.asher.haiwu.community.mapper.UserFavoriteMapper;
import com.asher.haiwu.web.context.UserContextInterceptor;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@RequiredArgsConstructor
public class InteractionAppService {
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final CommunityPostAppService posts;
    private final UserFavoriteMapper favorites;
    private final ShopClient shop;

    public record LikeStatus(Long targetId, boolean liked) { }
    public record Favorite(Long id, String targetType, Long targetId, String title, String url, boolean offShelf,
                           Long mainImageFileId, BigDecimal priceSnapshot, BigDecimal favoritedPrice,
                           BigDecimal currentPrice, LocalDateTime createdAt) { }
    private record Target(String title, String url, boolean offShelf, Long image, BigDecimal price) { }

    public void like(String type, Long id, boolean on) {
        validate(type, id, List.of("post", "comment")); Long user = UserContextInterceptor.current().requireUserId();
        transaction.executeWithoutResult(tx -> {
            Long postId = id;
            if ("comment".equals(type)) {
                var rows = jdbc.queryForList("SELECT post_id FROM POST_COMMENT WHERE id=?", Long.class, id);
                if (rows.isEmpty()) {
                    if (on) throw new BizException(ErrorCode.POST_NOT_FOUND);
                    jdbc.update("DELETE FROM USER_LIKE WHERE user_id=? AND target_type=? AND target_id=?", user, type, id);
                    return;
                }
                postId = rows.get(0);
            }
            if (on) lockPost(postId);
            else jdbc.queryForList("SELECT id FROM COMMUNITY_POST WHERE id=? FOR UPDATE", Long.class, postId);
            String targetTable = "post".equals(type) ? "COMMUNITY_POST" : "POST_COMMENT";
            if (on && "comment".equals(type) && jdbc.queryForList("SELECT id FROM POST_COMMENT WHERE id=? AND status='published' AND deleted_at IS NULL FOR UPDATE", Long.class, id).isEmpty()) throw new BizException(ErrorCode.POST_NOT_FOUND);
            int changed = on
                ? jdbc.update("INSERT INTO USER_LIKE(user_id,target_type,target_id) SELECT ?,?,? WHERE NOT EXISTS (SELECT 1 FROM USER_LIKE WHERE user_id=? AND target_type=? AND target_id=?)", user, type, id, user, type, id)
                : jdbc.update("DELETE FROM USER_LIKE WHERE user_id=? AND target_type=? AND target_id=?", user, type, id);
            if (changed > 0) jdbc.update("UPDATE " + targetTable + " SET like_count=GREATEST(like_count+?,0) WHERE id=?", on ? 1 : -1, id);
        });
    }

    public List<LikeStatus> status(String type, List<Long> ids) {
        if (ids == null || ids.isEmpty() || ids.size() > 50) throw new BizException(ErrorCode.BAD_REQUEST);
        ids.forEach(id -> validate(type, id, List.of("post", "comment")));
        Long user = UserContextInterceptor.current().requireUserId();
        var args = new ArrayList<Object>(); args.add(user); args.add(type); args.addAll(ids);
        var liked = new HashSet<>(jdbc.queryForList("SELECT target_id FROM USER_LIKE WHERE user_id=? AND target_type=? AND target_id IN (" + String.join(",", Collections.nCopies(ids.size(), "?")) + ")", Long.class, args.toArray()));
        return ids.stream().distinct().map(id -> new LikeStatus(id, liked.contains(id))).toList();
    }

    public void favorite(InteractionRequest request, boolean on) {
        String type = request.targetType(); Long id = request.targetId();
        validate(type, id, List.of("post", "product", "shop")); Long user = UserContextInterceptor.current().requireUserId();
        if (request.folderName() != null && request.folderName().length() > 64) throw new BizException(ErrorCode.BAD_REQUEST);
        if (on && favorites.selectCount(Wrappers.<UserFavorite>lambdaQuery().eq(UserFavorite::getUserId, user).eq(UserFavorite::getTargetType, type).eq(UserFavorite::getTargetId, id)) > 0) return;
        Target target = on ? target(type, id, true) : null;
        transaction.executeWithoutResult(tx -> {
            if ("post".equals(type) && on) lockPost(id);
            if ("post".equals(type) && !on) jdbc.queryForList("SELECT id FROM COMMUNITY_POST WHERE id=? FOR UPDATE", Long.class, id);
            if (on) {
                // 唯一键兜底并发重复添加，不更新既有价格快照。
                int inserted = jdbc.update("INSERT IGNORE INTO USER_FAVORITE(user_id,target_type,target_id,folder_name,price_snapshot,favorited_price) VALUES(?,?,?,?,?,?)", user, type, id, request.folderName(), target.price(), target.price());
                if (inserted > 0 && "post".equals(type)) jdbc.update("UPDATE COMMUNITY_POST SET favorite_count=favorite_count+1 WHERE id=?", id);
            } else {
                int deleted = jdbc.update("DELETE FROM USER_FAVORITE WHERE user_id=? AND target_type=? AND target_id=?", user, type, id);
                if (deleted > 0 && "post".equals(type)) jdbc.update("UPDATE COMMUNITY_POST SET favorite_count=GREATEST(favorite_count-1,0) WHERE id=?", id);
            }
        });
    }

    public PageResult<Favorite> favorites(String type, PageQuery query) {
        if (type != null && !List.of("post", "product", "shop").contains(type)) throw new BizException(ErrorCode.BAD_REQUEST);
        Long user = UserContextInterceptor.current().requireUserId();
        var page = favorites.selectPage(new Page<>(query.getPage(), query.getPageSize()), Wrappers.<UserFavorite>lambdaQuery()
            .eq(UserFavorite::getUserId, user).eq(type != null, UserFavorite::getTargetType, type).orderByDesc(UserFavorite::getCreatedAt, UserFavorite::getId));
        var currentTargets = batchTargets(page.getRecords());
        var rows = page.getRecords().stream().map(f -> {
            var current = currentTargets.get(f.getTargetType() + ":" + f.getTargetId());
            BigDecimal low = f.getFavoritedPrice();
            if (current.price() != null && (low == null || current.price().compareTo(low) < 0)) {
                low = current.price();
                jdbc.update("UPDATE USER_FAVORITE SET favorited_price=LEAST(COALESCE(favorited_price,?),?) WHERE id=? AND user_id=?", low, low, f.getId(), user);
            }
            return new Favorite(f.getId(), f.getTargetType(), f.getTargetId(), current.title(), current.url(), current.offShelf(), current.image(), f.getPriceSnapshot(), low, current.price(), f.getCreatedAt());
        }).toList();
        return PageResult.of(page.getTotal(), query.getPage(), query.getPageSize(), rows);
    }

    /** 一页最多两次远程调用，避免下游不可用时逐项等待超时。 */
    private Map<String, Target> batchTargets(List<UserFavorite> rows) {
        var result = new HashMap<String, Target>();
        for (var row : rows) {
            String type = row.getTargetType(); Long id = row.getTargetId();
            result.put(type + ":" + id, new Target("内容已失效或暂不可用", route(type, id), true, null, null));
            if ("post".equals(type)) result.put(type + ":" + id, target(type, id, false));
        }
        var productRefs = rows.stream().filter(f -> "product".equals(f.getTargetType())).map(f -> new RelatedProduct(f.getTargetId(), null, null)).toList();
        for (var product : posts.products(productRefs, false)) {
            result.put("product:" + product.productId(), new Target(product.name(), route("product", product.productId()), product.offShelf(), product.mainImageFileId(), product.price()));
        }
        var shopIds = rows.stream().filter(f -> "shop".equals(f.getTargetType())).map(UserFavorite::getTargetId).toList();
        if (!shopIds.isEmpty()) {
            try {
                var response = shop.shopBrief(shopIds);
                if (response != null && response.getCode() == 0 && response.getData() != null) {
                    for (var store : response.getData()) result.put("shop:" + store.shopId(), new Target(store.name(), route("shop", store.shopId()), store.offShelf(), store.mainImageFileId(), null));
                }
            } catch (RuntimeException unavailable) { /* 保留预填充的失效引用。 */ }
        }
        return result;
    }

    private String route(String type, Long id) {
        return "post".equals(type) ? "/community/post/" + id : "product".equals(type) ? "/shop/product/" + id : "/shop/brand/" + id;
    }

    private Target target(String type, Long id, boolean strict) {
        String url = route(type, id);
        try {
            if ("post".equals(type)) {
                var post = posts.visible(id); return new Target(post.getTitle(), url, false, null, null);
            }
            if ("product".equals(type)) {
                var product = posts.products(List.of(new RelatedProduct(id, null, null)), strict).get(0);
                return new Target(product.name(), url, product.offShelf(), product.mainImageFileId(), product.price());
            }
            var response = shop.shopBrief(List.of(id));
            if (response == null || response.getCode() != 0 || response.getData() == null || response.getData().isEmpty()) throw new BizException(ErrorCode.NOT_FOUND);
            var store = response.getData().get(0);
            if (strict && store.offShelf()) throw new BizException(ErrorCode.CONFLICT, "店铺已停业");
            return new Target(store.name(), url, store.offShelf(), store.mainImageFileId(), null);
        } catch (RuntimeException unavailable) {
            if (strict) throw unavailable;
            return new Target("内容已失效或暂不可用", url, true, null, null);
        }
    }

    private void lockPost(Long id) {
        var rows = jdbc.queryForList("SELECT id FROM COMMUNITY_POST WHERE id=? AND status='published' AND audit_status='approved' AND deleted_at IS NULL FOR UPDATE", Long.class, id);
        if (rows.isEmpty()) throw new BizException(ErrorCode.POST_NOT_FOUND);
    }
    private void validate(String type, Long id, List<String> types) {
        if (type == null || !types.contains(type) || id == null || id <= 0) throw new BizException(ErrorCode.BAD_REQUEST);
    }
}
