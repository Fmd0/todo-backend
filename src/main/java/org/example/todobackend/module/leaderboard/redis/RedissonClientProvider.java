package org.example.todobackend.module.leaderboard.redis;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.boot.autoconfigure.data.redis.RedisProperties;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;

/**
 * 懒加载 Redisson 客户端。
 *
 * <p>读接口不依赖 Redisson；只有在刷新任务真正需要分布式锁时才建立连接。
 * Redis 暂时不可用时返回失败，不阻止应用启动。</p>
 */
@Slf4j
@Component
public class RedissonClientProvider {

    private final RedisProperties properties;
    private volatile RedissonClient client;

    public RedissonClientProvider(RedisProperties properties) {
        this.properties = properties;
    }

    public RedissonClient get() {
        RedissonClient current = client;
        if (current != null) {
            return current;
        }
        synchronized (this) {
            if (client == null) {
                client = Redisson.create(config());
            }
            return client;
        }
    }

    @PreDestroy
    public void shutdown() {
        RedissonClient current = client;
        if (current != null) {
            current.shutdown();
        }
    }

    private Config config() {
        Config config = new Config();
        String password = StringUtils.hasText(properties.getPassword())
                ? properties.getPassword() : null;
        int timeout = timeoutMillis(properties.getTimeout());
        config.useSingleServer()
                .setAddress("redis://" + properties.getHost() + ":" + properties.getPort())
                .setDatabase(properties.getDatabase())
                .setPassword(password)
                .setTimeout(timeout)
                .setConnectTimeout(timeout)
                .setConnectionMinimumIdleSize(1)
                .setConnectionPoolSize(4);
        return config;
    }

    private int timeoutMillis(Duration timeout) {
        if (timeout == null) {
            return 2000;
        }
        long millis = timeout.toMillis();
        return millis <= 0 || millis > Integer.MAX_VALUE ? 2000 : (int) millis;
    }
}
