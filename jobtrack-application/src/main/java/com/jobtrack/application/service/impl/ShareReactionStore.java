package com.jobtrack.application.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.jobtrack.application.mapper.ShareReactionMapper;
import com.jobtrack.application.pojo.po.ShareReaction;
import com.jobtrack.common.context.TenantContext;
import com.jobtrack.system.config.RedisSettings;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RSet;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 分享链接 / 评论的赞踩存储。
 *
 * <p>日常点赞/踩记在 Redis 集合（成员为操作者唯一键，天然去重，可切换
 * like/dislike），展示时的总数为「MySQL 明细行 + Redis 尚未合并的成员」；
 * 每月定时任务把 Redis 成员合并进 share_reaction 表并刷新总数列。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ShareReactionStore {

    public static final String TARGET_LINK = "link";
    public static final String TARGET_COMMENT = "comment";
    public static final String REACTION_LIKE = "like";
    public static final String REACTION_DISLIKE = "dislike";

    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM");

    private final ShareReactionMapper reactionMapper;
    private final ObjectProvider<RedissonClient> redissonProvider;
    private final RedisSettings redisSettings;

    /** 反应集合的 Redis key：{prefix}share:reaction:{target}:{id}:{reaction}。 */
    private String key(String targetType, Long targetId, String reaction) {
        String prefix = redisSettings.getKeyPrefix() == null || redisSettings.getKeyPrefix().isBlank()
                ? "" : redisSettings.getKeyPrefix();
        return prefix + "share:reaction:" + targetType + ":" + targetId + ":" + reaction;
    }

    private RSet<String> set(String targetType, Long targetId, String reaction) {
        RedissonClient redisson = redissonProvider.getIfAvailable();
        if (redisson == null) {
            return null;
        }
        try {
            return redisson.getSet(key(targetType, targetId, reaction), StringCodec.INSTANCE);
        } catch (RuntimeException exception) {
            log.warn("Redis 集合不可用，赞踩回退数据库: {}", exception.getMessage());
            return null;
        }
    }

    /**
     * 增加赞/踩：按目标序号 + 操作者唯一键写入（同一操作者同一目标
     * 只保留一个方向，新增时自动撤回另一方向的记录）。
     *
     * <p>总数是「MySQL 明细行 + Redis 尚未合并成员」的合并视图，因此
     * 新增前必须清掉数据库中可能残留的旧明细（来自历史月度合并），
     * 否则旧方向会在总数里重复计算。Redis 可用时记录进集合，月度任务
     * 统一合并；不可用时直接落库。</p>
     */
    public void add(String targetType, Long targetId, String reaction,
                    String actorKey, Long actorUserId) {
        RSet<String> target = set(targetType, targetId, reaction);
        RSet<String> opposite = set(targetType, targetId, other(reaction));
        if (target != null) {
            try {
                clearDatabaseRow(targetType, targetId, actorKey);
                target.add(actorKey);
                if (opposite != null) {
                    opposite.remove(actorKey);
                }
                return;
            } catch (RuntimeException exception) {
                log.warn("Redis 赞踩写入失败，回退数据库: {}", exception.getMessage());
            }
        }
        addInDatabase(targetType, targetId, reaction, actorKey, actorUserId);
    }

    /**
     * 减少赞/踩（取消）：同时清理 Redis 集合成员与已落库明细；
     * 明细方向与本次不一致时不处理（例如明细是赞、本次取消踩）。
     */
    public void remove(String targetType, Long targetId, String reaction, String actorKey) {
        RSet<String> target = set(targetType, targetId, reaction);
        if (target != null) {
            try {
                target.remove(actorKey);
            } catch (RuntimeException exception) {
                log.warn("Redis 赞踩清理失败: {}", exception.getMessage());
            }
        }
        removeInDatabase(targetType, targetId, reaction, actorKey);
    }

    /** 操作者对目标当前的反应方向：like / dislike / null（未反应）。 */
    public String reactionOf(String targetType, Long targetId, String actorKey) {
        RSet<String> likeSet = set(targetType, targetId, REACTION_LIKE);
        if (likeSet != null) {
            try {
                if (likeSet.contains(actorKey)) {
                    return REACTION_LIKE;
                }
                RSet<String> dislikeSet = set(targetType, targetId, REACTION_DISLIKE);
                if (dislikeSet != null && dislikeSet.contains(actorKey)) {
                    return REACTION_DISLIKE;
                }
            } catch (RuntimeException ignored) {
                // Redis 不可用时回退数据库明细。
            }
        }
        ShareReaction row = selectRow(targetType, targetId, actorKey);
        return row == null ? null : row.getReaction();
    }

    /** 清空目标（链接或评论）在 Redis 中的赞踩集合，删除分享链接时调用。 */
    public void purge(String targetType, Long targetId) {
        for (String reaction : List.of(REACTION_LIKE, REACTION_DISLIKE)) {
            RSet<String> members = set(targetType, targetId, reaction);
            if (members != null) {
                try {
                    members.delete();
                } catch (RuntimeException exception) {
                    log.warn("Redis 赞踩集合清理失败: {} {}", members.getName(), exception.getMessage());
                }
            }
        }
    }

    private static String other(String reaction) {
        return REACTION_LIKE.equals(reaction) ? REACTION_DISLIKE : REACTION_LIKE;
    }

    private ShareReaction selectRow(String targetType, Long targetId, String actorKey) {
        return reactionMapper.selectOne(Wrappers.<ShareReaction>lambdaQuery()
                .eq(ShareReaction::getTargetType, targetType)
                .eq(ShareReaction::getTargetId, targetId)
                .eq(ShareReaction::getActorKey, actorKey));
    }

    /** 删除该操作者在该目标上的全部落库明细（不分方向）。 */
    private void clearDatabaseRow(String targetType, Long targetId, String actorKey) {
        ShareReaction existing = selectRow(targetType, targetId, actorKey);
        if (existing != null) {
            reactionMapper.deleteById(existing.getId());
        }
    }

    private void addInDatabase(String targetType, Long targetId, String reaction,
                               String actorKey, Long actorUserId) {
        ShareReaction existing = selectRow(targetType, targetId, actorKey);
        if (existing != null) {
            if (reaction.equals(existing.getReaction())) {
                return; // 已存在同方向明细，幂等处理。
            }
            existing.setReaction(reaction);
            existing.setMonth(LocalDate.now().format(MONTH_FORMAT));
            reactionMapper.updateById(existing);
            return;
        }
        ShareReaction row = new ShareReaction();
        row.setTargetType(targetType);
        row.setTargetId(targetId);
        row.setActorKey(actorKey);
        row.setActorUserId(actorUserId);
        row.setReaction(reaction);
        row.setMonth(LocalDate.now().format(MONTH_FORMAT));
        row.setCreatedAt(LocalDateTime.now());
        row.setTenantId(TenantContext.get());
        reactionMapper.insert(row);
    }

    private void removeInDatabase(String targetType, Long targetId, String reaction, String actorKey) {
        ShareReaction existing = selectRow(targetType, targetId, actorKey);
        if (existing != null && reaction.equals(existing.getReaction())) {
            reactionMapper.deleteById(existing.getId());
        }
    }

    /** 总数 = MySQL 明细行 + Redis 未合并成员（按操作者去重）。 */
    public long count(String targetType, Long targetId, String reaction) {
        List<String> actorKeys = databaseActorKeys(targetType, targetId, reaction);
        long extra = 0;
        RSet<String> members = set(targetType, targetId, reaction);
        if (members != null) {
            try {
                for (String member : members.readAll()) {
                    if (!actorKeys.contains(member)) {
                        extra++;
                    }
                }
            } catch (RuntimeException ignored) {
                // Redis 不可用时只统计 MySQL。
            }
        }
        return actorKeys.size() + extra;
    }

    /** 操作者明细（合并视图），本人端用它展示「谁点了赞/踩」。 */
    public Set<String> actors(String targetType, Long targetId, String reaction) {
        Set<String> actorKeys = new HashSet<>(databaseActorKeys(targetType, targetId, reaction));
        RSet<String> members = set(targetType, targetId, reaction);
        if (members != null) {
            try {
                actorKeys.addAll(members.readAll());
            } catch (RuntimeException ignored) {
                // 忽略 Redis 故障，明细以数据库为准。
            }
        }
        return actorKeys;
    }

    private List<String> databaseActorKeys(String targetType, Long targetId, String reaction) {
        List<ShareReaction> rows = reactionMapper.selectList(Wrappers.<ShareReaction>lambdaQuery()
                .eq(ShareReaction::getTargetType, targetType)
                .eq(ShareReaction::getTargetId, targetId)
                .eq(ShareReaction::getReaction, reaction)
                .select(ShareReaction::getActorKey));
        List<String> keys = new ArrayList<>();
        for (ShareReaction row : rows) {
            keys.add(row.getActorKey());
        }
        return keys;
    }

    /**
     * 合并单个目标的赞踩明细：把 Redis 中尚未落库的成员写入
     * share_reaction（归属 month），成功后清理对应 Redis key。
     * existingKeys 为「target:targetId:reaction:actorKey」的已存在集合。
     */
    public void mergeTarget(String targetType, Long targetId, Long tenantId, String month,
                            Set<String> existingKeys) {
        RSet<String> redisLike = set(targetType, targetId, REACTION_LIKE);
        RSet<String> redisDislike = set(targetType, targetId, REACTION_DISLIKE);
        List<String> mergedKeys = new ArrayList<>();
        List<Map.Entry<String, RSet<String>>> sets = new ArrayList<>();
        if (redisLike != null) {
            sets.add(Map.entry(REACTION_LIKE, redisLike));
        }
        if (redisDislike != null) {
            sets.add(Map.entry(REACTION_DISLIKE, redisDislike));
        }
        for (Map.Entry<String, RSet<String>> entry : sets) {
            RSet<String> members = entry.getValue();
            if (members == null) {
                continue;
            }
            try {
                for (String actorKey : members.readAll()) {
                    String unique = targetType + ":" + targetId + ":" + entry.getKey() + ":" + actorKey;
                    if (existingKeys.contains(unique)) {
                        continue;
                    }
                    ShareReaction row = new ShareReaction();
                    row.setTargetType(targetType);
                    row.setTargetId(targetId);
                    row.setActorKey(actorKey);
                    row.setActorUserId(parseUserId(actorKey));
                    row.setReaction(entry.getKey());
                    row.setMonth(month);
                    row.setCreatedAt(LocalDateTime.now());
                    row.setTenantId(tenantId);
                    try {
                        reactionMapper.insert(row);
                        existingKeys.add(unique);
                    } catch (RuntimeException exception) {
                        log.warn("赞踩明细合并失败（可能已存在）: {} {}", unique, exception.getMessage());
                        existingKeys.add(unique);
                    }
                }
                mergedKeys.add(key(targetType, targetId, entry.getKey()));
            } catch (RuntimeException exception) {
                log.warn("Redis 赞踩成员读取失败，保留至下月合并: {}", exception.getMessage());
            }
        }
        // 成员全部成功落库后清理 Redis，避免下月重复合并。
        for (String redisKey : mergedKeys) {
            try {
                RedissonClient client = redissonProvider.getIfAvailable();
                if (client != null) {
                    client.getSet(redisKey, StringCodec.INSTANCE).delete();
                }
            } catch (RuntimeException ignored) {
                // 清理失败只是会多合并一次，幂等无害。
            }
        }
    }

    /** 从 actorKey 解析登录用户 ID：user:123 → 123，其余返回 null。 */
    public static Long parseUserId(String actorKey) {
        if (actorKey != null && actorKey.startsWith("user:")) {
            try {
                return Long.parseLong(actorKey.substring("user:".length()));
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }
}
