package com.jobtrack.application.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.jobtrack.application.mapper.CommentRecordMapper;
import com.jobtrack.application.mapper.ShareLinkMapper;
import com.jobtrack.application.mapper.ShareReactionMapper;
import com.jobtrack.application.pojo.po.CommentRecord;
import com.jobtrack.application.pojo.po.ShareLink;
import com.jobtrack.application.pojo.po.ShareReaction;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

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
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ShareReactionMergeJob {

    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM");

    private final ShareLinkMapper linkMapper;
    private final CommentRecordMapper commentMapper;
    private final ShareReactionMapper reactionMapper;
    private final ShareReactionStore reactionStore;

    /** cron 可通过 app.share.merge-cron 覆盖；默认每月 1 日 03:00。 */
    @Scheduled(cron = "${app.share.merge-cron:0 0 3 1 * ?}")
    @Transactional
    public void merge() {
        String month = LocalDate.now().minusMonths(1).format(MONTH_FORMAT);
        Set<String> existingKeys = loadExistingKeys();

        List<ShareLink> links = linkMapper.selectList(Wrappers.<ShareLink>lambdaQuery());
        for (ShareLink link : links) {
            reactionStore.mergeTarget(ShareReactionStore.TARGET_LINK, link.getId(),
                    link.getTenantId(), month, existingKeys);
            link.setTotalLikes(reactionStore.count(
                    ShareReactionStore.TARGET_LINK, link.getId(), ShareReactionStore.REACTION_LIKE));
            link.setTotalDislikes(reactionStore.count(
                    ShareReactionStore.TARGET_LINK, link.getId(), ShareReactionStore.REACTION_DISLIKE));
            link.setUpdatedAt(LocalDateTime.now());
            linkMapper.updateById(link);
        }

        List<CommentRecord> comments = commentMapper.selectList(Wrappers.<CommentRecord>lambdaQuery()
                .eq(CommentRecord::getTargetType, CommentRecord.TARGET_SHARE_LINK));
        for (CommentRecord comment : comments) {
            reactionStore.mergeTarget(ShareReactionStore.TARGET_COMMENT, comment.getId(),
                    comment.getTenantId(), month, existingKeys);
            comment.setLikes(reactionStore.count(
                    ShareReactionStore.TARGET_COMMENT, comment.getId(), ShareReactionStore.REACTION_LIKE));
            comment.setDislikes(reactionStore.count(
                    ShareReactionStore.TARGET_COMMENT, comment.getId(), ShareReactionStore.REACTION_DISLIKE));
            commentMapper.updateById(comment);
        }
        log.info("分享赞踩月度合并完成: month={}, links={}, comments={}",
                month, links.size(), comments.size());
    }

    /** 已落库的赞踩明细键集合：targetType:targetId:reaction:actorKey。 */
    private Set<String> loadExistingKeys() {
        Set<String> keys = new HashSet<>();
        List<ShareReaction> rows = reactionMapper.selectList(Wrappers.<ShareReaction>lambdaQuery()
                .select(ShareReaction::getTargetType, ShareReaction::getTargetId,
                        ShareReaction::getReaction, ShareReaction::getActorKey));
        for (ShareReaction row : rows) {
            keys.add(row.getTargetType() + ":" + row.getTargetId() + ":"
                    + row.getReaction() + ":" + row.getActorKey());
        }
        return keys;
    }
}
