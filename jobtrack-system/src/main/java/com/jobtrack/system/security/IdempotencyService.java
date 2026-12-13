package com.jobtrack.system.security;

import com.jobtrack.system.config.RedisSettings;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 全局请求幂等存储。
 *
 * <p>键为前端生成的 X-Request-Id。启用 Redis 时通过 SET NX 在多实例间共享，
 * 未启用时退回本机 Map。请求失败（4xx/5xx）时主动释放，允许用户修改后重试。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IdempotencyService {

    private static final String PREFIX = "idem:";

    private final RedisSettings redisSettings;
    private final ObjectProvider<RedissonClient> redissonProvider;

    private final Map<String, Long> local = new ConcurrentHashMap<>();
    private volatile long redisRetryAt;

    /** 占位成功返回 true；已存在同一请求标识返回 false。 */
    public boolean reserve(String requestId, Duration ttl) {
        if (redisSettings.isEnabled() && System.currentTimeMillis() >= redisRetryAt) {
            try {
                RedissonClient client = redissonProvider.getIfAvailable();
                if (client != null) {
                    RBucket<String> bucket = client.getBucket(
                            redisSettings.getKeyPrefix() + PREFIX + requestId);
                    return bucket.trySet("1", ttl.toMillis(), java.util.concurrent.TimeUnit.MILLISECONDS);
                }
            } catch (Exception exception) {
                redisRetryAt = System.currentTimeMillis() + 30_000;
                log.warn("Redis 幂等存储不可用，退回本机存储: {}", exception.getMessage());
            }
        }
        long now = System.currentTimeMillis();
        long expiresAt = now + ttl.toMillis();
        boolean[] acquired = {false};
        local.compute(requestId, (key, existing) -> {
            if (existing != null && existing > now) {
                return existing;
            }
            acquired[0] = true;
            return expiresAt;
        });
        if (local.size() > 20_000) {
            local.entrySet().removeIf(entry -> entry.getValue() <= now);
        }
        return acquired[0];
    }

    public void release(String requestId) {
        if (requestId == null || requestId.isBlank()) {
            return;
        }
        local.remove(requestId);
        if (redisSettings.isEnabled()) {
            try {
                RedissonClient client = redissonProvider.getIfAvailable();
                if (client != null) {
                    client.getBucket(redisSettings.getKeyPrefix() + PREFIX + requestId).delete();
                }
            } catch (Exception exception) {
                log.debug("释放幂等标识失败: {}", exception.getMessage());
            }
        }
    }
}
