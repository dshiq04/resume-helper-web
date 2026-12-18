package com.jobtrack.application.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.jobtrack.application.config.CacheNames;
import com.jobtrack.application.mapper.CommentRecordMapper;
import com.jobtrack.application.mapper.JobFairCompanyMapper;
import com.jobtrack.application.mapper.JobFairCompanyPositionMapper;
import com.jobtrack.application.mapper.JobFairMapper;
import com.jobtrack.application.mapper.JobFairShareMapper;
import com.jobtrack.application.pojo.dto.JobFairCommentDTO;
import com.jobtrack.application.pojo.dto.JobFairReactionDTO;
import com.jobtrack.application.pojo.dto.JobFairShareSettingsDTO;
import com.jobtrack.application.pojo.po.JobFair;
import com.jobtrack.application.pojo.po.CommentRecord;
import com.jobtrack.application.pojo.po.JobFairCompany;
import com.jobtrack.application.pojo.po.JobFairCompanyPosition;
import com.jobtrack.application.pojo.po.JobFairShare;
import com.jobtrack.application.pojo.vo.JobFairCommentVO;
import com.jobtrack.application.pojo.vo.JobFairCompanyVO;
import com.jobtrack.application.pojo.vo.JobFairPublicVO;
import com.jobtrack.application.pojo.vo.JobFairShareVO;
import com.jobtrack.application.pojo.vo.JobFairVO;
import com.jobtrack.application.service.JobFairShareService;
import com.jobtrack.common.context.TenantContext;
import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
import com.jobtrack.system.security.AuthPrincipal;
import com.jobtrack.system.security.SecurityUtils;
import com.jobtrack.system.service.AvatarService;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * 招聘会公开链接与公开评论实现。
 *
 * <p>公开查询先按 share_uuid 定位分享设置（该表不参与租户拦截），得到 tenant_id 后
 * 临时绑定租户上下文，再读取招聘会与意向企业，最后恢复原上下文。
 * 实名评论从 SecurityContext 取当前登录用户，匿名评论必须填写昵称。</p>
 */
@Service
@RequiredArgsConstructor
public class JobFairShareServiceImpl implements JobFairShareService {

