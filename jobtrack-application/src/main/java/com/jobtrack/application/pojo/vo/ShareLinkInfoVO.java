package com.jobtrack.application.pojo.vo;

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
    private String applicationId;
    private String shareUuid;
    private Boolean isPublic;
    private String password;
    private String companyName;
    private String position;

    public static ShareLinkInfoVO of(ShareLink link, ApplicationRecord record) {
        ShareLinkInfoVO vo = new ShareLinkInfoVO();
        vo.setId(link.getId());
        vo.setApplicationId(link.getApplicationId());
        vo.setShareUuid(link.getShareUuid());
        vo.setIsPublic(link.getIsPublic());
        vo.setPassword(link.getPassword());
        if (record != null) {
            vo.setCompanyName(record.getCompanyName());
            vo.setPosition(record.getPosition());
        }
        return vo;
    }
}
