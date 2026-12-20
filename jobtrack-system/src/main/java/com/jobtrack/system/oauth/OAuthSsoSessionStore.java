package com.jobtrack.system.oauth;

import com.jobtrack.common.util.JsonUtils;
import com.jobtrack.system.config.RedisSettings;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * OAuth 2.1 单点登录会话的 Redis 存储。
 *
 * <p>键格式：{@code <redis.key-prefix>oauth2:sso:<oauthSessionId>}，
 * 值为包含 sid、JWT ID（jti）、用户与过期时间的 JSON，TTL 与访问令牌有效期完全一致。</p>
 *
 * <p>启用 Redis 时，令牌校验必须以 Redis 为准：键不存在即视为令牌已失效（已退出/被撤销/过期），
 * Redis 不可用时返回 UNAVAILABLE，由调用方返回 503 而不是误判为未登录。
 * 仅在 redis.enabled=false 的本地单机模式下退回进程内存储。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OAuthSsoSessionStore {

    private static final long REDIS_RETRY_BASE_MS = 5_000;
    private static final long REDIS_RETRY_MAX_MS = 60_000;

    private final RedisSettings redisSettings;
    private final ObjectProvider<RedissonClient> redissonProvider;

    private final Map<String, MemoryEntry> memory = new ConcurrentHashMap<>();
    private final AtomicLong redisFailures = new AtomicLong();
    private volatile RedissonClient redisson;
    private volatile boolean redisEnabled;
    private volatile long redisRetryAt;

    @PostConstruct
    void init() {
        if (redisSettings.isEnabled()) {
            try {
                redisson = redissonProvider.getIfAvailable();
            } catch (Exception exception) {
                log.warn("Redisson 初始化失败，OAuth 会话无法写入 Redis: {}", exception.getMessage());
                redisson = null;
            }
        }
        redisEnabled = redisson != null;
        log.info("OAuth 2.1 单点登录会话存储: {}", redisEnabled ? "Redis" : "进程内");
    }

    /**
     * 写入 OAuth 会话记录。启用 Redis 时写入失败会返回 false，令牌签发将被拒绝，
     * 避免出现 Redis 中查不到却已下发的令牌。
     */
    public boolean store(String oauthSessionId, OAuthRedisRecord record, Duration ttl) {
        if (record == null || oauthSessionId == null || oauthSessionId.isBlank()) {
            return false;
        }
        if (!redisEnabled) {
            memory.put(oauthSessionId, new MemoryEntry(record, Instant.ofEpochMilli(record.getExpiresAt())));
            return true;
        }
        if (!useRedis()) {
            return false;
        }
        try {
            RBucket<String> bucket = redisson.getBucket(key(oauthSessionId), StringCodec.INSTANCE);
            bucket.set(JsonUtils.toJson(record), ttl);
            recordRedisSuccess();
            return true;
        } catch (Exception exception) {
            recordRedisFailure(exception);
            return false;
        }
    }

    /**
     * 校验 OAuth 会话是否存在且与令牌绑定信息一致。
     * 不刷新 TTL，保证 Redis 失效时间与令牌过期时间一致。
     */
    public Validation validate(String oauthSessionId, String sessionId, String tokenId, long nowMillis) {
        if (oauthSessionId == null || oauthSessionId.isBlank()) {
            return Validation.INVALID;
        }
        OAuthRedisRecord record;
        if (!redisEnabled) {
            MemoryEntry entry = memory.get(oauthSessionId);
            if (entry == null) {
                return Validation.INVALID;
            }
            if (entry.expiresAt.isBefore(Instant.now())) {
                memory.remove(oauthSessionId);
                return Validation.INVALID;
            }
            record = entry.record;
        } else {
            if (!useRedis()) {
                return Validation.UNAVAILABLE;
            }
            try {
                String value = redisson.<String>getBucket(key(oauthSessionId), StringCodec.INSTANCE).get();
                recordRedisSuccess();
                if (value == null || value.isBlank()) {
                    return Validation.INVALID;
                }
                try {
                    record = JsonUtils.fromJson(value, OAuthRedisRecord.class);
                } catch (IllegalArgumentException exception) {
                    redisson.getBucket(key(oauthSessionId), StringCodec.INSTANCE).delete();
                    return Validation.INVALID;
                }
            } catch (Exception exception) {
                recordRedisFailure(exception);
                return Validation.UNAVAILABLE;
            }
        }
        if (record == null || record.getExpiresAt() <= nowMillis) {
            return Validation.INVALID;
        }
        if (!equalsSafe(sessionId, record.getSid()) || !equalsSafe(tokenId, record.getTokenId())) {
            return Validation.INVALID;
        }
        return Validation.VALID;
    }

    /** OAuth 会话键当前是否仍存在于存储中（用于单点登录管理列表展示状态）。 */
    public boolean exists(String oauthSessionId) {
        if (oauthSessionId == null || oauthSessionId.isBlank()) {
            return false;
        }
        if (!redisEnabled) {
            MemoryEntry entry = memory.get(oauthSessionId);
            if (entry == null) {
                return false;
            }
            if (entry.expiresAt.isBefore(Instant.now())) {
                memory.remove(oauthSessionId);
                return false;
            }
            return true;
        }
        if (!useRedis()) {
            return false;
        }
        try {
            boolean exists = redisson.getBucket(key(oauthSessionId), StringCodec.INSTANCE).isExists();
            recordRedisSuccess();
            return exists;
        } catch (Exception exception) {
            recordRedisFailure(exception);
            return false;
        }
    }

    public void delete(String oauthSessionId) {
        if (oauthSessionId == null || oauthSessionId.isBlank()) {
            return;
        }
        memory.remove(oauthSessionId);
        if (!useRedis()) {
            return;
        }
        try {
            redisson.getBucket(key(oauthSessionId), StringCodec.INSTANCE).delete();
            recordRedisSuccess();
        } catch (Exception exception) {
            recordRedisFailure(exception);
        }
    }

    private String key(String oauthSessionId) {
        return redisSettings.getKeyPrefix() + "oauth2:sso:" + oauthSessionId;
    }

    private boolean useRedis() {
        return redisEnabled && redisson != null && System.currentTimeMillis() >= redisRetryAt;
    }

    private void recordRedisFailure(Exception exception) {
        long failures = redisFailures.incrementAndGet();
        long delay = Math.min(REDIS_RETRY_MAX_MS,
                REDIS_RETRY_BASE_MS << Math.min(failures - 1, 4));
        redisRetryAt = System.currentTimeMillis() + delay;
        log.warn("OAuth 会话 Redis 访问失败，{} ms 后重试: {}", delay, exception.getMessage());
    }

    private void recordRedisSuccess() {
        redisRetryAt = 0;
        if (redisFailures.getAndSet(0) > 0) {
            log.info("OAuth 会话 Redis 已恢复");
        }
    }

    private static boolean equalsSafe(String left, String right) {
        return left != null && left.equals(right);
    }

    public enum Validation {
        VALID,
        INVALID,
        UNAVAILABLE
    }

    public static class OAuthRedisRecord {
        private String sid;
        private String tokenId;
        private String userId;
        private String clientId;
        private long expiresAt;

        public OAuthRedisRecord() {
        }

        public OAuthRedisRecord(String sid, String tokenId, String userId,
                                String clientId, long expiresAt) {
            this.sid = sid;
            this.tokenId = tokenId;
            this.userId = userId;
            this.clientId = clientId;
            this.expiresAt = expiresAt;
        }

        public String getSid() {
            return sid;
        }

        public void setSid(String sid) {
            this.sid = sid;
        }

        public String getTokenId() {
            return tokenId;
        }

        public void setTokenId(String tokenId) {
            this.tokenId = tokenId;
        }

        public String getUserId() {
            return userId;
        }

        public void setUserId(String userId) {
            this.userId = userId;
        }

        public String getClientId() {
            return clientId;
        }

        public void setClientId(String clientId) {
            this.clientId = clientId;
        }

        public long getExpiresAt() {
            return expiresAt;
        }

        public void setExpiresAt(long expiresAt) {
            this.expiresAt = expiresAt;
        }
    }

    private record MemoryEntry(OAuthRedisRecord record, Instant expiresAt) {
    }
}
