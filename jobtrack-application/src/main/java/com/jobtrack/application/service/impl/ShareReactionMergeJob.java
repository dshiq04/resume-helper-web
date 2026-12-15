package com.jobtrack.application.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.jobtrack.application.mapper.CommentRecordMapper;
import com.jobtrack.application.mapper.ShareLinkMapper;
import com.jobtrack.application.mapper.ShareReactionMapper;
import com.jobtrack.application.pojo.po.CommentRecord;
import com.jobtrack.application.pojo.po.ShareLink;
import com.jobtrack.application.pojo.po.ShareReaction;
import com.jobtrack.system.config.RedisSettings;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 分享赞踩月度合并任务。
 *
 * <p>每月 1 日 03:00 执行：把 Redis 集合中的赞/踩成员合并进
 * share_reaction 明细表，并把合并后的总数回写到 share_link 与
 * comment_record（投递分享/投递集评论）的赞/踩列，最后清理已合并的 Redis key。</p>
 *
 * <p>多实例部署时通过 Redisson 分布式锁保证同一时刻只有一台实例执行；
 * 数据按 ID 游标分批加载，只处理 Redis 中仍有待合并成员的记录，
 * 避免一次性把全部链接/评论加载进内存。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ShareReactionMergeJob {

    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM");
    private static final int BATCH_SIZE = 200;
    private static final String LOCK_KEY = "share:reaction:merge:lock";

    private final ShareLinkMapper linkMapper;
    private final CommentRecordMapper commentMapper;
    private final ShareReactionMapper reactionMapper;
    private final ShareReactionStore reactionStore;
    private final RedisSettings redisSettings;
    private final ObjectProvider<RedissonClient> redissonProvider;

    /** cron 可通过 app.share.merge-cron 覆盖；默认每月 1 日 03:00。 */
    @Scheduled(cron = "${app.share.merge-cron:0 0 3 1 * ?}")
    public void merge() {
        RLock lock = null;
        if (redisSettings.isEnabled()) {
            try {
                RedissonClient client = redissonProvider.getIfAvailable();
                if (client == null) {
                    log.warn("分享赞踩合并跳过：Redis 未启用，无可合并数据");
                    return;
                }
                lock = client.getLock(redisSettings.getKeyPrefix() + LOCK_KEY);
                if (!lock.tryLock()) {
                    log.info("分享赞踩月度合并已被其他实例执行，本实例跳过");
                    return;
                }
            } catch (Exception exception) {
                log.warn("分享赞踩合并获取分布式锁失败，本实例跳过: {}", exception.getMessage());
                return;
            }
        }
        try {
            doMerge();
        } finally {
            if (lock != null && lock.isHeldByCurrentThread()) {
                try {
                    lock.unlock();
                } catch (Exception exception) {
                    log.warn("释放分享赞踩合并锁失败: {}", exception.getMessage());
                }
            }
        }
    }

    private void doMerge() {
        String month = LocalDate.now().minusMonths(1).format(MONTH_FORMAT);
        int mergedLinks = mergeLinks(month);
        int mergedComments = mergeComments(month);
        log.info("分享赞踩月度合并完成: month={}, links={}, comments={}",
                month, mergedLinks, mergedComments);
    }

    private int mergeLinks(String month) {
        int processed = 0;
        String lastId = null;
        while (true) {
            List<ShareLink> links = selectLinkBatch(lastId);
            if (links.isEmpty()) {
                break;
            }
            List<String> batchIds = links.stream().map(ShareLink::getId).toList();
            Set<String> existingKeys = loadExistingKeys(
                    ShareReactionStore.TARGET_LINK, batchIds);
            for (ShareLink link : links) {
                lastId = link.getId();
                if (!reactionStore.hasPending(ShareReactionStore.TARGET_LINK, link.getId())) {
                    continue;
                }
                reactionStore.mergeTarget(ShareReactionStore.TARGET_LINK, link.getId(),
                        link.getTenantId(), month, existingKeys);
                long[] counts = reactionStore.countByTargets(
                        ShareReactionStore.TARGET_LINK, List.of(link.getId()))
                        .getOrDefault(link.getId(), new long[]{0L, 0L});
                link.setTotalLikes(counts[0]);
                link.setTotalDislikes(counts[1]);
                link.setUpdatedAt(LocalDateTime.now());
                linkMapper.updateById(link);
                processed++;
            }
            if (links.size() < BATCH_SIZE) {
                break;
            }
        }
        return processed;
    }

    private List<ShareLink> selectLinkBatch(String lastId) {
        return linkMapper.selectList(Wrappers.<ShareLink>lambdaQuery()
                .gt(lastId != null, ShareLink::getId, lastId)
                .orderByAsc(ShareLink::getId)
                .last("LIMIT " + BATCH_SIZE));
    }

    private int mergeComments(String month) {
        int processed = 0;
        String lastId = null;
        while (true) {
            List<CommentRecord> comments = selectCommentBatch(lastId);
            if (comments.isEmpty()) {
                break;
            }
            List<String> batchIds = comments.stream().map(CommentRecord::getId).toList();
            Set<String> existingKeys = loadExistingKeys(
                    ShareReactionStore.TARGET_COMMENT, batchIds);
            for (CommentRecord comment : comments) {
                lastId = comment.getId();
                if (!reactionStore.hasPending(
                        ShareReactionStore.TARGET_COMMENT, comment.getId())) {
                    continue;
                }
                reactionStore.mergeTarget(ShareReactionStore.TARGET_COMMENT, comment.getId(),
                        comment.getTenantId(), month, existingKeys);
                long[] counts = reactionStore.countByTargets(
                        ShareReactionStore.TARGET_COMMENT, List.of(comment.getId()))
                        .getOrDefault(comment.getId(), new long[]{0L, 0L});
                comment.setLikes(counts[0]);
                comment.setDislikes(counts[1]);
                commentMapper.updateById(comment);
                processed++;
            }
            if (comments.size() < BATCH_SIZE) {
                break;
            }
        }
        return processed;
    }

    private List<CommentRecord> selectCommentBatch(String lastId) {
        return commentMapper.selectList(Wrappers.<CommentRecord>lambdaQuery()
                .eq(CommentRecord::getTargetType, CommentRecord.TARGET_SHARE_LINK)
                .gt(lastId != null, CommentRecord::getId, lastId)
                .orderByAsc(CommentRecord::getId)
                .last("LIMIT " + BATCH_SIZE));
    }

    /** 当前批次目标已落库的赞踩明细键：targetType:targetId:reaction:actorKey。 */
    private Set<String> loadExistingKeys(String targetType, List<String> targetIds) {
        Set<String> keys = new HashSet<>();
        if (targetIds == null || targetIds.isEmpty()) {
            return keys;
        }
        List<ShareReaction> rows = reactionMapper.selectList(Wrappers.<ShareReaction>lambdaQuery()
                .eq(ShareReaction::getTargetType, targetType)
                .in(ShareReaction::getTargetId, targetIds)
                .select(ShareReaction::getTargetType, ShareReaction::getTargetId,
                        ShareReaction::getReaction, ShareReaction::getActorKey));
        for (ShareReaction row : rows) {
            keys.add(row.getTargetType() + ":" + row.getTargetId() + ":"
                    + row.getReaction() + ":" + row.getActorKey());
        }
        return keys;
    }
}
