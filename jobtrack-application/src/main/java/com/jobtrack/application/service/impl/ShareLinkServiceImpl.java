package com.jobtrack.application.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.jobtrack.application.mapper.ApplicationRecordMapper;
import com.jobtrack.application.mapper.ShareCommentMapper;
import com.jobtrack.application.mapper.ShareLinkMapper;
import com.jobtrack.application.pojo.dto.ShareLinkCreateDTO;
import com.jobtrack.application.pojo.dto.ShareLinkUpdateDTO;
import com.jobtrack.application.pojo.po.ApplicationRecord;
import com.jobtrack.application.pojo.po.ShareComment;
import com.jobtrack.application.pojo.po.ShareLink;
import com.jobtrack.application.pojo.po.ShareReaction;
import com.jobtrack.application.pojo.vo.ShareLinkDetailVO;
import com.jobtrack.application.pojo.vo.ShareLinkManageVO;
import com.jobtrack.application.pojo.vo.SharedCommentVO;
import com.jobtrack.application.pojo.vo.ShareLinkVO;
import com.jobtrack.application.service.ShareLinkService;
import com.jobtrack.common.context.TenantContext;
import com.jobtrack.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 本人端分享链接实现。
 *
 * <p>share_link / share_comment / share_reaction 不参与租户拦截器
 * （公开接口无租户上下文），因此这里所有归属校验都显式按 tenant_id 过滤。</p>
 */
@Service
@RequiredArgsConstructor
public class ShareLinkServiceImpl implements ShareLinkService {

    private final ShareLinkMapper linkMapper;
    private final ShareCommentMapper commentMapper;
    private final ApplicationRecordMapper applicationMapper;
    private final ShareReactionStore reactionStore;
    private final ShareLinkStateCache stateCache;

    @Override
    @Transactional
    public ShareLinkVO create(Long applicationId, ShareLinkCreateDTO request) {
        ApplicationRecord record = applicationMapper.selectById(applicationId);
        if (record == null) {
            throw BusinessException.notFound("not_found", "投递记录不存在");
        }
        ShareLink link = new ShareLink();
        link.setTenantId(TenantContext.require());
        link.setShareUuid(UUID.randomUUID().toString());
        link.setApplicationId(applicationId);
        link.setIsPublic(request.getIsPublic() == null || request.getIsPublic());
        link.setAllowComment(request.getAllowComment() == null || request.getAllowComment());
        link.setAllowAnonymousComment(Boolean.TRUE.equals(request.getAllowAnonymousComment()));
        link.setEnabled(true);
        link.setStartAt(request.getStartAt());
        link.setEndAt(request.getEndAt());
        link.setTotalLikes(0L);
        link.setTotalDislikes(0L);
        link.setCreatedAt(LocalDateTime.now());
        link.setUpdatedAt(LocalDateTime.now());
        linkMapper.insert(link);
        // 防御性清理：理论上新 uuid 不会有旧状态缓存。
        stateCache.evict(link.getShareUuid());
        return ShareLinkVO.of(link);
    }

    @Override
    public List<ShareLinkVO> list(Long applicationId) {
        List<ShareLink> links = linkMapper.selectList(Wrappers.<ShareLink>lambdaQuery()
                .eq(ShareLink::getTenantId, TenantContext.require())
                .eq(ShareLink::getApplicationId, applicationId)
                .orderByDesc(ShareLink::getCreatedAt));
        List<ShareLinkVO> result = new ArrayList<>();
        for (ShareLink link : links) {
            result.add(ShareLinkVO.of(link));
        }
        return result;
    }

    /**
     * 管理页列表：当前租户创建的全部分享链接，按创建时间降序。
     * 附投递摘要与合并后的赞/踩计数、评论条数。
     */
    @Override
    public List<ShareLinkManageVO> listAll() {
        List<ShareLink> links = linkMapper.selectList(Wrappers.<ShareLink>lambdaQuery()
                .eq(ShareLink::getTenantId, TenantContext.require())
                .orderByDesc(ShareLink::getCreatedAt));
        if (links.isEmpty()) {
            return List.of();
        }

        Set<Long> applicationIds = new HashSet<>();
        for (ShareLink link : links) {
            applicationIds.add(link.getApplicationId());
        }
        Map<Long, ApplicationRecord> applications = new HashMap<>();
        for (ApplicationRecord record : applicationMapper.selectByIds(applicationIds)) {
            applications.put(record.getId(), record);
        }
        // 评论计数：按 share_link_id 分组统计未删除的评论。
        Map<Long, Long> commentCounts = new HashMap<>();
        for (ShareComment comment : commentMapper.selectList(Wrappers.<ShareComment>lambdaQuery()
                .eq(ShareComment::getEnabled, true)
                .select(ShareComment::getShareLinkId))) {
            commentCounts.merge(comment.getShareLinkId(), 1L, Long::sum);
        }

        List<ShareLinkManageVO> result = new ArrayList<>();
        for (ShareLink link : links) {
            ShareLinkManageVO vo = new ShareLinkManageVO();
            copyLink(link, vo);
            ApplicationRecord record = applications.get(link.getApplicationId());
            if (record != null) {
                vo.setCompanyName(record.getCompanyName());
                vo.setPosition(record.getPosition());
                vo.setYear(record.getApplyYear());
                vo.setCategory(record.getCategory());
                vo.setStatus(record.getStatus());
            }
            // 管理页看到的赞/踩是合并视图（MySQL 明细 + Redis 未合并成员）。
            vo.setTotalLikes(reactionStore.count(ShareReactionStore.TARGET_LINK,
                    link.getId(), ShareReactionStore.REACTION_LIKE));
            vo.setTotalDislikes(reactionStore.count(ShareReactionStore.TARGET_LINK,
                    link.getId(), ShareReactionStore.REACTION_DISLIKE));
            vo.setCommentCount(commentCounts.getOrDefault(link.getId(), 0L));
            result.add(vo);
        }
        return result;
    }

