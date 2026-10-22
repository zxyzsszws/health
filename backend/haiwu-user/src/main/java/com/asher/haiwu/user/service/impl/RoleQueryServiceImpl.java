package com.asher.haiwu.user.service.impl;

import com.asher.haiwu.user.entity.Role;
import com.asher.haiwu.user.entity.UserRole;
import com.asher.haiwu.user.mapper.RoleMapper;
import com.asher.haiwu.user.mapper.UserRoleMapper;
import com.asher.haiwu.user.service.RoleQueryService;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 角色查询走两次单表读（USER_ROLE → ROLE），不写 join：一个用户的角色是个位数，
 * 两次主键/唯一索引查询比维护一段 XML/注解 SQL 更便宜，也和「mapper 层零自定义 SQL」的现状一致。
 */
@Service
@RequiredArgsConstructor
public class RoleQueryServiceImpl implements RoleQueryService {

    private static final String DEFAULT_ROLE_CODE = "USER";
    private static final int ROLE_ENABLED = 1;

    private final UserRoleMapper userRoleMapper;
    private final RoleMapper roleMapper;

    @Override
    public List<String> roleCodesOf(Long userId) {
        List<UserRole> relations = userRoleMapper.selectList(
            Wrappers.<UserRole>lambdaQuery().eq(UserRole::getUserId, userId));
        if (relations.isEmpty()) {
            return List.of(DEFAULT_ROLE_CODE);
        }
        Set<Long> roleIds = new LinkedHashSet<>();
        relations.forEach(relation -> {
            if (relation.getRoleId() != null) {
                roleIds.add(relation.getRoleId());
            }
        });
        if (roleIds.isEmpty()) {
            return List.of(DEFAULT_ROLE_CODE);
        }
        List<Role> roles = roleMapper.selectList(Wrappers.<Role>lambdaQuery()
            .in(Role::getId, roleIds)
            .eq(Role::getStatus, ROLE_ENABLED)
            .orderByAsc(Role::getId));
        List<String> codes = new ArrayList<>(roles.size());
        roles.forEach(role -> codes.add(role.getRoleCode()));
        return codes.isEmpty() ? List.of(DEFAULT_ROLE_CODE) : codes;
    }

    @Override
    public void grantDefaultRole(Long userId) {
        Role role = roleMapper.selectOne(
            Wrappers.<Role>lambdaQuery().eq(Role::getRoleCode, DEFAULT_ROLE_CODE).last("limit 1"), false);
        if (role == null) {
            return;
        }
        boolean already = userRoleMapper.exists(Wrappers.<UserRole>lambdaQuery()
            .eq(UserRole::getUserId, userId)
            .eq(UserRole::getRoleId, role.getId()));
        if (already) {
            return;
        }
        UserRole relation = new UserRole();
        relation.setUserId(userId);
        relation.setRoleId(role.getId());
        userRoleMapper.insert(relation);
    }
}
