package com.jobtrack.application.service.impl;

import com.jobtrack.system.config.RedisSettings;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 分享链接门禁状态的 Redis 缓存。
 *
 * <p>前端访问 /resume-detail/{uuid} 时，后端先查 Redis 里缓存的链接状态
 * （存在与否、是否在有效期、是否启用），命中非 ok 状态直接拒绝；
 * 状态为 ok（或缓存未命中时回源数据库评估）后再读取投递，
 * 未公开链接还会在请求中校验访问密码（密码不进入缓存）。</p>
 *
 * <p>状态值：ok / missing / disabled（未启用）/ not_started / expired。
 * 缓存带 TTL 兜底，创建者修改或关闭链接时立即清除，避免旧状态滞后。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ShareLinkStateCache {

    public static final String STATE_OK = "ok";
    public static final String STATE_MISSING = "missing";
    public static final String STATE_DISABLED = "disabled";
    public static final String STATE_NOT_STARTED = "not_started";
    public static final String STATE_EXPIRED = "expired";

    private static final Duration STATE_TTL = Duration.ofMinutes(5);

    private final ObjectProvider<RedissonClient> redissonProvider;
    private final RedisSettings redisSettings;

    private String key(String shareUuid) {
        String prefix = redisSettings.getKeyPrefix() == null || redisSettings.getKeyPrefix().isBlank()
                ? "" : redisSettings.getKeyPrefix();
        // v2：未公开链接不再作为 disabled 缓存，旧键前缀升级避免沿用历史状态。
        return prefix + "share:link:state:v2:" + shareUuid;
    }

    /** 读取缓存的门禁状态；Redis 不可用或未缓存时返回 null（回源数据库）。 */
    public String get(String shareUuid) {
        RedissonClient redisson = redissonProvider.getIfAvailable();
        if (redisson == null) {
            return null;
        }
        try {
            RBucket<String> bucket = redisson.getBucket(key(shareUuid), StringCodec.INSTANCE);
            return bucket.get();
        } catch (RuntimeException exception) {
            log.warn("分享链接状态缓存读取失败，回源数据库: {}", exception.getMessage());
            return null;
        }
    }

    /** 写入门禁状态（带 TTL 兜底，最迟 TTL 后重新评估）。 */
    public void put(String shareUuid, String state) {
        RedissonClient redisson = redissonProvider.getIfAvailable();
        if (redisson == null) {
            return;
        }
        try {
            RBucket<String> bucket = redisson.getBucket(key(shareUuid), StringCodec.INSTANCE);
            bucket.set(state, STATE_TTL);
        } catch (RuntimeException exception) {
            log.warn("分享链接状态缓存写入失败: {}", exception.getMessage());
        }
    }

    /** 链接被修改 / 关闭 / 重新启用后立即失效，下一次访问重新评估。 */
    public void evict(String shareUuid) {
        RedissonClient redisson = redissonProvider.getIfAvailable();
        if (redisson == null) {
            return;
        }
        try {
            redisson.getBucket(key(shareUuid), StringCodec.INSTANCE).delete();
        } catch (RuntimeException ignored) {
            // TTL 到期后自然失效，无需特殊处理。
        }
    }
}
