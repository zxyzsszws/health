package com.asher.haiwu.community.service.impl;

import com.asher.haiwu.community.entity.PostComment;
import com.asher.haiwu.community.mapper.PostCommentMapper;
import com.asher.haiwu.community.service.PostCommentService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * POST_COMMENT 服务实现。事务边界只画在本模块的 appservice 层，见后端完整路线 §1。
 */
@Service
public class PostCommentServiceImpl extends ServiceImpl<PostCommentMapper, PostComment> implements PostCommentService {
}
