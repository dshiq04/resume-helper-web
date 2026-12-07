package com.jobtrack.application.service.impl;

import com.jobtrack.system.config.RedisSettings;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RSet;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Locale;

/**
 * 招聘会评论点赞 / 点踩的 Redis 明细。
 *
 * <p>每个评论按 like / dislike 各存一个 Set，Set 中的成员是操作者键
 * （登录用户 user:{id}，匿名访客 visitor:{visitorId}）。
 * 公开页读取时用 Set 大小快速得到计数，并判断当前访客是否已点赞 / 点踩。
 * Redis 不可用时返回 null，由业务层回退数据库中的权威计数。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JobFairReactionStore {

    public static final String LIKE = "like";
    public static final String DISLIKE = "dislike";

    private static final Duration TTL = Duration.ofDays(90);

    private final ObjectProvider<RedissonClient> redissonProvider;
    private final RedisSettings redisSettings;

    private String key(String commentId, String reaction) {
        String prefix = redisSettings.getKeyPrefix() == null || redisSettings.getKeyPrefix().isBlank()
                ? "" : redisSettings.getKeyPrefix();
        return prefix + "jobfair:comment:" + reaction + ":" + commentId;
    }

    /** Redis 是否可用；不可用时回退数据库计数。 */
    public boolean available() {
        return redissonProvider.getIfAvailable() != null;
    }

    /** 当前操作者对评论的反应：like / dislike / null；Redis 不可用时返回 null。 */
    public String reactionOf(String commentId, String actorKey) {
        if (actorKey == null) {
            return null;
        }
        RedissonClient redisson = redissonProvider.getIfAvailable();
        if (redisson == null) {
            return null;
        }
        try {
            if (set(redisson, commentId, LIKE).contains(actorKey)) {
                return LIKE;
            }
            if (set(redisson, commentId, DISLIKE).contains(actorKey)) {
                return DISLIKE;
            }
            return null;
        } catch (RuntimeException exception) {
            log.warn("招聘会评论反应读取失败: {}", exception.getMessage());
            return null;
        }
    }

    /** 评论某方向的计数；Redis 不可用时返回 null，由调用方使用数据库计数。 */
    public Long count(String commentId, String reaction) {
        RedissonClient redisson = redissonProvider.getIfAvailable();
        if (redisson == null) {
            return null;
        }
        try {
            return (long) set(redisson, commentId, reaction).size();
        } catch (RuntimeException exception) {
            log.warn("招聘会评论反应计数失败: {}", exception.getMessage());
            return null;
        }
    }

    /** 增加反应；返回是否实际发生了新增（便于业务层同步数据库计数）。 */
    public boolean add(String commentId, String actorKey, String reaction) {
        RedissonClient redisson = redissonProvider.getIfAvailable();
        if (redisson == null || actorKey == null) {
            return false;
        }
        try {
            RSet<String> target = set(redisson, commentId, reaction);
            boolean added = target.add(actorKey);
            if (added) {
                target.expire(TTL);
            }
            return added;
        } catch (RuntimeException exception) {
            log.warn("招聘会评论反应写入失败: {}", exception.getMessage());
            return false;
        }
    }

    /** 取消反应；返回是否实际发生删除。 */
    public boolean remove(String commentId, String actorKey, String reaction) {
        RedissonClient redisson = redissonProvider.getIfAvailable();
        if (redisson == null || actorKey == null) {
            return false;
        }
        try {
            return set(redisson, commentId, reaction).remove(actorKey);
        } catch (RuntimeException exception) {
            log.warn("招聘会评论反应删除失败: {}", exception.getMessage());
            return false;
        }
    }

    private RSet<String> set(RedissonClient redisson, String commentId, String reaction) {
        String normalized = DISLIKE.equalsIgnoreCase(reaction) ? DISLIKE : LIKE;
        return redisson.getSet(key(commentId, normalized), StringCodec.INSTANCE);
    }

    public static String normalizeReaction(String reaction) {
        if (reaction == null) {
            return null;
        }
        String value = reaction.trim().toLowerCase(Locale.ROOT);
        return LIKE.equals(value) || DISLIKE.equals(value) ? value : null;
    }
}
