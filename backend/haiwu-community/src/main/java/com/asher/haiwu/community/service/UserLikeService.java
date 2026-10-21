package com.asher.haiwu.community.service;

import com.asher.haiwu.community.entity.UserLike;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * 点赞表（行数超 5000 万后可按 user_id 哈希分片，§1.5） 的用例入口，方法随 API接口文档.md 定稿补充。
 */
public interface UserLikeService extends IService<UserLike> {
}
