package com.jobtrack.application.pojo.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * 本人端分享链接详情：链接信息 + 评论树（含点赞/踩人员名单）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ShareLinkDetailVO extends SharedLinkVO {

    private List<SharedCommentVO> comments;
}
