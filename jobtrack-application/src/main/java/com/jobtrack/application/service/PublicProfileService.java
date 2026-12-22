package com.jobtrack.application.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jobtrack.application.mapper.ApplicationCollectionItemMapper;
import com.jobtrack.application.mapper.ApplicationRecordMapper;
import com.jobtrack.application.mapper.JobFairMapper;
import com.jobtrack.application.mapper.JobFairShareMapper;
import com.jobtrack.application.mapper.ShareLinkMapper;
import com.jobtrack.application.pojo.po.ApplicationCollectionItem;
import com.jobtrack.application.pojo.po.ApplicationRecord;
import com.jobtrack.application.pojo.po.JobFair;
import com.jobtrack.application.pojo.po.JobFairShare;
import com.jobtrack.application.pojo.po.ShareLink;
import com.jobtrack.application.pojo.vo.PublicProfileVO;
import com.jobtrack.common.context.TenantContext;
import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
import com.jobtrack.common.util.JsonUtils;
import com.jobtrack.system.mapper.SysUserMapper;
import com.jobtrack.system.mapper.UserProfileMapper;
import com.jobtrack.system.pojo.po.SysUser;
import com.jobtrack.system.pojo.po.UserProfile;
import com.jobtrack.system.pojo.vo.UserResumeVO;
import com.jobtrack.system.service.AvatarService;
import com.jobtrack.system.service.BanService;
import com.jobtrack.system.service.UserResumeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 公开个人主页：按用户 ID 汇总题头资料、多份结构化简历与公开的分享内容。
 *
 * <p>访客只能看到已打开展示开关的简历；本人预览时返回全部简历，便于切换查看未展示内容。
 * 公开接口没有登录租户，服务内部按目标用户切换租户上下文，结束后恢复原上下文，避免线程复用串租户。</p>
 */
@Service
@RequiredArgsConstructor
public class PublicProfileService {

    private final SysUserMapper userMapper;
    private final UserProfileMapper profileMapper;
    private final UserResumeService userResumeService;
    private final AvatarService avatarService;
    private final BanService banService;
    private final ApplicationCollectionItemMapper collectionItemMapper;
    private final ShareLinkMapper shareLinkMapper;
    private final ApplicationRecordMapper applicationMapper;
    private final JobFairShareMapper jobFairShareMapper;
    private final JobFairMapper jobFairMapper;

    public PublicProfileVO get(String userId, String viewerUserId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw BusinessException.notFound(ErrorCodes.USER_NOT_FOUND, "用户不存在");
        }
        boolean owner = viewerUserId != null && viewerUserId.equals(user.getId());
        String accountStatus = resolveAccountStatus(user);
        boolean blocked = !"NORMAL".equals(accountStatus);
        PublicProfileVO view = new PublicProfileVO();
        view.setUserId(user.getId());
        view.setUsername(user.getUsername());
        view.setDisplayName(user.getDisplayName() == null || user.getDisplayName().isBlank()
                ? user.getUsername() : user.getDisplayName());
        view.setOwner(owner);
        view.setAccountStatus(accountStatus);
        view.setResumeCount(0);
        view.setCollectionCount(0);
        view.setShareCount(0);
        view.setJobFairCount(0);
        if (blocked) {
            view.setAccountStatusMessage(accountStatusMessage(user, accountStatus));
            view.setResumeVisible(false);
            view.setResumeName(null);
            view.setResume(Map.of());
        }

