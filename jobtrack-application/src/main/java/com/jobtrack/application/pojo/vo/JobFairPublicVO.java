package com.jobtrack.application.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 招聘会公开页视图：招聘会基本信息 + 意向企业 + 评论设置与评论列表。
 *
 * <p>只读内容：不包含请求标识、租户、密码等私有字段；前端不提供任何修改入口。</p>
 */
@Data
@Schema(description = "招聘会公开页视图：访客通过分享 UUID 只读查看招聘会、意向企业与评论")
public class JobFairPublicVO {

    @Schema(description = "招聘会基本信息与意向企业；status 由服务端按当前时间计算")
    private JobFairVO jobFair;

    @Schema(description = "是否允许评论", example = "true")
    private Boolean allowComment;

    @Schema(description = "是否允许匿名评论", example = "false")
    private Boolean allowAnonymousComment;

    @Schema(description = "链接有效期开始时间", example = "2026-12-01T00:00:00")
    private LocalDateTime startAt;

    @Schema(description = "链接有效期结束时间", example = "2027-01-31T23:59:59")
    private LocalDateTime endAt;

    @Schema(description = "评论列表，按时间正序；未开放评论时为空数组")
    private List<JobFairCommentVO> comments;
}
