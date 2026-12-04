package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.ApplicationCollection;
import com.jobtrack.application.pojo.po.ApplicationRecord;
import com.jobtrack.application.pojo.po.ShareLink;
import lombok.Data;

/**
 * 分享操作弹窗所需信息：由分享记录 ID 校验后返回。
 * 前端根据 shareUuid 生成对外地址，并展示二维码与访问密码。
 */
@Data
public class ShareLinkInfoVO {

    private String id;
    private String shareType;
    private String applicationId;
    private String collectionId;
    private String shareUuid;
    private Boolean isPublic;
    private String password;
    private String companyName;
    private String position;
    private String collectionName;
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
