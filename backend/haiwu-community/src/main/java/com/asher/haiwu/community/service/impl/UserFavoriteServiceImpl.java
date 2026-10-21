package com.asher.haiwu.community.service.impl;

import com.asher.haiwu.community.entity.UserFavorite;
import com.asher.haiwu.community.mapper.UserFavoriteMapper;
import com.asher.haiwu.community.service.UserFavoriteService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * USER_FAVORITE 服务实现。事务边界只画在本模块的 appservice 层，见后端完整路线 §1。
 */
@Service
public class UserFavoriteServiceImpl extends ServiceImpl<UserFavoriteMapper, UserFavorite> implements UserFavoriteService {
}
