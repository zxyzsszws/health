package com.asher.haiwu.user.service.impl;

import com.asher.haiwu.user.entity.User;
import com.asher.haiwu.user.mapper.UserMapper;
import com.asher.haiwu.user.service.UserService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * USER 服务实现。事务边界只画在本模块的 appservice 层，见后端完整路线 §1。
 */
@Service
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements UserService {
}
