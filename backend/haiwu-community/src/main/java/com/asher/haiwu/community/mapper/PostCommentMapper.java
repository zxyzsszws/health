package com.asher.haiwu.community.mapper;

import com.asher.haiwu.community.entity.PostComment;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * POST_COMMENT 的数据访问接口。
 */
@Mapper
public interface PostCommentMapper extends BaseMapper<PostComment> {
}
