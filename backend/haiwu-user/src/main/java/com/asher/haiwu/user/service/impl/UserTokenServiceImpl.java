package com.asher.haiwu.user.service.impl;

import com.asher.haiwu.user.entity.UserToken;
import com.asher.haiwu.user.mapper.UserTokenMapper;
import com.asher.haiwu.user.service.UserTokenService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * USER_TOKEN 服务实现。事务边界只画在本模块的 appservice 层，见后端完整路线 §1。
 */
@Service
public class UserTokenServiceImpl extends ServiceImpl<UserTokenMapper, UserToken> implements UserTokenService {
}
