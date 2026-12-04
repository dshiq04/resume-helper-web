package com.jobtrack.application.pojo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 分享页评论请求：匿名评论必须提供昵称；非匿名评论需要登录态。
 */
@Data
public class ShareCommentDTO {

    @NotBlank(message = "请输入评论内容")
    @Size(max = 1000, message = "评论内容不能超过 1000 字")
    private String content;

    /** 父评论 ID，为空表示顶级评论。 */
    private String parentId;

    /** 是否匿名评论。 */
    private Boolean anonymous;

    /** 匿名评论时展示的昵称（必填）。 */
    @Size(max = 64, message = "昵称不能超过 64 字")
    private String nickname;

    /** 匿名评论时的联系方式（选填，仅链接创建者可见）。 */
    @Size(max = 128, message = "联系方式不能超过 128 字")
    private String contact;
}
