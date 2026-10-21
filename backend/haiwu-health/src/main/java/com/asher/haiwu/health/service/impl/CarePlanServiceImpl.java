package com.asher.haiwu.health.service.impl;

import com.asher.haiwu.health.entity.CarePlan;
import com.asher.haiwu.health.mapper.CarePlanMapper;
import com.asher.haiwu.health.service.CarePlanService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * CARE_PLAN 服务实现。事务边界只画在本模块的 appservice 层，见后端完整路线 §1。
 */
@Service
public class CarePlanServiceImpl extends ServiceImpl<CarePlanMapper, CarePlan> implements CarePlanService {
}
