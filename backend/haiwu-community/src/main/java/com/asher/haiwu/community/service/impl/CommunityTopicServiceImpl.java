package com.asher.haiwu.community.service.impl;

import com.asher.haiwu.community.entity.CommunityTopic;
import com.asher.haiwu.community.mapper.CommunityTopicMapper;
import com.asher.haiwu.community.service.CommunityTopicService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * COMMUNITY_TOPIC 服务实现。事务边界只画在本模块的 appservice 层，见后端完整路线 §1。
 */
@Service
public class CommunityTopicServiceImpl extends ServiceImpl<CommunityTopicMapper, CommunityTopic> implements CommunityTopicService {
}
