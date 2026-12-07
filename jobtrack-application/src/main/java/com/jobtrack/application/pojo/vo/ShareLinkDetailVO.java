package com.jobtrack.application.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * 本人端分享链接详情：链接信息 + 评论树（含赞/踩数量与匿名联系方式）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "本人端分享链接详情：GET /api/share-links/{uuid} 返回，继承 ShareLinkVO 链接配置，"
        + "额外携带完整评论树；每条评论含实时合并的赞/踩计数与仅本人可见的匿名联系方式")
public class ShareLinkDetailVO extends ShareLinkVO {

    @Schema(description = "评论树根节点列表（顶级评论），按创建时间升序；回复挂在各节点 children 下，"
            + "已删除的评论不返回；此处 liked/disliked 访客反应字段不填",
            accessMode = Schema.AccessMode.READ_ONLY)
    private List<SharedCommentVO> comments;
}
