package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.ApplicationCollection;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 本人端投递集视图：基本信息 + 对外分享链接。
 */
@Data
@Schema(description = "投递集：把多条投递聚合成一个可分享集合的本人端视图，"
        + "含基本信息、访问规则与对应的对外分享链接，用于投递集的生成、列表、详情与修改接口")
public class ApplicationCollectionVO {

    @Schema(description = "投递集 ID，子项分页与移除投递都使用它", example = "1853216789901234569")
    private String id;

    @Schema(description = "投递集名称，服务端去首尾空格后最长 128 字符", example = "2027 届后端投递进度")
    private String name;

    @Schema(description = "关联分享记录的 ID（share_link 主键）；分享记录缺失时为空",
            example = "1853216789901234571", accessMode = Schema.AccessMode.READ_ONLY)
    private String shareLinkId;

    @Schema(description = "对外分享地址中的 UUID，公开接口 /api/share/{uuid} 的路径参数；"
            + "由服务端随机生成，分享记录缺失时为空",
            example = "8f2f1c0a-3b6d-4e5f-9a7b-1c2d3e4f5a6b", accessMode = Schema.AccessMode.READ_ONLY)
    private String shareUuid;

    @Schema(description = "是否公开访问：true 任何拿到链接的人都可查看，false 需输入访问密码",
            example = "false")
    private Boolean isPublic;

    @Schema(description = "非公开投递集的访问密码，明文保存、最多 6 位，仅回显给本人用于分享提示；"
            + "isPublic 为 true 时为空", example = "8231")
    private String password;

    @Schema(description = "是否允许访客评论", example = "true")
    private Boolean allowComment;

    @Schema(description = "是否允许匿名评论；服务端要求开启前必须已开启评论", example = "false")
    private Boolean allowAnonymousComment;

    @Schema(description = "投递集是否启用：生成时固定为 true，修改基本信息不会改动它；"
            + "对外能否访问以关联分享记录的启用状态为准", example = "true")
    private Boolean enabled;

    @Schema(description = "分享有效期开始时间，服务器时区的 ISO-8601，必填且必须早于结束时间",
            example = "2026-12-01T00:00:00")
    private LocalDateTime startAt;

    @Schema(description = "分享有效期结束时间，服务器时区的 ISO-8601，必须晚于开始时间",
            example = "2027-01-31T23:59:59")
    private LocalDateTime endAt;

    @Schema(description = "投递集内的投递条数：由服务端统计子表行数得到（生成投递集时按本次提交的条数返回）；"
            + "同一投递在集内只允许出现一次，最小为 2",
            example = "8", accessMode = Schema.AccessMode.READ_ONLY)
    private long itemCount;

    @Schema(description = "累计点赞数，来自投递集表的冗余计数，为空时按 0 返回",
            example = "12", accessMode = Schema.AccessMode.READ_ONLY)
    private Long totalLikes;

    @Schema(description = "累计点踩数，来自投递集表的冗余计数，为空时按 0 返回",
            example = "1", accessMode = Schema.AccessMode.READ_ONLY)
    private Long totalDislikes;

    @Schema(description = "创建时间，由 MyBatis-Plus 自动填充",
            example = "2026-11-20T09:30:00", accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime createdAt;

    @Schema(description = "最后修改时间，每次更新自动刷新",
            example = "2026-12-01T08:20:00", accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime updatedAt;

    public static ApplicationCollectionVO of(ApplicationCollection collection,
                                             String shareLinkId, String shareUuid, long itemCount) {
        ApplicationCollectionVO vo = new ApplicationCollectionVO();
        vo.setId(collection.getId());
        vo.setName(collection.getName());
        vo.setShareLinkId(shareLinkId);
        vo.setShareUuid(shareUuid);
        vo.setIsPublic(collection.getIsPublic());
        vo.setPassword(collection.getPassword());
        vo.setAllowComment(collection.getAllowComment());
        vo.setAllowAnonymousComment(collection.getAllowAnonymousComment());
        vo.setEnabled(collection.getEnabled());
        vo.setStartAt(collection.getStartAt());
        vo.setEndAt(collection.getEndAt());
        vo.setItemCount(itemCount);
        vo.setTotalLikes(collection.getTotalLikes() == null ? 0L : collection.getTotalLikes());
        vo.setTotalDislikes(
                collection.getTotalDislikes() == null ? 0L : collection.getTotalDislikes());
        vo.setCreatedAt(collection.getCreatedAt());
        vo.setUpdatedAt(collection.getUpdatedAt());
        return vo;
    }
}
