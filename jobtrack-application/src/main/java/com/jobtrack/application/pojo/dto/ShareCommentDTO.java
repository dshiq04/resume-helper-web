package com.jobtrack.application.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 分享页评论请求：匿名评论必须提供昵称；非匿名评论需要登录态。
 */
@Data
@Schema(description = "分享页发表评论：POST /api/share/{uuid}/comments 的请求体；"
        + "评论前会先校验链接有效与评论开关，匿名评论必须提供昵称，非匿名评论需要登录")
public class ShareCommentDTO {

    @Schema(description = "评论内容，必填，服务端去首尾空格后落库，最长 1000 字",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "这个岗位的面试流程大概多久？")
    @NotBlank(message = "请输入评论内容")
    @Size(max = 1000, message = "评论内容不能超过 1000 字")
    private String content;

    /** 父评论 ID，为空表示顶级评论。 */
    @Schema(description = "父评论编号，选填：留空即顶级评论；必须是同一分享链接下仍启用的评论，"
            + "否则返回「回复的评论不存在」", example = "1853216789901234570")
    private String parentId;

    /** 是否匿名评论。 */
    @Schema(description = "是否匿名评论：true 时不落评论者用户 ID，仅记录昵称与联系方式，"
            + "并要求链接已开放匿名评论否则 403；false（默认）需要登录，未登录返回 401",
            allowableValues = {"true", "false"}, example = "false")
    private Boolean anonymous;

    /** 匿名评论时展示的昵称（必填）。 */
    @Schema(description = "匿名评论展示的昵称，选填但 anonymous=true 时必填（空白返回「匿名评论请填写昵称」），"
            + "最长 64 字；实名评论忽略该字段，取账号昵称或用户名", example = "求职中的路人")
    @Size(max = 64, message = "昵称不能超过 64 字")
    private String nickname;

    /** 匿名评论时的联系方式（选填，仅链接创建者可见）。 */
    @Schema(description = "匿名评论留下的联系方式，选填，最长 128 字；只在本人端链接详情中返回给创建者，"
            + "公开分享页的评论列表不返回该值", example = "wechat: abc_123")
    @Size(max = 128, message = "联系方式不能超过 128 字")
    private String contact;
}
