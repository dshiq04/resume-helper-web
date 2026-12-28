package com.jobtrack.system.security;

import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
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
 * 登录失败锁定服务。
 *
 * <p>同一用户名在 15 分钟内连续密码错误达到 5 次后临时锁定，登录直接返回 423；
 * 登录成功后清零计数。启用 Redis 时通过 Redisson {@link RAtomicLong} 在
 * 多实例间共享失败次数，Redis 不可用时退回本机计数。IP 维度由
 * {@link RateLimitFilter} 统一限流（验证码关闭时也生效）。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LoginAttemptService {

    public static final int MAX_FAILURES = 5;
    public static final Duration LOCK_DURATION = Duration.ofMinutes(15);
    private static final String PREFIX = "login:fail:";

    private final RedisSettings redisSettings;
    private final ObjectProvider<RedissonClient> redissonProvider;

    private final Map<String, LocalCounter> local = new ConcurrentHashMap<>();
    private volatile long redisRetryAt;

    /** 若当前用户名已被锁定，抛出 423 业务异常。 */
    public void checkNotLocked(String username) {
        long failures = failures(username);
        if (failures >= MAX_FAILURES) {
            throw new BusinessException(423, ErrorCodes.LOGIN_LOCKED,
                    "登录失败次数过多，请稍后再试");
        }
    }

    /** 记录一次密码错误。 */
    public void recordFailure(String username) {
        String key = key(username);
        if (redisSettings.isEnabled() && System.currentTimeMillis() >= redisRetryAt) {
            try {
                RedissonClient client = redissonProvider.getIfAvailable();
                if (client != null) {
                    RAtomicLong counter = client.getAtomicLong(key);
                    long value = counter.incrementAndGet();
                    if (value == 1) {
                        counter.expire(LOCK_DURATION);
                    }
                    return;
                }
            } catch (Exception exception) {
                redisRetryAt = System.currentTimeMillis() + 30_000;
                log.warn("Redis 登录失败计数不可用，退回本机计数: {}", exception.getMessage());
            }
        }
        long now = System.currentTimeMillis();
        local.compute(username, (id, counter) -> {
            if (counter == null || counter.expiresAt() <= now) {
                return new LocalCounter(1, now + LOCK_DURATION.toMillis());
            }
            return new LocalCounter(counter.count() + 1, counter.expiresAt());
        });
        if (local.size() > 20_000) {
            local.entrySet().removeIf(entry -> entry.getValue().expiresAt() <= now);
        }
    }

    /** 登录成功后清零失败计数。 */
    public void reset(String username) {
        local.remove(key(username));
        local.remove(username);
        if (redisSettings.isEnabled()) {
            try {
                RedissonClient client = redissonProvider.getIfAvailable();
                if (client != null) {
                    client.getAtomicLong(key(username)).delete();
                }
            } catch (Exception exception) {
                log.debug("清理登录失败计数失败: {}", exception.getMessage());
            }
        }
    }

    private long failures(String username) {
        String key = key(username);
        if (redisSettings.isEnabled() && System.currentTimeMillis() >= redisRetryAt) {
            try {
                RedissonClient client = redissonProvider.getIfAvailable();
                if (client != null) {
                    RAtomicLong counter = client.getAtomicLong(key);
                    return counter.isExists() ? counter.get() : localFailures(username);
                }
            } catch (Exception exception) {
                redisRetryAt = System.currentTimeMillis() + 30_000;
                log.warn("Redis 登录失败计数不可用，退回本机计数: {}", exception.getMessage());
            }
        }
        return localFailures(username);
    }

    private long localFailures(String username) {
        LocalCounter counter = local.get(username);
        if (counter == null || counter.expiresAt() <= System.currentTimeMillis()) {
            return 0;
        }
        return counter.count();
    }

    private String key(String username) {
        String prefix = redisSettings.getKeyPrefix() == null ? "" : redisSettings.getKeyPrefix();
        return prefix + PREFIX + username;
    }

    private record LocalCounter(long count, long expiresAt) {
    }
}
