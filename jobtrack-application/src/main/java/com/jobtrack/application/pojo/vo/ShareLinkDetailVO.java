package com.jobtrack.application.pojo.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * 本人端分享链接详情：链接信息 + 评论树（含赞/踩数量与匿名联系方式）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ShareLinkDetailVO extends ShareLinkVO {

    private List<SharedCommentVO> comments;
}
