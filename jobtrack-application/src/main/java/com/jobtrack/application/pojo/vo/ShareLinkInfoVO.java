package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.ApplicationCollection;
import com.jobtrack.application.pojo.po.ApplicationRecord;
import com.jobtrack.application.pojo.po.ShareLink;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 分享操作弹窗所需信息：由分享记录 ID 校验后返回。
 * 前端根据 shareUuid 生成对外地址，并展示二维码与访问密码。
 */
@Data
@Schema(description = "分享弹窗素材：GET /api/share-links/{id}/share-info 依次校验分享记录、"
        + "关联投递/投递集与未公开密码后返回，供前端拼接对外地址、生成二维码并展示访问密码")
public class ShareLinkInfoVO {

    @Schema(description = "分享记录编号（share_link.id），即本接口入参",
            accessMode = Schema.AccessMode.READ_ONLY, example = "1853216789901234567")
    private String id;

    @Schema(description = "分享对象类型：application 单条投递 / collection 投递集，未设置时按 "
            + "application 返回",
            allowableValues = {"application", "collection"},
            accessMode = Schema.AccessMode.READ_ONLY, example = "application")
    private String shareType;

    @Schema(description = "关联的投递记录编号，单条投递分享时有值",
            accessMode = Schema.AccessMode.READ_ONLY, example = "1853216789901234560")
    private String applicationId;

    @Schema(description = "关联的投递集编号，投递集分享时有值",
            accessMode = Schema.AccessMode.READ_ONLY, example = "1853216789901234561")
    private String collectionId;

    @Schema(description = "对外唯一标识（UUID）：前端据此生成分享地址 /resume-detail/{shareUuid} "
            + "并绘制二维码", accessMode = Schema.AccessMode.READ_ONLY,
            example = "3f2b8c1a-9d4e-4f6a-b7c8-1e2f3a4b5c6d")
    private String shareUuid;

    @Schema(description = "是否公开可见；false 表示访客需输入下方密码（校验保证此时密码已设置且不超过 6 位）",
            accessMode = Schema.AccessMode.READ_ONLY, example = "false")
    private Boolean isPublic;

    @Schema(description = "访问密码明文，最长 6 位、区分大小写，仅本人端弹窗展示与复制用；公开链接为 null",
            accessMode = Schema.AccessMode.READ_ONLY, example = "823791")
    private String password;

    @Schema(description = "弹窗展示标题：单条投递分享为公司名；投递集分享时填投递集名称（与 position "
            + "相同，兼容单条模板）", accessMode = Schema.AccessMode.READ_ONLY, example = "字节跳动")
    private String companyName;

    @Schema(description = "投递岗位名称（单条投递分享）；投递集分享时为投递集名称",
            accessMode = Schema.AccessMode.READ_ONLY, example = "后端开发工程师")
    private String position;

    @Schema(description = "投递集名称，仅 shareType = collection 时有值",
            accessMode = Schema.AccessMode.READ_ONLY, example = "大厂后端投递集")
    private String collectionName;

    @Schema(description = "投递集内投递条数，仅 shareType = collection 时有值",
            accessMode = Schema.AccessMode.READ_ONLY, example = "12")
    private Long collectionItemCount;

    public static ShareLinkInfoVO of(ShareLink link, ApplicationRecord record) {
        ShareLinkInfoVO vo = base(link);
        if (record != null) {
            vo.setCompanyName(record.getCompanyName());
            vo.setPosition(record.getPosition());
        }
        return vo;
    }

    public static ShareLinkInfoVO ofCollection(ShareLink link, ApplicationCollection collection,
                                               long itemCount) {
        ShareLinkInfoVO vo = base(link);
        if (collection != null) {
            vo.setCollectionName(collection.getName());
            vo.setCompanyName(collection.getName());
            vo.setPosition(collection.getName());
        }
        vo.setCollectionItemCount(itemCount);
        return vo;
    }

    private static ShareLinkInfoVO base(ShareLink link) {
        ShareLinkInfoVO vo = new ShareLinkInfoVO();
        vo.setId(link.getId());
        vo.setShareType(link.getShareType() == null
                ? ShareLink.TYPE_APPLICATION : link.getShareType());
        vo.setApplicationId(link.getApplicationId());
        vo.setCollectionId(link.getCollectionId());
        vo.setShareUuid(link.getShareUuid());
        vo.setIsPublic(link.getIsPublic());
        vo.setPassword(link.getPassword());
        return vo;
    }
}
