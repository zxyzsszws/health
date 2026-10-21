package com.asher.haiwu.community.service.impl;

import com.asher.haiwu.community.entity.PostMedia;
import com.asher.haiwu.community.mapper.PostMediaMapper;
import com.asher.haiwu.community.service.PostMediaService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * POST_MEDIA 服务实现。事务边界只画在本模块的 appservice 层，见后端完整路线 §1。
 */
@Service
public class PostMediaServiceImpl extends ServiceImpl<PostMediaMapper, PostMedia> implements PostMediaService {
}
