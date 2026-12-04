package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.ApplicationRecord;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 分享页视图：链接信息 + 投递全部内容 + 状态时间线 + 链接赞/踩计数。
 *
 * <p>shareType = collection 时额外返回投递集名称与全部投递，
 * 前端在同一分享页内分页切换展示。</p>
 */
@Data
@Schema(description = "分享页访客视图：GET /api/share/{uuid} 对未登录访客返回的脱敏聚合，"
        + "含链接开关、合并赞踩计数、访问者本人反应与投递内容；不返回租户编号及任何评论者、"
        + "点赞者用户 ID，未公开链接需先通过验证码与密码门禁")
public class SharedApplicationViewVO {

    /** application / collection。 */
    @Schema(description = "分享对象类型：application 单条投递 / collection 投递集",
            allowableValues = {"application", "collection"},
            accessMode = Schema.AccessMode.READ_ONLY, example = "application")
    private String shareType;

    @Schema(description = "对外唯一标识（UUID），即访问地址中的 {uuid}",
            accessMode = Schema.AccessMode.READ_ONLY,
            example = "3f2b8c1a-9d4e-4f6a-b7c8-1e2f3a4b5c6d")
    private String shareUuid;

    /** 分享链接序号（share_link.id），前端点赞/踩时作为反应目标序号回传。 */
    @Schema(description = "分享链接序号（share_link.id）：提交点赞/踩时作为 targetType=link 的 "
            + "targetId 回传", accessMode = Schema.AccessMode.READ_ONLY, example = "1853216789901234567")
    private String linkId;

    @Schema(description = "链接是否开放评论：false 时评论列表为空且无法发表评论",
            accessMode = Schema.AccessMode.READ_ONLY, example = "true")
    private Boolean allowComment;

    @Schema(description = "链接是否允许匿名评论：false 时未登录访客须登录后评论",
            accessMode = Schema.AccessMode.READ_ONLY, example = "false")
    private Boolean allowAnonymousComment;

    @Schema(description = "链接是否允许赞/踩：当前服务端恒返回 true",
            accessMode = Schema.AccessMode.READ_ONLY, example = "true")
    private Boolean allowReaction;

    @Schema(description = "限时开放起始时间，服务器时区 ISO-8601；为空不限制，"
            + "接口仅在链接处于生效期内才会成功返回",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-12-01T00:00:00")
    private LocalDateTime startAt;

    @Schema(description = "限时开放结束时间，为空不限制；已过期链接访问被拒绝",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-12-31T23:59:59")
    private LocalDateTime endAt;

    /** 链接累计赞 / 踩（Redis + MySQL 合并）。 */
    @Schema(description = "链接累计点赞：MySQL 明细行 + Redis 未合并成员的去重合并计数",
            accessMode = Schema.AccessMode.READ_ONLY, example = "12")
    private long totalLikes;

    @Schema(description = "链接累计点踩，口径同 totalLikes",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2")
    private long totalDislikes;

    /** 当前访问者对链接的反应：liked / disliked 为 true 时按钮高亮，再次点击为取消。 */
    @Schema(description = "当前访问者是否已点赞本链接：按登录身份或 visitorId 识别，true 时按钮高亮，"
            + "再次点击取消；无任何身份时为 false",
            accessMode = Schema.AccessMode.READ_ONLY, example = "false")
    private Boolean liked;

    @Schema(description = "当前访问者是否已点踩本链接，与 liked 互斥",
            accessMode = Schema.AccessMode.READ_ONLY, example = "false")
    private Boolean disliked;

    /** 投递完整内容（与本人端详情一致，前端复用展示组件）。 */
    @Schema(description = "投递完整内容，与本人端详情一致但不含租户编号等内部字段；"
            + "投递集分享时填第一条投递以复用单条展示组件，空投递集为 null",
            accessMode = Schema.AccessMode.READ_ONLY)
    private ApplicationRecord application;

    /** 状态时间线。 */
    @Schema(description = "对应投递的状态时间线（含初筛停留天数等派生值）",
            accessMode = Schema.AccessMode.READ_ONLY)
    private HistoryVO history;

    /** 投递集分享：集名称与全部投递（按 sort_order 排序）。 */
    @Schema(description = "投递集名称，仅 shareType = collection 时有值",
            accessMode = Schema.AccessMode.READ_ONLY, example = "大厂后端投递集")
    private String collectionName;

    @Schema(description = "投递集内可展示的投递条数（已移入回收站的投递被跳过、不计入）",
            accessMode = Schema.AccessMode.READ_ONLY, example = "12")
    private Long collectionItemCount;

    @Schema(description = "投递集全部条目（含各条投递与时间线），按手动排序 sort_order 升序；"
            + "仅投递集分享有值，空集返回空数组", accessMode = Schema.AccessMode.READ_ONLY)
    private List<SharedCollectionItemVO> collectionItems;
}
