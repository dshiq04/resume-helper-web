package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.JobFairShare;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 招聘会公开链接设置（本人端）：包含分享 UUID、访问规则与密码。
 */
@Data
@Schema(description = "招聘会公开链接设置（本人端）：用于「查看链接」弹窗展示二维码、链接与密码，"
        + "也用于修改链接的有效期与评论设置")
public class JobFairShareVO {

    @Schema(description = "分享设置 ID", example = "1853216789901234590")
    private String id;

    @Schema(description = "所属招聘会 ID", example = "1853216789901234570")
    private String jobFairId;

    @Schema(description = "对外分享地址中的 UUID，公开页路径为 /job-fair-share/{shareUuid}",
            example = "5d7e9f1a-2b3c-4d5e-8f90-1a2b3c4d5e6f")
    private String shareUuid;

    @Schema(description = "是否公开访问", example = "false")
    private Boolean isPublic;

    @Schema(description = "未公开链接的访问密码，仅本人可见；公开时为空", example = "8231")
    private String password;

    @Schema(description = "是否允许评论", example = "true")
    private Boolean allowComment;

    @Schema(description = "是否允许匿名评论", example = "false")
    private Boolean allowAnonymousComment;

    @Schema(description = "链接是否启用", example = "true")
    private Boolean enabled;

    @Schema(description = "有效期开始时间", example = "2026-12-01T00:00:00")
    private LocalDateTime startAt;

    @Schema(description = "有效期结束时间", example = "2027-01-31T23:59:59")
    private LocalDateTime endAt;

    @Schema(description = "创建时间", example = "2026-12-01T09:30:00")
    private LocalDateTime createdAt;

    @Schema(description = "最后修改时间", example = "2026-12-05T18:12:00")
    private LocalDateTime updatedAt;

    public static JobFairShareVO of(JobFairShare share) {
        JobFairShareVO vo = new JobFairShareVO();
        vo.setId(share.getId());
        vo.setJobFairId(share.getJobFairId());
        vo.setShareUuid(share.getShareUuid());
        vo.setIsPublic(share.getIsPublic());
        vo.setPassword(share.getPassword());
        vo.setAllowComment(share.getAllowComment());
        vo.setAllowAnonymousComment(share.getAllowAnonymousComment());
        vo.setEnabled(share.getEnabled());
        vo.setStartAt(share.getStartAt());
        vo.setEndAt(share.getEndAt());
        vo.setCreatedAt(share.getCreatedAt());
        vo.setUpdatedAt(share.getUpdatedAt());
        return vo;
    }
}