    /**
     * 修改链接：限时范围、公开方式、评论/匿名评论开关、启用状态。
     * null 字段保持原值；修改后立即清除 Redis 门禁状态缓存。
     */
    @Override
    @Transactional
    public ShareLinkVO update(String shareUuid, ShareLinkUpdateDTO request) {
        ShareLink link = requireOwnedLink(shareUuid);
        if (request.getStartAt() != null || request.getEndAt() != null) {
            LocalDateTime startAt = request.getStartAt() != null ? request.getStartAt() : link.getStartAt();
            LocalDateTime endAt = request.getEndAt() != null ? request.getEndAt() : link.getEndAt();
            if (startAt != null && endAt != null && !endAt.isAfter(startAt)) {
                throw BusinessException.badRequest("invalid_range", "结束时间必须晚于开始时间");
            }
            link.setStartAt(startAt);
            link.setEndAt(endAt);
        }
        if (request.getIsPublic() != null) {
            link.setIsPublic(request.getIsPublic());
        }
        if (request.getAllowComment() != null) {
            link.setAllowComment(request.getAllowComment());
        }
        if (request.getAllowAnonymousComment() != null) {
            link.setAllowAnonymousComment(request.getAllowAnonymousComment());
        }
        if (request.getEnabled() != null) {
            link.setEnabled(request.getEnabled());
        }
        link.setUpdatedAt(LocalDateTime.now());
        linkMapper.updateById(link);
        stateCache.evict(shareUuid);
        return ShareLinkVO.of(link);
    }

    @Override
    @Transactional
    public void revoke(String shareUuid) {
        ShareLink link = requireOwnedLink(shareUuid);
        link.setEnabled(false);
        link.setUpdatedAt(LocalDateTime.now());
        linkMapper.updateById(link);
        // 关闭后立即失效，公开访问的 Redis 门禁状态同步清除。
        stateCache.evict(shareUuid);
    }

    @Override
    public ShareLinkDetailVO detail(String shareUuid) {
        ShareLink link = requireOwnedLink(shareUuid);
        ShareLinkDetailVO vo = new ShareLinkDetailVO();
        copyLink(link, vo);

        List<ShareComment> comments = commentMapper.selectList(Wrappers.<ShareComment>lambdaQuery()
                .eq(ShareComment::getShareLinkId, link.getId())
                .orderByAsc(ShareComment::getCreatedAt));
        Map<Long, SharedCommentVO> byId = new LinkedHashMap<>();
        List<SharedCommentVO> roots = new ArrayList<>();
        for (ShareComment comment : comments) {
            SharedCommentVO item = SharedCommentVO.of(comment);
            item.setLikes(reactionStore.count(ShareReactionStore.TARGET_COMMENT,
                    comment.getId(), ShareReactionStore.REACTION_LIKE));
            item.setDislikes(reactionStore.count(ShareReactionStore.TARGET_COMMENT,
                    comment.getId(), ShareReactionStore.REACTION_DISLIKE));
            Set<String> likes = reactionStore.actors(ShareReactionStore.TARGET_COMMENT,
                    comment.getId(), ShareReactionStore.REACTION_LIKE);
            Set<String> dislikes = reactionStore.actors(ShareReactionStore.TARGET_COMMENT,
                    comment.getId(), ShareReactionStore.REACTION_DISLIKE);
            item.setLikedUserIds(userIds(likes));
            item.setDislikedUserIds(userIds(dislikes));
            item.setContact(comment.getContact());
            byId.put(comment.getId(), item);
        }
        for (ShareComment comment : comments) {
            SharedCommentVO item = byId.get(comment.getId());
            if (comment.getParentId() != null) {
                SharedCommentVO parent = byId.get(comment.getParentId());
                if (parent != null) {
                    parent.getChildren().add(item);
                    continue;
                }
            }
            roots.add(item);
        }
        vo.setComments(roots);
        return vo;
    }

    private List<Long> userIds(Set<String> actorKeys) {
        Set<Long> ids = new HashSet<>();
        for (String actorKey : actorKeys) {
            Long userId = ShareReactionStore.parseUserId(actorKey);
            if (userId != null) {
                ids.add(userId);
            }
        }
        return new ArrayList<>(ids);
    }

    private void copyLink(ShareLink link, ShareLinkVO vo) {
        ShareLinkVO source = ShareLinkVO.of(link);
        vo.setId(source.getId());
        vo.setApplicationId(source.getApplicationId());
        vo.setShareUuid(source.getShareUuid());
        vo.setIsPublic(source.getIsPublic());
        vo.setAllowComment(source.getAllowComment());
        vo.setAllowAnonymousComment(source.getAllowAnonymousComment());
        vo.setEnabled(source.getEnabled());
        vo.setStartAt(source.getStartAt());
        vo.setEndAt(source.getEndAt());
        vo.setTotalLikes(source.getTotalLikes());
        vo.setTotalDislikes(source.getTotalDislikes());
        vo.setCreatedAt(source.getCreatedAt());
    }

    private ShareLink requireOwnedLink(String shareUuid) {
        ShareLink link = linkMapper.selectOne(Wrappers.<ShareLink>lambdaQuery()
                .eq(ShareLink::getShareUuid, shareUuid));
        // share_link 不参与租户拦截，这里显式校验归属（require() 返回 long 原始类型，
        // 与 Long 比较会自动拆箱）。
        if (link == null || TenantContext.require() != link.getTenantId()) {
            throw BusinessException.notFound("not_found", "分享链接不存在");
        }
        return link;
    }
}
