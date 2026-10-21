package com.asher.haiwu.community.service.impl;

import com.asher.haiwu.community.entity.CommunityPost;
import com.asher.haiwu.community.mapper.CommunityPostMapper;
import com.asher.haiwu.community.service.CommunityPostService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * COMMUNITY_POST 服务实现。事务边界只画在本模块的 appservice 层，见后端完整路线 §1。
 */
@Service
public class CommunityPostServiceImpl extends ServiceImpl<CommunityPostMapper, CommunityPost> implements CommunityPostService {
}
