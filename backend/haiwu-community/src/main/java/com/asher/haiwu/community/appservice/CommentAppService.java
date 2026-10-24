package com.asher.haiwu.community.appservice;

import com.asher.haiwu.common.api.*;
import com.asher.haiwu.common.exception.BizException;
import com.asher.haiwu.community.dto.CommentCreateRequest;
import com.asher.haiwu.community.entity.CommunityPost;
import com.asher.haiwu.community.entity.PostComment;
import com.asher.haiwu.community.mapper.CommunityPostMapper;
import com.asher.haiwu.community.mapper.PostCommentMapper;
import com.asher.haiwu.community.support.CommunityAuthors;
import com.asher.haiwu.community.support.SensitiveWordGuard;
import com.asher.haiwu.community.vo.CommunityViews.Comment;
import com.asher.haiwu.web.auth.PermissionCatalog;
import com.asher.haiwu.web.context.UserContextInterceptor;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.time.LocalDateTime;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CommentAppService {
    private final PostCommentMapper comments;
    private final CommunityPostMapper posts;
    private final CommunityPostAppService postApp;
    private final SensitiveWordGuard guard;
    private final CommunityAuthors authors;
    private final JdbcTemplate jdbc;

    public PageResult<Comment> list(Long postId, PageQuery query) {
        postApp.visible(postId);
        var page = comments.selectPage(new Page<>(query.getPage(), query.getPageSize()),
            Wrappers.<PostComment>lambdaQuery().eq(PostComment::getPostId, postId).isNull(PostComment::getParentId)
                .eq(PostComment::getStatus, "published").orderByAsc(PostComment::getFloorNo, PostComment::getId));
        return PageResult.of(page.getTotal(), query.getPage(), query.getPageSize(), trees(page.getRecords()));
    }

    public List<Comment> answers(Long postId) {
        return trees(comments.selectList(Wrappers.<PostComment>lambdaQuery().eq(PostComment::getPostId, postId)
            .eq(PostComment::getStatus, "published").eq(PostComment::getRole, "expert").isNull(PostComment::getParentId)
            .orderByDesc(PostComment::getAccepted).orderByAsc(PostComment::getCreatedAt, PostComment::getId)));
    }

    @Transactional
    public Comment create(Long postId, CommentCreateRequest request) {
        var context = UserContextInterceptor.current(); Long user = context.requireUserId();
        String content = request.getContent() == null ? "" : request.getContent().trim();
        if (content.isEmpty() || content.codePointCount(0, content.length()) > 300) throw new BizException(ErrorCode.COMMENT_TOO_LONG);
        String requestedRole = request.getRole();
        if (requestedRole != null && !List.of("user", "expert").contains(requestedRole)) throw new BizException(ErrorCode.BAD_REQUEST);
        if ("expert".equals(requestedRole) && !PermissionCatalog.grants(context.getRoles(), "community:comment:expert")) throw new BizException(ErrorCode.EXPERT_ROLE_REQUIRED);
        if ((request.getExpertTitle() != null && request.getExpertTitle().length() > 64) ||
            (request.getOrganization() != null && request.getOrganization().length() > 128)) throw new BizException(ErrorCode.BAD_REQUEST);
        guard.check(content, "comment");
        // 帖子行锁串行化楼层分配、采纳、删除及计数器；每条写路径都先锁帖子后锁评论。
        var post = lock(postId);
        boolean expert = "expert".equals(requestedRole);
        if (expert && (!"qa".equals(post.getType()) || request.getParentId() != null)) throw new BizException(ErrorCode.EXPERT_ANSWER_TYPE_MISMATCH);
        var row = new PostComment(); row.setPostId(postId); row.setUserId(user); row.setContent(content);
        row.setRole(expert ? "expert" : user.equals(post.getUserId()) ? "author" : "user");
        row.setStatus("published"); row.setAccepted(0); row.setLikeCount(0); row.setReplyCount(0);
        row.setFloorNo(0); row.setReplyNo(0);
        if (expert) { row.setExpertTitle(request.getExpertTitle()); row.setOrganization(request.getOrganization()); }
        if (request.getParentId() != null) {
            var parent = currentComment(request.getParentId());
            if (parent == null || !postId.equals(parent.getPostId()) || !"published".equals(parent.getStatus())) throw new BizException(ErrorCode.POST_NOT_FOUND);
            if (parent.getParentId() != null) throw new BizException(ErrorCode.COMMENT_NESTING_TOO_DEEP);
            row.setParentId(parent.getId()); row.setRootId(parent.getId());
            var replyNumbers = jdbc.queryForList("SELECT reply_no FROM POST_COMMENT WHERE parent_id=? ORDER BY reply_no DESC LIMIT 1 FOR UPDATE", Integer.class, parent.getId());
            row.setReplyNo(replyNumbers.isEmpty() ? 1 : replyNumbers.get(0) + 1);
            jdbc.update("UPDATE POST_COMMENT SET reply_count=reply_count+1 WHERE id=?", parent.getId());
        } else {
            var floorNumbers = jdbc.queryForList("SELECT floor_no FROM POST_COMMENT WHERE post_id=? ORDER BY floor_no DESC LIMIT 1 FOR UPDATE", Integer.class, postId);
            row.setFloorNo(floorNumbers.isEmpty() ? 1 : floorNumbers.get(0) + 1);
        }
        comments.insert(row);
        jdbc.update("UPDATE COMMUNITY_POST SET comment_count=comment_count+1,answer_count=answer_count+?,last_comment_at=? WHERE id=?", expert ? 1 : 0, LocalDateTime.now(), postId);
        return trees(List.of(row)).get(0);
    }

    @Transactional
    public void accept(Long commentId, boolean accepted) {
        Long user = UserContextInterceptor.current().requireUserId();
        var initial = requireComment(commentId); var post = lock(initial.getPostId());
        var row = currentComment(commentId);
        if (!user.equals(post.getUserId())) throw new BizException(ErrorCode.POST_NOT_AUTHOR);
        if (!"qa".equals(post.getType()) || !"expert".equals(row.getRole()) || row.getParentId() != null) throw new BizException(ErrorCode.EXPERT_ANSWER_TYPE_MISMATCH);
        if (accepted && !jdbc.queryForList("SELECT id FROM POST_COMMENT WHERE post_id=? AND accepted=1 AND id<>? FOR UPDATE", Long.class, post.getId(), commentId).isEmpty()) throw new BizException(ErrorCode.ANSWER_ALREADY_ACCEPTED);
        // 不通过软删取消采纳，释放生成列唯一索引占位。
        jdbc.update("UPDATE POST_COMMENT SET accepted=? WHERE id=?", accepted ? 1 : 0, commentId);
    }

    @Transactional
    public void delete(Long commentId) {
        Long user = UserContextInterceptor.current().requireUserId();
        var initial = requireComment(commentId); var post = lock(initial.getPostId());
        var row = currentComment(commentId);
        if (!user.equals(row.getUserId()) && !user.equals(post.getUserId())) throw new BizException(ErrorCode.FORBIDDEN);
        int removed = jdbc.update("UPDATE POST_COMMENT SET status='deleted',deleted_at=NOW(),accepted=0 WHERE (id=? OR parent_id=?) AND status='published' AND deleted_at IS NULL", commentId, commentId);
        if (row.getParentId() != null) jdbc.update("UPDATE POST_COMMENT SET reply_count=GREATEST(reply_count-1,0) WHERE id=?", row.getParentId());
        jdbc.update("UPDATE COMMUNITY_POST SET comment_count=GREATEST(comment_count-?,0),answer_count=GREATEST(answer_count-?,0) WHERE id=?", removed, "expert".equals(row.getRole()) ? 1 : 0, post.getId());
    }

    private CommunityPost lock(Long id) {
        var row = posts.selectOne(Wrappers.<CommunityPost>lambdaQuery().eq(CommunityPost::getId, id).last("FOR UPDATE"));
        if (row == null || !"published".equals(row.getStatus()) || !"approved".equals(row.getAuditStatus())) throw new BizException(ErrorCode.POST_NOT_FOUND);
        return row;
    }
    private PostComment requireComment(Long id) {
        var row = comments.selectById(id);
        if (row == null || !"published".equals(row.getStatus())) throw new BizException(ErrorCode.POST_NOT_FOUND);
        return row;
    }

    private PostComment currentComment(Long id) {
        var row = comments.selectOne(Wrappers.<PostComment>lambdaQuery().eq(PostComment::getId, id).last("FOR UPDATE"));
        if (row == null || !"published".equals(row.getStatus())) throw new BizException(ErrorCode.POST_NOT_FOUND);
        return row;
    }

    private List<Comment> trees(List<PostComment> roots) {
        if (roots.isEmpty()) return List.of();
        var rows = new ArrayList<>(roots);
        var children = comments.selectList(Wrappers.<PostComment>lambdaQuery().in(PostComment::getParentId, roots.stream().map(PostComment::getId).toList())
            .eq(PostComment::getStatus, "published").orderByAsc(PostComment::getReplyNo, PostComment::getId));
        rows.addAll(children); authors.load(rows.stream().map(PostComment::getUserId).toList());
        var liked = new HashSet<Long>(); Long viewer = UserContextInterceptor.current().getUserId();
        if (viewer != null) {
            var args = new ArrayList<Object>(); args.add(viewer); rows.forEach(r -> args.add(r.getId()));
            liked.addAll(jdbc.queryForList("SELECT target_id FROM USER_LIKE WHERE user_id=? AND target_type='comment' AND target_id IN (" + String.join(",", Collections.nCopies(rows.size(), "?")) + ")", Long.class, args.toArray()));
        }
        Map<Long, Comment> mapped = new HashMap<>();
        for (var row : rows) {
            var vo = new Comment(); org.springframework.beans.BeanUtils.copyProperties(row, vo, "accepted", "author", "children");
            vo.setAccepted(row.getAccepted() == 1); vo.setAuthor(authors.author(row.getUserId(), null)); vo.setLiked(liked.contains(row.getId()));
            mapped.put(row.getId(), vo);
        }
        for (var root : roots) mapped.get(root.getId()).setChildren(children.stream().filter(c -> root.getId().equals(c.getParentId())).map(c -> mapped.get(c.getId())).toList());
        return roots.stream().map(r -> mapped.get(r.getId())).toList();
    }
}
