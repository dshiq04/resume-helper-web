package com.jobtrack.application.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 招聘会公开页发表评论请求。
 *
 * <p>匿名评论必须填写昵称；非匿名评论需要登录态。</p>
 */
@Data
@Schema(description = "招聘会公开页评论：POST /api/job-fair-share/{uuid}/comments 的请求体")
public class JobFairCommentDTO {

    @Schema(description = "评论正文，必填，最长 1000 字符",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "现场可以直接投简历，流程很快")
    @NotBlank(message = "请输入评论内容")
    @Size(max = 1000, message = "评论不能超过 1000 个字符")
    private String content;

    @Schema(description = "父评论 ID，选填；留空表示顶级评论", example = "1853216789901234590")
    private String parentId;

    @Schema(description = "匿名评论昵称：anonymous=true 时必填，最长 64 字符", example = "求职的小张")
    @Size(max = 64, message = "昵称不能超过 64 个字符")
    private String nickname;

    @Schema(description = "匿名评论联系方式，选填，最长 128 字符", example = "wechat: abc_123")
    @Size(max = 128, message = "联系方式不能超过 128 个字符")
    private String contact;

    @Schema(description = "是否匿名评论，默认 false；true 时链接必须开启匿名评论", example = "false")
    private Boolean anonymous;
}
