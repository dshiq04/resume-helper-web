package com.jobtrack.application.service;

import com.jobtrack.application.pojo.dto.ShareLinkCreateDTO;
import com.jobtrack.application.pojo.dto.ShareLinkUpdateDTO;
import com.jobtrack.application.pojo.vo.ShareLinkDetailVO;
import com.jobtrack.application.pojo.vo.ShareLinkManageVO;
import com.jobtrack.application.pojo.vo.SharedLinkVO;

import java.util.List;

/**
 * 本人端分享链接管理：生成、列表、修改、停用与查看详情（含赞踩人员名单）。
 */
public interface ShareLinkService {

    /** 为指定投递生成分享链接；投递必须属于当前租户。 */
    SharedLinkVO create(Long applicationId, ShareLinkCreateDTO request);

    /** 指定投递的全部分享链接。 */
    List<SharedLinkVO> list(Long applicationId);

    /** 当前租户创建、管理的全部分享链接（含投递摘要与赞/踩/评论计数）。 */
    List<ShareLinkManageVO> listAll();

    /** 修改链接：限时范围、公开方式、评论与匿名评论开关、启用/关闭。 */
    SharedLinkVO update(String shareUuid, ShareLinkUpdateDTO request);

    /** 停用分享链接（软删除，历史链接地址立即失效）。 */
    void revoke(String shareUuid);

    /** 链接详情：评论树（含赞/踩人数与登录用户 ID 名单）。 */
    ShareLinkDetailVO detail(String shareUuid);
}
