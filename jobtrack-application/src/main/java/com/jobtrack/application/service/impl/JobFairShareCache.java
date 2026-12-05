package com.jobtrack.application.service.impl;

import com.jobtrack.application.pojo.po.JobFairShare;
import com.jobtrack.common.util.JsonUtils;
import com.jobtrack.system.config.RedisSettings;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * 招聘会公开链接设置 Redis 缓存。
 *
 * <p>公开页只读访问不需要每次都回源数据库：有效期、公开方式、密码、评论开关
 * 与匿名评论开关整体序列化到 Redis，访客请求先读缓存做快速比对。
 * 缓存未命中时回源数据库并回写，TTL 兜底；创建者修改链接后立即清除。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JobFairShareCache {

    private static final Duration TTL = Duration.ofMinutes(10);

    private final ObjectProvider<RedissonClient> redissonProvider;
    private final RedisSettings redisSettings;

    private String key(String shareUuid) {
        String prefix = redisSettings.getKeyPrefix() == null || redisSettings.getKeyPrefix().isBlank()
                ? "" : redisSettings.getKeyPrefix();
        return prefix + "jobfair:share:v1:" + shareUuid;
    }

    /** 读取缓存；Redis 不可用、未命中或反序列化失败时返回 null。 */
    public Snapshot get(String shareUuid) {
        RedissonClient redisson = redissonProvider.getIfAvailable();
        if (redisson == null) {
            return null;
        }
        try {
            RBucket<String> bucket = redisson.getBucket(key(shareUuid), StringCodec.INSTANCE);
            String json = bucket.get();
            return json == null ? null : JsonUtils.fromJson(json, Snapshot.class);
        } catch (Exception exception) {
            log.warn("招聘会公开链接缓存读取失败，回源数据库: {}", exception.getMessage());
            return null;
        }
    }

    public void put(JobFairShare share) {
        RedissonClient redisson = redissonProvider.getIfAvailable();
        if (redisson == null) {
            return;
        }
        try {
            RBucket<String> bucket = redisson.getBucket(key(share.getShareUuid()), StringCodec.INSTANCE);
            bucket.set(JsonUtils.toJson(Snapshot.of(share)), TTL);
        } catch (Exception exception) {
            log.warn("招聘会公开链接缓存写入失败: {}", exception.getMessage());
        }
    }

    public void evict(String shareUuid) {
        RedissonClient redisson = redissonProvider.getIfAvailable();
        if (redisson == null) {
            return;
        }
        try {
            redisson.getBucket(key(shareUuid), StringCodec.INSTANCE).delete();
        } catch (RuntimeException ignored) {
            // TTL 到期后自然失效。
        }
    }

    /** Redis 中保存的公开链接快照，包含公开页门禁与评论设置。 */
    @Data
    public static class Snapshot {
        private String id;
        private String tenantId;
        private String jobFairId;
        private String shareUuid;
        private Boolean isPublic;
        private String password;
        private Boolean allowComment;
        private Boolean allowAnonymousComment;
        private Boolean enabled;
        private LocalDateTime startAt;
        private LocalDateTime endAt;

        public static Snapshot of(JobFairShare share) {
            Snapshot snapshot = new Snapshot();
            snapshot.setId(share.getId());
            snapshot.setTenantId(share.getTenantId());
            snapshot.setJobFairId(share.getJobFairId());
            snapshot.setShareUuid(share.getShareUuid());
            snapshot.setIsPublic(share.getIsPublic());
            snapshot.setPassword(share.getPassword());
            snapshot.setAllowComment(share.getAllowComment());
            snapshot.setAllowAnonymousComment(share.getAllowAnonymousComment());
            snapshot.setEnabled(share.getEnabled());
            snapshot.setStartAt(share.getStartAt());
            snapshot.setEndAt(share.getEndAt());
            return snapshot;
        }
    }
}