        String previousTenant = TenantContext.get();
        try {
            TenantContext.set(user.getTenantId());
            UserProfile profile = profileMapper.selectOne(Wrappers.<UserProfile>lambdaQuery()
                    .eq(UserProfile::getUserId, user.getId()));
            if (profile != null) {
                view.setAvatarUrl(avatarService.url(user.getId(), profile.getAvatarUrl()));
                view.setGender(profile.getGender());
                view.setJobStatus(profile.getJobStatus());
                view.setSchool(profile.getSchool());
                view.setMajor(profile.getMajor());
                view.setDegree(profile.getDegree());
                view.setCompany(profile.getCurrentCompany());
                view.setTitle(profile.getCurrentTitle());
                view.setTargetPosition(profile.getTargetPosition());
                view.setExpectedSalary(profile.getExpectedSalary());
                view.setLocation(profile.getLocation());
                view.setBio(profile.getBio());
                view.setSkills(profile.getSkills());
            }
            // 被封禁 / 注销账号不返回简历、投递集、投递链接与招聘会数据。
            if (blocked) {
                return view;
            }
            List<UserResumeVO> resumeList = userResumeService.readAll(user.getId(), owner);
            List<PublicProfileVO.PublicResumeVO> publicResumes = new ArrayList<>();
            for (UserResumeVO resume : resumeList) {
                PublicProfileVO.PublicResumeVO item = new PublicProfileVO.PublicResumeVO();
                item.setId(resume.getId());
                item.setName(resume.getName());
                item.setVisible(Boolean.TRUE.equals(resume.getVisible()));
                item.setContent(owner ? resume.getContent() : sanitizeResume(resume.getContent()));
                publicResumes.add(item);
            }
            view.setResumes(publicResumes);
            view.setResumeCount(publicResumes.size());
            // 兼容单简历字段：优先取排序后的第一份展示中简历，没有则取本人预览的第一份。
            if (publicResumes.isEmpty()) {
                view.setResumeVisible(false);
                view.setResume(Map.of());
            } else {
                PublicProfileVO.PublicResumeVO primary = publicResumes.get(0);
                view.setResumeVisible(Boolean.TRUE.equals(primary.getVisible()));
                view.setResumeName(primary.getName());
                view.setResume(primary.getContent());
            }
            loadCollections(view, user.getTenantId());
            loadShares(view, user.getTenantId());
            loadJobFairs(view, user.getTenantId());
            view.setCollectionCount(view.getCollections().size());
            view.setShareCount(view.getShares().size());
            view.setJobFairCount(view.getJobFairs().size());
        } finally {
            if (previousTenant == null) {
                TenantContext.clear();
            } else {
                TenantContext.set(previousTenant);
            }
        }
        return view;
    }

    private void loadCollections(PublicProfileVO view, String tenantId) {
        LocalDateTime now = LocalDateTime.now();
        List<ShareLink> links = shareLinkMapper.selectList(Wrappers.<ShareLink>lambdaQuery()
                .eq(ShareLink::getTenantId, tenantId)
                .eq(ShareLink::getShareType, ShareLink.TYPE_COLLECTION)
                .eq(ShareLink::getIsPublic, true)
                .eq(ShareLink::getEnabled, true)
                .and(w -> w.isNull(ShareLink::getStartAt).or().le(ShareLink::getStartAt, now))
                .and(w -> w.isNull(ShareLink::getEndAt).or().ge(ShareLink::getEndAt, now))
                .orderByDesc(ShareLink::getCreatedAt));
        for (ShareLink link : links) {
            PublicProfileVO.PublicCollectionVO item = new PublicProfileVO.PublicCollectionVO();
            item.setId(link.getId());
            item.setName(link.getName());
            item.setShareUuid(link.getShareUuid());
            item.setUpdatedAt(link.getUpdatedAt());
            Long count = collectionItemMapper.selectCount(Wrappers.<ApplicationCollectionItem>lambdaQuery()
                    .eq(ApplicationCollectionItem::getCollectionId, link.getId()));
            item.setItemCount(count == null ? 0 : count.intValue());
            view.getCollections().add(item);
        }
    }

    private void loadShares(PublicProfileVO view, String tenantId) {
        LocalDateTime now = LocalDateTime.now();
        List<ShareLink> links = shareLinkMapper.selectList(Wrappers.<ShareLink>lambdaQuery()
                .eq(ShareLink::getTenantId, tenantId)
                .and(w -> w.eq(ShareLink::getShareType, ShareLink.TYPE_APPLICATION)
                        .or().isNull(ShareLink::getShareType))
                .eq(ShareLink::getIsPublic, true)
                .eq(ShareLink::getEnabled, true)
                .isNotNull(ShareLink::getApplicationId)
                .and(w -> w.isNull(ShareLink::getStartAt).or().le(ShareLink::getStartAt, now))
                .and(w -> w.isNull(ShareLink::getEndAt).or().ge(ShareLink::getEndAt, now))
                .orderByDesc(ShareLink::getCreatedAt));
        for (ShareLink link : links) {
            ApplicationRecord application = applicationMapper.selectById(link.getApplicationId());
            if (application == null) {
                continue;
            }
            PublicProfileVO.PublicShareVO item = new PublicProfileVO.PublicShareVO();
            item.setShareUuid(link.getShareUuid());
            item.setCompanyName(application.getCompanyName());
            item.setPosition(application.getPosition());
            item.setStatus(application.getStatus());
            item.setCategory(application.getCategory());
            item.setYear(application.getApplyYear());
            item.setAppliedAt(application.getAppliedAt());
            view.getShares().add(item);
        }
    }

    private void loadJobFairs(PublicProfileVO view, String tenantId) {
        LocalDateTime now = LocalDateTime.now();
        List<JobFairShare> shares = jobFairShareMapper.selectList(
                Wrappers.<JobFairShare>lambdaQuery()
                        .eq(JobFairShare::getTenantId, tenantId)
                        .eq(JobFairShare::getIsPublic, true)
                        .eq(JobFairShare::getEnabled, true)
                        .le(JobFairShare::getStartAt, now)
                        .ge(JobFairShare::getEndAt, now)
                        .orderByDesc(JobFairShare::getCreatedAt));
        for (JobFairShare share : shares) {
            JobFair fair = jobFairMapper.selectById(share.getJobFairId());
            if (fair == null || JobFair.TYPE_PRIVATE.equals(fair.getType())) {
                continue;
            }
            PublicProfileVO.PublicJobFairVO item = new PublicProfileVO.PublicJobFairVO();
            item.setId(fair.getId());
            item.setName(fair.getName());
            item.setLocation(String.join(" · ", nonBlank(fair.getProvince(), fair.getCity(),
                    fair.getDistrict(), fair.getAddress())));
            item.setCompanyCount(fair.getCompanyCount());
            item.setStartAt(fair.getStartAt());
            item.setEndAt(fair.getEndAt());
            item.setShareUuid(share.getShareUuid());
            view.getJobFairs().add(item);
        }
    }

    private List<String> nonBlank(String... values) {
        List<String> result = new java.util.ArrayList<>();
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                result.add(value);
            }
        }
        return result;
    }

    private String resolveAccountStatus(SysUser user) {
        if ("CANCELLED".equalsIgnoreCase(user.getStatus())
                || Boolean.FALSE.equals(user.getEnabled())) {
            return "CANCELLED";
        }
        if ("BANNED".equalsIgnoreCase(user.getStatus()) || banService.isBanned(user)) {
            return "BANNED";
        }
        return "NORMAL";
    }

    private String accountStatusMessage(SysUser user, String accountStatus) {
        if ("BANNED".equals(accountStatus)) {
            return "该账号已被封禁，无法查看公开内容";
        }
        return "该账号已注销，无法查看公开内容";
    }

    /**
     * 访客可见的简历需要去掉联系方式与证件信息，避免公开主页泄露隐私。
     * 本人预览时不做裁剪。
     */
    private Object sanitizeResume(Object content) {
        JsonNode root = JsonUtils.mapper().valueToTree(content);
        if (root == null || !root.isObject()) {
            return content;
        }
        JsonNode copy = root.deepCopy();
        if (copy.get("basic") instanceof ObjectNode basic) {
            List.of("phone", "email", "idType", "idNumber", "emergencyName",
                    "emergencyPhone", "wechat", "qq", "currentAddress", "mailingAddress")
                    .forEach(basic::remove);
        }
        if (copy.get("family") instanceof ArrayNode family) {
            family.forEach(item -> {
                if (item instanceof ObjectNode object) {
                    object.remove("phone");
                }
            });
        }
        if (copy.get("work") instanceof ArrayNode work) {
            work.forEach(item -> {
                if (item instanceof ObjectNode object) {
                    object.remove("refContact");
                }
            });
        }
        return JsonUtils.mapper().convertValue(copy, Object.class);
    }
}
