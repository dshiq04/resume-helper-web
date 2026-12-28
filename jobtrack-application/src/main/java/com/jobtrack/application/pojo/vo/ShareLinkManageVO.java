package com.jobtrack.application.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 本人端「投递分享」管理页列表项：
 * 链接信息 + 投递摘要 + 赞/踩（Redis+MySQL 合并）与评论计数。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "分享管理列表项：GET /api/share-links 返回，继承 ShareLinkVO 全部链接配置，"
        + "赞/踩覆盖为 MySQL+Redis 实时合并值，另附投递（或投递集）摘要与评论条数，按创建时间倒序")
public class ShareLinkManageVO extends ShareLinkVO {

    /** 所属投递摘要；投递集分享时 companyName 为投递集名称。 */
    @Schema(description = "摘要标题：单条投递分享为公司名，投递集分享为投递集名称；"
            + "关联投递已移入回收站等场景下为空",
            accessMode = Schema.AccessMode.READ_ONLY, example = "字节跳动")
    private String companyName;

    @Schema(description = "投递岗位名称（投递集分享时同样填投递集名称）",
            accessMode = Schema.AccessMode.READ_ONLY, example = "后端开发工程师")
    private String position;

    @Schema(description = "投递所属年度（apply_year），仅单条投递分享有值",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2027")
    private Integer year;

    @Schema(description = "投递当前招聘类型：spring 春招 / autumn 秋招 / internship 实习 / social 社招",
            allowableValues = {"spring", "autumn", "internship", "social"},
            accessMode = Schema.AccessMode.READ_ONLY, example = "autumn")
    private String category;

    @Schema(description = "投递当前状态：pending 待投递 / screening 初筛 / written 笔试 / interview 面试 "
            + "/ offer Offer / rejected 淘汰",
            allowableValues = {"pending", "screening", "written", "interview", "offer", "rejected"},
            accessMode = Schema.AccessMode.READ_ONLY, example = "interview")
    private String status;

    /** 投递集摘要（仅 shareType = collection 时有值）。 */
    @Schema(description = "投递集名称，仅 shareType = collection 时有值",
            accessMode = Schema.AccessMode.READ_ONLY, example = "大厂后端投递集")
    private String collectionName;

    @Schema(description = "投递集名称（与 collectionName 相同，供通用摘要展示）",
            accessMode = Schema.AccessMode.READ_ONLY, example = "大厂后端投递集")
    private String name;

    @Schema(description = "投递集内投递条数，仅投递集分享有值；投递集不存在时为 0",
            accessMode = Schema.AccessMode.READ_ONLY, example = "12")
    private Long collectionItemCount;

    /** 评论条数（含回复，不含已删除）。 */
    @Schema(description = "有效评论条数：含回复、不含已删除（enabled=false）的评论",
            accessMode = Schema.AccessMode.READ_ONLY, example = "5")
    private long commentCount;
}
