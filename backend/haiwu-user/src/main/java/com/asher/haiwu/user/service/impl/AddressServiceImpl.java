package com.asher.haiwu.user.service.impl;

import com.asher.haiwu.user.entity.Address;
import com.asher.haiwu.user.mapper.AddressMapper;
import com.asher.haiwu.user.service.AddressService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * ADDRESS 服务实现。事务边界只画在本模块的 appservice 层，见后端完整路线 §1。
 */
@Service
public class AddressServiceImpl extends ServiceImpl<AddressMapper, Address> implements AddressService {
}
