package com.asher.haiwu.common.mybatis;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import java.time.LocalDateTime;
import org.apache.ibatis.reflection.MetaObject;

/**
 * 填充 created_at / updated_at，避免各服务重复写审计字段赋值。
 */
public class AuditMetaObjectHandler implements MetaObjectHandler {

    @Override
    public void insertFill(MetaObject metaObject) {
        LocalDateTime now = LocalDateTime.now();
        strictInsertFill(metaObject, "createdAt", LocalDateTime.class, now);
        strictInsertFill(metaObject, "updatedAt", LocalDateTime.class, now);
        strictInsertFill(metaObject, "addedAt", LocalDateTime.class, now);
    }

    /**
     * 注意：更新走 {@code setSql("updated_at = NOW()")} 等显式赋值时，本方法不会被触发
     * （{@code update(null, wrapper)} 没有实体）。DB 的 {@code ON UPDATE CURRENT_TIMESTAMP}
     * 与各服务里显式赋 {@code LocalDateTime.now()} 共同覆盖那类写法。
     */
    @Override
    public void updateFill(MetaObject metaObject) {
        strictUpdateFill(metaObject, "updatedAt", LocalDateTime.class, LocalDateTime.now());
    }
}
