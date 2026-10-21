package com.asher.haiwu.user.service.impl;

import com.asher.haiwu.user.entity.Region;
import com.asher.haiwu.user.mapper.RegionMapper;
import com.asher.haiwu.user.service.RegionService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * REGION 服务实现。事务边界只画在本模块的 appservice 层，见后端完整路线 §1。
 */
@Service
public class RegionServiceImpl extends ServiceImpl<RegionMapper, Region> implements RegionService {
}
