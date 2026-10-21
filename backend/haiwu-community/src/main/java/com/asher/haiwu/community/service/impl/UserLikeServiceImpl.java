package com.asher.haiwu.community.service.impl;

import com.asher.haiwu.community.entity.UserLike;
import com.asher.haiwu.community.mapper.UserLikeMapper;
import com.asher.haiwu.community.service.UserLikeService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * USER_LIKE 服务实现。事务边界只画在本模块的 appservice 层，见后端完整路线 §1。
 */
@Service
public class UserLikeServiceImpl extends ServiceImpl<UserLikeMapper, UserLike> implements UserLikeService {
}
