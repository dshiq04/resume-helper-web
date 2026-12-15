package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.CommentRecord;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 分享页评论视图。
 *
 * <p>对外只暴露展示字段：昵称、头像、内容、时间、赞/踩数量、匿名标记；
 * 不返回任何点赞/踩用户 ID，本人端详情额外返回匿名联系方式。</p>
 */
@Data
@Schema(description = "分享页评论节点：访客端评论树（GET /api/share/{uuid}/comments 与发表评论响应）"
        + "及本人端详情复用；不返回评论者用户编号和赞踩名单，匿名联系方式仅本人端详情可见")
public class SharedCommentVO {

    @Schema(description = "评论编号（雪花算法字符串）：回复与评论赞踩接口按它定位目标",
            accessMode = Schema.AccessMode.READ_ONLY, example = "1853216789901234572")
    private String id;

    @Schema(description = "父评论编号：为空表示顶级评论，非空表示挂在父节点 children 下的回复",
            accessMode = Schema.AccessMode.READ_ONLY, example = "1853216789901234572")
    private String parentId;

    @Schema(description = "展示昵称：登录用户取账号昵称/用户名，匿名评论为访客自行填写的昵称",
            accessMode = Schema.AccessMode.READ_ONLY, example = "小明")
    private String nickname;

    @Schema(description = "评论正文（已去除首尾空白）",
            accessMode = Schema.AccessMode.READ_ONLY, example = "面试官很nice，流程很快")
    private String content;

    @Schema(description = "发表评论时间，服务器时区 ISO-8601；同级评论按它升序",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-12-02T20:30:00")
    private LocalDateTime createdAt;

    @Schema(description = "点赞数：MySQL 明细 + Redis 未合并成员的去重计数，不返回点赞用户名单",
            accessMode = Schema.AccessMode.READ_ONLY, example = "3")
    private long likes;

    @Schema(description = "点踩数，口径同 likes",
            accessMode = Schema.AccessMode.READ_ONLY, example = "0")
    private long dislikes;

    /** 是否匿名评论（登录用户评论为 false）。 */
    @Schema(description = "是否匿名评论：评论者无登录用户编号时为 true",
            accessMode = Schema.AccessMode.READ_ONLY, example = "false")
    private Boolean anonymous;

    /** 登录评论者的头像地址；匿名评论或未设置头像时为 null（前端显示占位头像）。 */
    @Schema(description = "评论者头像地址，按评论编号读取（避免暴露评论者用户编号）；"
            + "匿名评论或未设置头像时为 null，前端显示占位头像",
            accessMode = Schema.AccessMode.READ_ONLY, example = "/api/share/comments/1853216789901234572/avatar")
    private String avatarUrl;

    /** 分享页：当前访问者已点赞（true 时按钮高亮，再次点击为取消）。 */
    @Schema(description = "分享页：当前访问者（登录身份或 visitorId）是否已点赞本条评论，"
            + "true 时按钮高亮、再次点击取消；访问者无身份或本人端详情时不返回",
            accessMode = Schema.AccessMode.READ_ONLY, example = "false")
    private Boolean liked;

    /** 分享页：当前访问者已点踩。 */
    @Schema(description = "分享页：当前访问者是否已点踩本条评论，与 liked 互斥",
            accessMode = Schema.AccessMode.READ_ONLY, example = "false")
    private Boolean disliked;

    /** 本人端：匿名评论的联系方式。 */
    @Schema(description = "匿名评论者填写的联系方式：仅本人端链接详情返回，访客端一律隐藏",
            accessMode = Schema.AccessMode.READ_ONLY, example = "wx: hello_2027")
    private String contact;

    /** 子回复（按时间升序）。 */
    @Schema(description = "子回复列表，按发表时间的层级嵌套（回复的回复继续挂在回复下），时间升序；"
            + "无回复时为空数组", accessMode = Schema.AccessMode.READ_ONLY)
    private List<SharedCommentVO> children = new ArrayList<>();

    public static SharedCommentVO of(CommentRecord comment) {
        SharedCommentVO vo = new SharedCommentVO();
        vo.setId(comment.getId());
        vo.setParentId(comment.getParentId());
        vo.setNickname(comment.getNickname());
        vo.setContent(comment.getContent());
        vo.setCreatedAt(comment.getCreatedAt());
        vo.setLikes(comment.getLikes() == null ? 0 : comment.getLikes());
        vo.setDislikes(comment.getDislikes() == null ? 0 : comment.getDislikes());
        vo.setAnonymous(comment.getUserId() == null);
        return vo;
    }
}
