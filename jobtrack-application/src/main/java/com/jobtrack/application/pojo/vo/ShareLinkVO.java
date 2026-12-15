package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.ShareLink;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 本人端分享链接视图（列表 / 详情通用字段）。
 */
@Data
@Schema(description = "本人端分享链接视图（基类）：POST 新建、PUT 修改返回的链接本体，"
        + "以及按投递查链接列表的响应；管理列表 ShareLinkManageVO 与详情 ShareLinkDetailVO 继承复用这些字段")
public class ShareLinkVO {

    @Schema(description = "分享记录编号（share_link.id），访客点赞/踩时作为链接反应的定位目标",
            accessMode = Schema.AccessMode.READ_ONLY, example = "1853216789901234567")
    private String id;
    /** application / collection。 */
    @Schema(description = "分享对象类型：application 单条投递 / collection 投递集，历史数据为空时按 "
            + "application 返回",
            allowableValues = {"application", "collection"}, example = "application")
    private String shareType;

    @Schema(description = "关联的投递记录编号：单条投递分享时有值，投递集分享时为空",
            example = "1853216789901234560")
    private String applicationId;

    @Schema(description = "关联的投递集编号（即投递集自身的 share_link.id，与 id 相同）："
            + "投递集分享时有值，单条投递分享时为空",
            example = "1853216789901234561")
    private String collectionId;

    @Schema(description = "对外唯一标识（UUID）：分享页路由 /resume-detail/{shareUuid}，"
            + "真实投递编号不暴露给访客；修改/关闭/删除接口也按它定位",
            accessMode = Schema.AccessMode.READ_ONLY,
            example = "3f2b8c1a-9d4e-4f6a-b7c8-1e2f3a4b5c6d")
    private String shareUuid;

    @Schema(description = "是否公开可见：true 任何拿到地址的人可直接访问；false 必须输入访问密码",
            example = "true")
    private Boolean isPublic;

    /** 未公开链接的访问密码（仅本人端返回，用于编辑与复制带密码的链接）。 */
    @Schema(description = "未公开链接的访问密码，明文保存、最长 6 位、区分大小写；仅本人端返回，"
            + "用于回显编辑与复制带密码链接；公开链接为 null", example = "823791")
    private String password;

    @Schema(description = "是否开放评论：false 时分享页评论列表返回空、发表评论被拒绝", example = "true")
    private Boolean allowComment;

    @Schema(description = "是否允许匿名评论：false 时未登录访客必须登录后才能评论", example = "false")
    private Boolean allowAnonymousComment;

    @Schema(description = "启用开关：关闭（软删除）后分享页立即失效；仅已关闭的链接允许硬删除",
            example = "true")
    private Boolean enabled;

    @Schema(description = "限时开放起始时间，服务器时区的 ISO-8601；为空不限制，未到时间访客看到"
            + "「尚未生效」", example = "2026-12-01T00:00:00")
    private LocalDateTime startAt;

    @Schema(description = "限时开放结束时间，必须晚于起始时间；为空不限制，过期后访客看到「已过期」",
            example = "2026-12-31T23:59:59")
    private LocalDateTime endAt;

    @Schema(description = "累计点赞：基类视图取 share_link 总数列（月度合并任务回写，可能滞后于实时值），"
            + "新建返回 0；管理列表 ShareLinkManageVO 中覆盖为 MySQL+Redis 合并的实时值",
            accessMode = Schema.AccessMode.READ_ONLY, example = "12")
    private Long totalLikes;

    @Schema(description = "累计点踩：口径与 totalLikes 相同",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2")
    private Long totalDislikes;

    @Schema(description = "链接创建时间，服务器时区的 ISO-8601",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-11-20T09:15:00")
    private LocalDateTime createdAt;

    public static ShareLinkVO of(ShareLink link) {
        ShareLinkVO vo = new ShareLinkVO();
        vo.setId(link.getId());
        vo.setShareType(link.getShareType() == null
                ? ShareLink.TYPE_APPLICATION : link.getShareType());
        vo.setApplicationId(link.getApplicationId());
        vo.setCollectionId(ShareLink.TYPE_COLLECTION.equals(link.getShareType())
                ? link.getId() : null);
        vo.setShareUuid(link.getShareUuid());
        vo.setIsPublic(link.getIsPublic());
        vo.setPassword(link.getPassword());
        vo.setAllowComment(link.getAllowComment());
        vo.setAllowAnonymousComment(link.getAllowAnonymousComment());
        vo.setEnabled(link.getEnabled());
        vo.setStartAt(link.getStartAt());
        vo.setEndAt(link.getEndAt());
        vo.setTotalLikes(link.getTotalLikes() == null ? 0 : link.getTotalLikes());
        vo.setTotalDislikes(link.getTotalDislikes() == null ? 0 : link.getTotalDislikes());
        vo.setCreatedAt(link.getCreatedAt());
        return vo;
    }
}
