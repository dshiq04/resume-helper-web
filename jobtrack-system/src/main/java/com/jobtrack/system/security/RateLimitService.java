package com.jobtrack.system.security;

import com.jobtrack.system.config.RedisSettings;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RRateLimiter;
import org.redisson.api.RateIntervalUnit;
import org.redisson.api.RateType;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 分布式接口限流。
 *
 * <p>启用 Redis 时使用 Redisson {@link RRateLimiter}（多实例共享计数）；
 * Redis 未启用或临时不可用时自动退回本机滑动窗口，保证限流不会因为基础设施
 * 故障而完全失效。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RateLimitService {

    private final RedisSettings redisSettings;
    private final ObjectProvider<RedissonClient> redissonProvider;

    private final Map<String, Deque<Long>> localWindows = new ConcurrentHashMap<>();
    private volatile long redisRetryAt;

    /**
     * 尝试获取一次配额。
     *
     * @param key    限流维度（通常是 policy + IP）
     * @param limit  窗口内允许次数
     * @param window 窗口长度
     */
    public boolean tryAcquire(String key, int limit, Duration window) {
        if (redisSettings.isEnabled() && System.currentTimeMillis() >= redisRetryAt) {
            try {
                RedissonClient client = redissonProvider.getIfAvailable();
                if (client != null) {
                    RRateLimiter limiter = client.getRateLimiter(
                            redisSettings.getKeyPrefix() + "rate:" + key);
                    // 首次创建时写入速率；已存在时保留原配置，保证多实例一致。
                    if (!limiter.isExists()) {
                        limiter.trySetRate(RateType.OVERALL, limit, window.toMillis(),
                                RateIntervalUnit.MILLISECONDS);
                        limiter.expire(window.multipliedBy(2));
                    }
                    return limiter.tryAcquire(1);
                }
            } catch (Exception exception) {
                // Redis 抖动时进入 30 秒冷却，避免每个请求都等待超时。
                redisRetryAt = System.currentTimeMillis() + 30_000;
                log.warn("Redis 限流不可用，退回本机限流: {}", exception.getMessage());
            }
        }
        return localAcquire(key, limit, window);
    }

    private boolean localAcquire(String key, int limit, Duration window) {
        long now = System.currentTimeMillis();
        long windowMs = window.toMillis();
        Deque<Long> bucket = localWindows.computeIfAbsent(key, ignored -> new ArrayDeque<>());
        synchronized (bucket) {
            while (!bucket.isEmpty() && now - bucket.peekFirst() >= windowMs) {
                bucket.pollFirst();
            }
            if (bucket.size() >= limit) {
                return false;
            }
            bucket.addLast(now);
        }
        if (localWindows.size() > 20_000) {
            localWindows.entrySet().removeIf(entry -> entry.getValue().isEmpty());
        }
        return true;
    }
}
