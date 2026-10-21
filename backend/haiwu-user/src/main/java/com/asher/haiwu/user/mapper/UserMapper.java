package com.asher.haiwu.user.mapper;

import com.asher.haiwu.user.entity.User;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * USER 的数据访问接口。
 */
@Mapper
public interface UserMapper extends BaseMapper<User> {
}
