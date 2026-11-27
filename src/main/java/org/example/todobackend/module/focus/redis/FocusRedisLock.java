package org.example.todobackend.module.focus.redis;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

/**
 * 专注超时扫描的 Redis 分布式锁。
 *
 * <p>锁只限制同时扫描的实例数量；数据库条件更新仍独立保证幂等。</p>
 */
@Slf4j
@Component
public class FocusRedisLock {

    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    private final StringRedisTemplate redisTemplate;

    public FocusRedisLock(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * 尝试获取固定锁；Redis 不可用时返回 false，扫描跳过本轮。
     */
    public boolean tryLock(String key, String owner, Duration ttl) {
        try {
            return Boolean.TRUE.equals(redisTemplate.opsForValue().setIfAbsent(key, owner, ttl));
        } catch (RuntimeException exception) {
            log.warn("focus timeout scan lock unavailable, key={}", key);
            return false;
        }
    }

    /**
     * 只释放自己持有的锁。
     */
    public void unlock(String key, String owner) {
        try {
            redisTemplate.execute(UNLOCK_SCRIPT, List.of(key), owner);
        } catch (RuntimeException exception) {
            log.warn("focus timeout scan unlock failed, key={}", key);
        }
    }
}