    private final JobFairMapper jobFairMapper;
    private final JobFairCompanyMapper companyMapper;
    private final JobFairCompanyPositionMapper companyPositionMapper;
    private final JobFairShareMapper shareMapper;
    private final CommentRecordMapper commentMapper;
    private final JobFairShareCache shareCache;
    private final JobFairReactionStore reactionStore;
    private final RequestRecordGuard requestGuard;
    private final CommentAvatarResolver avatarResolver;
    private final AvatarService avatarService;

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheNames.JOB_FAIR_SHARE, CacheNames.JOB_FAIRS,
            CacheNames.JOB_FAIR_DETAIL}, allEntries = true)
    public JobFairShareVO save(String jobFairId, JobFairShareSettingsDTO request,
                               String headerRequestId) {
        String requestId = requestGuard.normalizeRequired(headerRequestId);
        requestGuard.checkUnused(requestId);
        JobFair fair = requireFair(jobFairId);
        JobFairShareSettingsDTO settings = validateSettings(request);

        String tenantId = TenantContext.require();
        JobFairShare share = shareMapper.selectOne(Wrappers.<JobFairShare>lambdaQuery()
                .eq(JobFairShare::getTenantId, tenantId)
                .eq(JobFairShare::getJobFairId, fair.getId()));
        if (share == null) {
            share = new JobFairShare();
            share.setTenantId(tenantId);
            share.setJobFairId(fair.getId());
            share.setShareUuid(UUID.randomUUID().toString());
            share.setEnabled(true);
            applySettings(share, settings);
            int inserted;
            try {
                inserted = shareMapper.insert(share);
            } catch (DuplicateKeyException exception) {
                throw BusinessException.conflict(ErrorCodes.DUPLICATE_REQUEST,
                        "请勿重复提交，请关闭后重新打开");
            }
            if (inserted != 1) {
                throw BusinessException.internal(ErrorCodes.JOB_FAIR_SHARE_INSERT_FAILED,
                        "公开链接生成失败，请稍后重试");
            }
        } else {
            applySettings(share, settings);
            share.setUpdatedAt(LocalDateTime.now());
            int updated;
            try {
                updated = shareMapper.updateById(share);
            } catch (DuplicateKeyException exception) {
                throw BusinessException.conflict(ErrorCodes.DUPLICATE_REQUEST,
                        "请勿重复提交，请重新打开编辑窗口");
            }
            if (updated != 1) {
                throw BusinessException.internal(ErrorCodes.JOB_FAIR_SHARE_UPDATE_FAILED,
                        "公开链接修改失败，已回滚");
            }
        }
        requestGuard.record(requestId, "job_fair_share", share.getId(), "job_fair.share.save");
        // 有效期、公开方式、密码与评论开关全部写入 Redis，公开页快速比对。
        shareCache.put(share);
        return JobFairShareVO.of(share);
    }

    @Override
    @Cacheable(cacheNames = CacheNames.JOB_FAIR_SHARE, unless = "#result == null")
    public JobFairShareVO get(String jobFairId) {
        JobFair fair = requireFair(jobFairId);
        JobFairShare share = shareMapper.selectOne(Wrappers.<JobFairShare>lambdaQuery()
                .eq(JobFairShare::getTenantId, TenantContext.require())
                .eq(JobFairShare::getJobFairId, fair.getId()));
        return share == null ? null : JobFairShareVO.of(share);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheNames.JOB_FAIR_SHARE, CacheNames.JOB_FAIRS,
            CacheNames.JOB_FAIR_DETAIL}, allEntries = true)
    public JobFairShareVO setEnabled(String jobFairId, boolean enabled, String headerRequestId) {
        String requestId = requestGuard.normalizeRequired(headerRequestId);
        requestGuard.checkUnused(requestId);
        JobFair fair = requireFair(jobFairId);
        JobFairShare share = shareMapper.selectOne(Wrappers.<JobFairShare>lambdaQuery()
                .eq(JobFairShare::getTenantId, TenantContext.require())
                .eq(JobFairShare::getJobFairId, fair.getId()));
        if (share == null) {
            throw BusinessException.notFound(ErrorCodes.JOB_FAIR_SHARE_NOT_FOUND,
                    "公开链接尚未生成");
        }
        share.setEnabled(enabled);
        share.setUpdatedAt(LocalDateTime.now());
        int updated = shareMapper.updateById(share);
        if (updated != 1) {
            throw BusinessException.internal(ErrorCodes.JOB_FAIR_SHARE_UPDATE_FAILED,
                    "公开链接状态更新失败，已回滚");
        }
        requestGuard.record(requestId, "job_fair_share", share.getId(),
                enabled ? "job_fair.share.enable" : "job_fair.share.disable");
        // 立即刷新缓存：关闭后公开页马上按 enabled=false 拒绝访问。
        shareCache.put(share);
        return JobFairShareVO.of(share);
    }

    @Override
    public JobFairPublicVO view(String shareUuid, String visitorId, String password) {
        JobFairShareCache.Snapshot share = requireValidShare(shareUuid, password);
        JobFairPublicVO vo = new JobFairPublicVO();
        String previousTenant = TenantContext.get();
        try {
            TenantContext.set(share.getTenantId());
            JobFair fair = jobFairMapper.selectById(share.getJobFairId());
            if (fair == null) {
                throw BusinessException.notFound(ErrorCodes.JOB_FAIR_NOT_FOUND, "招聘会不存在");
            }
            List<JobFairCompany> companies = companyMapper.selectList(
                    Wrappers.<JobFairCompany>lambdaQuery()
                            .eq(JobFairCompany::getJobFairId, fair.getId())
                            .orderByAsc(JobFairCompany::getCreatedAt));
            Map<String, List<JobFairCompanyPosition>> positionMap = new LinkedHashMap<>();
            if (!companies.isEmpty()) {
                List<String> companyIds = new ArrayList<>();
                for (JobFairCompany company : companies) {
                    if (company.getId() != null) {
                        companyIds.add(company.getId());
                    }
                }
                if (!companyIds.isEmpty()) {
                    List<JobFairCompanyPosition> positions =
                            companyPositionMapper.selectList(
                                    Wrappers.<JobFairCompanyPosition>lambdaQuery()
                                            .in(JobFairCompanyPosition::getCompanyId, companyIds)
                                            .orderByAsc(JobFairCompanyPosition::getSortOrder)
                                            .orderByAsc(JobFairCompanyPosition::getCreatedAt));
                    for (JobFairCompanyPosition position : positions) {
                        positionMap.computeIfAbsent(position.getCompanyId(),
                                key -> new ArrayList<>()).add(position);
                    }
                }
            }
            List<JobFairCompanyVO> companyVOs = new ArrayList<>();
            for (JobFairCompany company : companies) {
                companyVOs.add(JobFairCompanyVO.of(company,
                        positionMap.getOrDefault(company.getId(), List.of())));
            }
            long companyCount = fair.getCompanyCount() == null
                    ? companyVOs.size() : Math.max(fair.getCompanyCount(), 0);
            vo.setJobFair(JobFairVO.of(fair, companyCount, companyVOs));
        } finally {
            restoreTenant(previousTenant);
        }
        vo.setAllowComment(share.getAllowComment());
        vo.setAllowAnonymousComment(share.getAllowAnonymousComment());
        vo.setStartAt(share.getStartAt());
        vo.setEndAt(share.getEndAt());
        vo.setComments(Boolean.TRUE.equals(share.getAllowComment())
                ? listComments(share, visitorId)
                : List.of());
        return vo;
    }

    @Override
    @Transactional
    public JobFairCommentVO addComment(String shareUuid, JobFairCommentDTO request,
                                       String password) {
        JobFairShareCache.Snapshot share = requireValidShare(shareUuid, password);
        if (!Boolean.TRUE.equals(share.getAllowComment())) {
            throw BusinessException.forbidden(ErrorCodes.COMMENT_DISABLED, "该链接未开放评论");
        }
        boolean anonymous = Boolean.TRUE.equals(request.getAnonymous());
        if (anonymous && !Boolean.TRUE.equals(share.getAllowAnonymousComment())) {
            throw BusinessException.forbidden(ErrorCodes.ANONYMOUS_DISABLED, "该链接未开放匿名评论");
        }

        CommentRecord comment = new CommentRecord();
        comment.setTenantId(share.getTenantId());
        comment.setTargetType(CommentRecord.TARGET_JOB_FAIR);
        comment.setTargetId(share.getJobFairId());
        comment.setAnonymous(anonymous);
        if (request.getParentId() != null) {
            CommentRecord parent = commentMapper.selectById(request.getParentId());
            if (parent == null
                    || !CommentRecord.TARGET_JOB_FAIR.equals(parent.getTargetType())
                    || !share.getJobFairId().equals(parent.getTargetId())
                    || !Boolean.TRUE.equals(parent.getEnabled())) {
                throw BusinessException.badRequest(ErrorCodes.PARENT_NOT_FOUND,
                        "回复的评论不存在");
            }
            comment.setParentId(parent.getId());
        }
        comment.setContent(request.getContent().trim());
        comment.setAnonymous(anonymous);
        comment.setEnabled(true);
        comment.setLikes(0L);
        comment.setDislikes(0L);
        if (anonymous) {
            String nickname = request.getNickname() == null ? "" : request.getNickname().trim();
            if (nickname.isEmpty()) {
                throw BusinessException.badRequest(ErrorCodes.NICKNAME_REQUIRED, "匿名评论请填写昵称");
            }
            comment.setNickname(nickname);
            comment.setUserId(null);
            comment.setContact(trimToNull(request.getContact()));
        } else {
            AuthPrincipal principal = SecurityUtils.authenticated() ? SecurityUtils.current() : null;
            if (principal == null) {
                throw BusinessException.unauthorized(ErrorCodes.UNAUTHORIZED, "登录后才能发表实名评论");
            }
            comment.setUserId(principal.id());
            comment.setNickname(principal.displayName() == null || principal.displayName().isBlank()
                    ? principal.username() : principal.displayName());
        }
        int inserted = commentMapper.insert(comment);
        if (inserted != 1) {
            throw BusinessException.internal(ErrorCodes.JOB_FAIR_COMMENT_INSERT_FAILED,
                    "评论发表失败，已回滚");
        }
        return buildCommentVO(comment, actorKey(null));
    }

    @Override
    @Transactional
    public JobFairCommentVO react(String shareUuid, String commentId,
                                  JobFairReactionDTO request, String password) {
        JobFairShareCache.Snapshot share = requireValidShare(shareUuid, password);
        if (!Boolean.TRUE.equals(share.getAllowComment())) {
            throw BusinessException.forbidden(ErrorCodes.COMMENT_DISABLED, "该链接未开放评论");
        }
        String reaction = JobFairReactionStore.normalizeReaction(request.getReaction());
        if (reaction == null) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_REACTION,
                    "反应类型必须是 like 或 dislike");
        }
        boolean remove = "remove".equalsIgnoreCase(request.getAction());
        CommentRecord comment = commentMapper.selectById(commentId);
        if (comment == null
                || !CommentRecord.TARGET_JOB_FAIR.equals(comment.getTargetType())
                || !share.getJobFairId().equals(comment.getTargetId())
                || !Boolean.TRUE.equals(comment.getEnabled())) {
            throw BusinessException.notFound(ErrorCodes.COMMENT_NOT_FOUND, "评论不存在");
        }
        String actorKey = actorKey(request.getVisitorId());
        if (actorKey == null) {
            throw BusinessException.badRequest(ErrorCodes.VISITOR_REQUIRED,
                    "缺少访客标识，无法记录点赞 / 点踩");
        }

        long likes = comment.getLikes() == null ? 0L : comment.getLikes();
        long dislikes = comment.getDislikes() == null ? 0L : comment.getDislikes();
        if (reactionStore.available()) {
            String current = reactionStore.reactionOf(commentId, actorKey);
            if (remove) {
                if (reaction.equals(current)
                        && reactionStore.remove(commentId, actorKey, reaction)) {
                    if (JobFairReactionStore.LIKE.equals(reaction)) {
                        likes = Math.max(0L, likes - 1);
                    } else {
                        dislikes = Math.max(0L, dislikes - 1);
                    }
                }
            } else if (!reaction.equals(current)) {
                if (current != null && reactionStore.remove(commentId, actorKey, current)) {
                    if (JobFairReactionStore.LIKE.equals(current)) {
                        likes = Math.max(0L, likes - 1);
                    } else {
                        dislikes = Math.max(0L, dislikes - 1);
                    }
                }
                if (reactionStore.add(commentId, actorKey, reaction)) {
                    if (JobFairReactionStore.LIKE.equals(reaction)) {
                        likes++;
                    } else {
                        dislikes++;
                    }
                }
            }
        } else if (remove) {
            if (JobFairReactionStore.LIKE.equals(reaction)) {
                likes = Math.max(0L, likes - 1);
            } else {
                dislikes = Math.max(0L, dislikes - 1);
            }
        } else if (JobFairReactionStore.LIKE.equals(reaction)) {
            likes++;
        } else {
            dislikes++;
        }
        comment.setLikes(likes);
        comment.setDislikes(dislikes);
        int updated = commentMapper.updateById(comment);
        if (updated != 1) {
            throw BusinessException.internal(ErrorCodes.JOB_FAIR_COMMENT_INSERT_FAILED,
                    "评论点赞状态更新失败，已回滚");
        }
        return buildCommentVO(comment, actorKey);
    }

    @Override
    public AvatarService.AvatarData commentAvatar(String commentId) {
        CommentRecord comment = commentMapper.selectById(commentId);
        if (comment == null || !Boolean.TRUE.equals(comment.getEnabled())) {
            throw BusinessException.notFound(ErrorCodes.COMMENT_NOT_FOUND, "评论不存在");
        }
        if (comment.getUserId() == null) {
            throw BusinessException.notFound(ErrorCodes.AVATAR_MISSING, "未设置头像");
        }
        return avatarService.read(comment.getUserId());
    }

    private List<JobFairCommentVO> listComments(JobFairShareCache.Snapshot share,
                                                String visitorId) {
        List<CommentRecord> comments = commentMapper.selectList(
                Wrappers.<CommentRecord>lambdaQuery()
                        .eq(CommentRecord::getTenantId, share.getTenantId())
                        .eq(CommentRecord::getTargetType, CommentRecord.TARGET_JOB_FAIR)
                        .eq(CommentRecord::getTargetId, share.getJobFairId())
                        .eq(CommentRecord::getEnabled, true)
                        .orderByAsc(CommentRecord::getCreatedAt));
        String actorKey = actorKey(visitorId);
        // 只取「有头像的用户 ID」用于判断，不把用户 ID 写进响应。
        Set<String> avatarUserIds = avatarResolver.usersWithAvatar(comments.stream()
                .map(CommentRecord::getUserId)
                .filter(Objects::nonNull)
                .toList());
        Map<String, JobFairCommentVO> byId = new LinkedHashMap<>();
        for (CommentRecord comment : comments) {
            JobFairCommentVO vo = buildCommentVO(comment, actorKey);
            if (comment.getUserId() != null
                    && avatarUserIds.contains(comment.getUserId())) {
                vo.setAvatarUrl("/api/job-fair-share/comments/" + comment.getId() + "/avatar");
            }
            byId.put(comment.getId(), vo);
        }
        List<JobFairCommentVO> roots = new ArrayList<>();
        for (CommentRecord comment : comments) {
            JobFairCommentVO vo = byId.get(comment.getId());
            if (comment.getParentId() != null) {
                JobFairCommentVO parent = byId.get(comment.getParentId());
                if (parent != null) {
                    parent.getChildren().add(vo);
                    continue;
                }
            }
            roots.add(vo);
        }
        return roots;
    }

    private JobFairCommentVO buildCommentVO(CommentRecord comment, String actorKey) {
        JobFairCommentVO vo = JobFairCommentVO.of(comment);
        Long likes = reactionStore.count(comment.getId(), JobFairReactionStore.LIKE);
        Long dislikes = reactionStore.count(comment.getId(), JobFairReactionStore.DISLIKE);
        if (likes != null) {
            vo.setLikes(Math.max(likes, comment.getLikes() == null ? 0L : comment.getLikes()));
        }
        if (dislikes != null) {
            vo.setDislikes(Math.max(dislikes,
                    comment.getDislikes() == null ? 0L : comment.getDislikes()));
        }
        String mine = reactionStore.reactionOf(comment.getId(), actorKey);
        vo.setLiked(JobFairReactionStore.LIKE.equals(mine));
        vo.setDisliked(JobFairReactionStore.DISLIKE.equals(mine));
        return vo;
    }

    private String actorKey(String visitorId) {
        AuthPrincipal principal = SecurityUtils.authenticated() ? SecurityUtils.current() : null;
        if (principal != null) {
            return "user:" + principal.id();
        }
        if (visitorId == null) {
            return null;
        }
        String trimmed = visitorId.trim();
        if (trimmed.isEmpty() || trimmed.length() > 64) {
            return null;
        }
        return "visitor:" + trimmed;
    }

    private JobFairShareCache.Snapshot requireValidShare(String shareUuid, String password) {
        if (shareUuid == null || shareUuid.isBlank()) {
            throw BusinessException.notFound(ErrorCodes.JOB_FAIR_SHARE_NOT_FOUND, "分享链接不存在");
        }
        String normalizedUuid = shareUuid.trim();
        // 先读 Redis 中的有效期、公开方式、密码与评论开关，做快速比对。
        JobFairShareCache.Snapshot share = shareCache.get(normalizedUuid);
        if (share == null) {
            JobFairShare saved = shareMapper.selectOne(Wrappers.<JobFairShare>lambdaQuery()
                    .eq(JobFairShare::getShareUuid, normalizedUuid));
            if (saved == null) {
                throw BusinessException.notFound(ErrorCodes.JOB_FAIR_SHARE_NOT_FOUND, "分享链接不存在");
            }
            shareCache.put(saved);
            share = JobFairShareCache.Snapshot.of(saved);
        }
        if (!Boolean.TRUE.equals(share.getEnabled())) {
            throw BusinessException.forbidden(ErrorCodes.LINK_DISABLED, "分享链接已失效");
        }
        LocalDateTime now = LocalDateTime.now();
        if (share.getStartAt() != null && now.isBefore(share.getStartAt())) {
            throw BusinessException.forbidden(ErrorCodes.LINK_NOT_STARTED, "分享链接尚未生效");
        }
        if (share.getEndAt() != null && now.isAfter(share.getEndAt())) {
            throw BusinessException.forbidden(ErrorCodes.LINK_EXPIRED, "分享链接已过期");
        }
        if (!Boolean.TRUE.equals(share.getIsPublic())) {
            String expected = share.getPassword();
            if (expected == null || expected.isBlank()) {
                throw BusinessException.forbidden(ErrorCodes.SHARE_PASSWORD_REQUIRED,
                        "该分享链接需要访问密码");
            }
            if (password == null || password.isEmpty()) {
                throw BusinessException.unauthorized(ErrorCodes.SHARE_PASSWORD_REQUIRED,
                        "请输入访问密码");
            }
            if (!expected.equals(password)) {
                throw BusinessException.forbidden(ErrorCodes.SHARE_PASSWORD_INCORRECT,
                        "访问密码不正确");
            }
        }
        return share;
    }

    private JobFair requireFair(String id) {
        if (id == null || id.isBlank()) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_ID, "招聘会编号不正确");
        }
        JobFair fair = jobFairMapper.selectById(id);
        if (fair == null) {
            throw BusinessException.notFound(ErrorCodes.JOB_FAIR_NOT_FOUND, "招聘会不存在");
        }
        return fair;
    }

    private JobFairShareSettingsDTO validateSettings(JobFairShareSettingsDTO request) {
        if (request.getStartAt() == null || request.getEndAt() == null) {
            throw BusinessException.badRequest(ErrorCodes.RANGE_REQUIRED, "请选择链接有效期");
        }
        if (!request.getEndAt().isAfter(request.getStartAt())) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_RANGE,
                    "结束时间必须晚于开始时间");
        }
        boolean isPublic = Boolean.TRUE.equals(request.getIsPublic());
        String password = trimToNull(request.getPassword());
        if (!isPublic && password == null) {
            throw BusinessException.badRequest(ErrorCodes.SHARE_PASSWORD_REQUIRED,
                    "未公开链接必须设置访问密码");
        }
        if (password != null && password.length() > 6) {
            throw BusinessException.badRequest(ErrorCodes.SHARE_PASSWORD_TOO_LONG,
                    "访问密码最多 6 位");
        }
        boolean allowComment = Boolean.TRUE.equals(request.getAllowComment());
        boolean allowAnonymous = Boolean.TRUE.equals(request.getAllowAnonymousComment());
        if (!allowComment && allowAnonymous) {
            throw BusinessException.badRequest(ErrorCodes.ANONYMOUS_REQUIRES_COMMENT,
                    "开启匿名评论前请先开启评论");
        }
        if (isPublic) {
            password = null;
        }
        request.setPassword(password);
        return request;
    }

    private void applySettings(JobFairShare share, JobFairShareSettingsDTO settings) {
        share.setIsPublic(Boolean.TRUE.equals(settings.getIsPublic()));
        share.setPassword(share.getIsPublic() ? null : trimToNull(settings.getPassword()));
        share.setAllowComment(Boolean.TRUE.equals(settings.getAllowComment()));
        share.setAllowAnonymousComment(Boolean.TRUE.equals(settings.getAllowAnonymousComment()));
        share.setStartAt(settings.getStartAt());
        share.setEndAt(settings.getEndAt());
    }

    private void restoreTenant(String previousTenant) {
        if (previousTenant == null) {
            TenantContext.clear();
        } else {
            TenantContext.set(previousTenant);
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String text = value.trim();
        return text.isEmpty() ? null : text;
    }
}
