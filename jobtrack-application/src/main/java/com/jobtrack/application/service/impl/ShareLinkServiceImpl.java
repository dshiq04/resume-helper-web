package com.jobtrack.application.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.jobtrack.application.mapper.ApplicationRecordMapper;
import com.jobtrack.application.mapper.ShareCommentMapper;
import com.jobtrack.application.mapper.ShareLinkMapper;
import com.jobtrack.application.pojo.dto.ShareLinkCreateDTO;
import com.jobtrack.application.pojo.po.ApplicationRecord;
import com.jobtrack.application.pojo.po.ShareComment;
import com.jobtrack.application.pojo.po.ShareLink;
import com.jobtrack.application.pojo.po.ShareReaction;
import com.jobtrack.application.pojo.vo.ShareLinkDetailVO;
import com.jobtrack.application.pojo.vo.SharedCommentVO;
import com.jobtrack.application.pojo.vo.SharedLinkVO;
import com.jobtrack.application.service.ShareLinkService;
import com.jobtrack.common.context.TenantContext;
import com.jobtrack.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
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

    @Override
    @Transactional
    public SharedLinkVO create(Long applicationId, ShareLinkCreateDTO request) {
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
        return SharedLinkVO.of(link);
    }

    @Override
    public List<SharedLinkVO> list(Long applicationId) {
        List<ShareLink> links = linkMapper.selectList(Wrappers.<ShareLink>lambdaQuery()
                .eq(ShareLink::getTenantId, TenantContext.require())
                .eq(ShareLink::getApplicationId, applicationId)
                .orderByDesc(ShareLink::getCreatedAt));
        List<SharedLinkVO> result = new ArrayList<>();
        for (ShareLink link : links) {
            result.add(SharedLinkVO.of(link));
        }
        return result;
    }

    @Override
    @Transactional
    public void revoke(String shareUuid) {
        ShareLink link = requireOwnedLink(shareUuid);
        link.setEnabled(false);
        link.setUpdatedAt(LocalDateTime.now());
        linkMapper.updateById(link);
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
            SharedCommentVO item = ShareCommentVO.of(comment);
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

    private void copyLink(ShareLink link, SharedLinkVO vo) {
        SharedLinkVO source = SharedLinkVO.of(link);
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
        if (link == null || !TenantContext.require().equals(link.getTenantId())) {
            throw BusinessException.notFound("not_found", "分享链接不存在");
        }
        return link;
    }
}
