package org.example.todobackend.common.config;

import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.redis.spring.RedisLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 定时任务基础设施：开启调度并启用 ShedLock 分布式互斥。
 *
 * <p>锁存放在 Redis，键格式为 {@code shedlock:<environment>:<lockName>}。ShedLock 只保证同名任务
 * 在多实例间同一时刻只执行一次；任务内部的业务 Redis 锁、数据库条件更新仍负责幂等与并发保护。</p>
 */
@Configuration
@EnableScheduling
@EnableSchedulerLock(defaultLockAtMostFor = "PT10M")
public class ScheduleLockConfig {

    @Bean
    public LockProvider lockProvider(StringRedisTemplate redisTemplate,
                                     @Value("${app.scheduling.lock.environment}") String environment) {
        return new RedisLockProvider.Builder(redisTemplate)
                .environment(environment)
                .keyPrefix("shedlock")
                .build();
    }
}
