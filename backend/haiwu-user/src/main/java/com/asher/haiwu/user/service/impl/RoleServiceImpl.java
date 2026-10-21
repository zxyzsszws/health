package com.asher.haiwu.user.service.impl;

import com.asher.haiwu.user.entity.Role;
import com.asher.haiwu.user.mapper.RoleMapper;
import com.asher.haiwu.user.service.RoleService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * ROLE 服务实现。事务边界只画在本模块的 appservice 层，见后端完整路线 §1。
 */
@Service
public class RoleServiceImpl extends ServiceImpl<RoleMapper, Role> implements RoleService {
}
