package com.jobtrack.application.service;

import com.jobtrack.application.pojo.dto.ShareLinkCreateDTO;
import com.jobtrack.application.pojo.dto.ShareLinkUpdateDTO;
import com.jobtrack.application.pojo.vo.ShareLinkDetailVO;
import com.jobtrack.application.pojo.vo.ShareLinkInfoVO;
import com.jobtrack.application.pojo.vo.ShareLinkManageVO;
import com.jobtrack.application.pojo.vo.ShareLinkVO;
import com.jobtrack.common.api.PageResult;

import java.util.List;

/**
 * 本人端分享链接管理：生成、列表、修改、停用与查看详情（含赞踩人员名单）。
 */
public interface ShareLinkService {

    /** 为指定投递生成分享链接；投递必须属于当前租户。requestId 来自请求头 X-Request-Id。 */
    ShareLinkVO create(String applicationId, ShareLinkCreateDTO request, String requestId);

    /** 指定投递的全部分享链接。 */
    List<ShareLinkVO> list(String applicationId);

    /**
     * 当前租户创建、管理的全部分享链接（含投递摘要与赞/踩/评论计数），分页返回。
     *
     * @param search 关键字：按企业名称 / 投递集名称分词搜索，可为空
     * @param status 启用状态筛选：enabled 启用中 / disabled 已关闭，可为空
     * @param type   分享类型筛选：application 投递分享 / collection 投递集，可为空
     */
    PageResult<ShareLinkManageVO> listAll(int page, int pageSize,
                                          String search, String status, String type);

    /** 修改链接：限时范围、公开方式、评论与匿名评论开关、启用/关闭。requestId 来自请求头 X-Request-Id。 */
    ShareLinkVO update(String shareUuid, ShareLinkUpdateDTO request, String requestId);

    /** 管理员代管修改链接：忽略“已开启链接禁止修改”的限制。 */
    ShareLinkVO updateAsAdmin(String shareUuid, ShareLinkUpdateDTO request, String requestId);

    /** 停用分享链接（软删除，历史链接地址立即失效）。requestId 来自请求头 X-Request-Id。 */
    void revoke(String shareUuid, String requestId);

    /**
     * 删除分享链接（硬删除）：连带删除评论与赞踩明细，并清理 Redis 中的
     * 门禁状态缓存与赞踩集合。
     *
     * <p>检查流程：① 链接存在（含归属校验）→ ② 关联投递存在 →
     * ③ 链接状态为已关闭；任一不通过直接抛异常终止。
     * 删除步骤受影响条数与预期不符时抛异常，由事务统一回滚。</p>
     */
    void delete(String shareUuid, String requestId);

    /** 管理员代管删除链接：忽略“必须先关闭才能删除”的限制，仍级联清理评论、赞踩与投递集子项。 */
    void deleteAsAdmin(String shareUuid, String requestId);

    /** 批量关闭分享链接：单事务执行，同一 requestId 整体幂等。 */
    java.util.Map<String, Object> batchRevoke(List<String> uuids, String requestId);

    /** 批量重新开启分享链接：单事务执行，未公开且缺少密码的链接会被拒绝并整体回滚。 */
    java.util.Map<String, Object> batchReopen(List<String> uuids, String requestId);

    /** 批量删除分享链接：单事务执行，任一链接仍启用或不存在时整体回滚。 */
    java.util.Map<String, Object> batchDelete(List<String> uuids, String requestId);

    /** 管理员代管批量删除：忽略启用状态限制，级联清理关联数据。 */
    java.util.Map<String, Object> batchDeleteAsAdmin(List<String> uuids, String requestId);

    /** 链接详情：评论树（含赞/踩人数与登录用户 ID 名单）。 */
    ShareLinkDetailVO detail(String shareUuid);

    /**
     * 分享操作弹窗信息：按分享记录 ID 校验分享记录、投递记录与未公开密码，
     * 全部通过后返回前端生成二维码/分享地址所需内容。
     */
    ShareLinkInfoVO info(String id);
}
