package org.example.todobackend.common.config;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

/**
 * 创建时间自动填充。
 *
 * <p>{@code updated_at} 故意不在 {@link #updateFill(MetaObject)} 中自动刷新：
 * 用户模块要求只有昵称或头像实际变化时才更新该字段，登录、查询等操作不得刷新。
 * 资料更新由 Service 显式写入 {@code updated_at}。</p>
 */
@Component
public class AuditMetaObjectHandler implements MetaObjectHandler {

    private final Clock clock;

    public AuditMetaObjectHandler(Clock clock) {
        this.clock = clock;
    }

    @Override
    public void insertFill(MetaObject metaObject) {
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)
                .truncatedTo(ChronoUnit.MILLIS);
        strictInsertFill(metaObject, "createdAt", LocalDateTime.class, now);
        strictInsertFill(metaObject, "updatedAt", LocalDateTime.class, now);
    }

    @Override
    public void updateFill(MetaObject metaObject) {
        // 用户模块的 updatedAt 由业务显式维护，禁止在这里无条件刷新。
    }
}
