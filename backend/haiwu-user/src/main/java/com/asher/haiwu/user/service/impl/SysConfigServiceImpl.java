package com.asher.haiwu.user.service.impl;

import com.asher.haiwu.user.entity.SysConfig;
import com.asher.haiwu.user.mapper.SysConfigMapper;
import com.asher.haiwu.user.service.SysConfigService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * SYS_CONFIG 服务实现。事务边界只画在本模块的 appservice 层，见后端完整路线 §1。
 */
@Service
public class SysConfigServiceImpl extends ServiceImpl<SysConfigMapper, SysConfig> implements SysConfigService {
}
