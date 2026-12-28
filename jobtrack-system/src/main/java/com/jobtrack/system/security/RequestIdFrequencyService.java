package com.jobtrack.system.security;

import com.jobtrack.system.config.RedisSettings;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RAtomicLong;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 读 / 删请求的请求标识频次统计。
 *
 * <p>前端为每个读（GET）与删（DELETE）请求生成 {@code X-Request-Id}。
 * 同一请求标识在 10 分钟有效期内被重复使用会累加计数：
 * 使用 Redisson {@link RAtomicLong} 自增，首次写入时设置 10 分钟过期，
 * 达到 5 次（含）即判定为异常重复请求，由
 * {@link RequestIdFrequencyFilter} 直接返回 429「请求过于频繁」。</p>
 *
 * <p>Redis 未启用或临时不可用时退回本机固定窗口计数，保证限流不会因为
 * 基础设施故障而完全失效。请求标识为空时调用方不会进入本服务。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RequestIdFrequencyService {

    /** 同一请求标识允许的最大请求次数（第 5 次开始拒绝）。 */
    public static final long MAX_REQUESTS = 5;

    /** 请求标识计数在 Redis 中的有效期。 */
    public static final Duration TTL = Duration.ofMinutes(10);

    private static final String PREFIX = "req:freq:";

    private final RedisSettings redisSettings;
    private final ObjectProvider<RedissonClient> redissonProvider;

    /** 本机兜底：requestId -> 窗口内计数（含过期时间）。 */
    private final Map<String, LocalCounter> local = new ConcurrentHashMap<>();
    private volatile long redisRetryAt;

    /**
     * 记录一次请求并返回累计次数（含本次）。
     *
     * @param requestId 请求头 X-Request-Id，调用方保证非空
     */
    public long increment(String requestId) {
        String key = redisSettings.getKeyPrefix() + PREFIX + requestId;
        if (redisSettings.isEnabled() && System.currentTimeMillis() >= redisRetryAt) {
            try {
                RedissonClient client = redissonProvider.getIfAvailable();
                if (client != null) {
                    RAtomicLong counter = client.getAtomicLong(key);
                    long value = counter.incrementAndGet();
                    if (value == 1) {
                        // 首次写入时设置 10 分钟有效期；后续自增保持同一窗口。
                        counter.expire(TTL);
                    }
                    return value;
                }
            } catch (Exception exception) {
                // Redis 抖动时进入 30 秒冷却，避免每个请求都等待超时。
                redisRetryAt = System.currentTimeMillis() + 30_000;
                log.warn("Redis 请求频次统计不可用，退回本机计数: {}", exception.getMessage());
            }
        }
        return localIncrement(requestId);
    }

    private long localIncrement(String requestId) {
        long now = System.currentTimeMillis();
        long expiresAt = now + TTL.toMillis();
        long[] value = {0};
        local.compute(requestId, (id, counter) -> {
            if (counter == null || counter.expiresAt() <= now) {
                value[0] = 1;
                return new LocalCounter(1, expiresAt);
            }
            value[0] = counter.count() + 1;
            return new LocalCounter(value[0], counter.expiresAt());
        });
        if (local.size() > 20_000) {
            local.entrySet().removeIf(entry -> entry.getValue().expiresAt() <= now);
        }
        return value[0];
    }

    private record LocalCounter(long count, long expiresAt) {
    }
}
