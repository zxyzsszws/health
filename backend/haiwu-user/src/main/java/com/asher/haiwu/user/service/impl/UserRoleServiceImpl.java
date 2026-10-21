package com.asher.haiwu.user.service.impl;

import com.asher.haiwu.user.entity.UserRole;
import com.asher.haiwu.user.mapper.UserRoleMapper;
import com.asher.haiwu.user.service.UserRoleService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * USER_ROLE 服务实现。事务边界只画在本模块的 appservice 层，见后端完整路线 §1。
 */
@Service
public class UserRoleServiceImpl extends ServiceImpl<UserRoleMapper, UserRole> implements UserRoleService {
}
