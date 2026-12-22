package com.jobtrack.application.service;

import com.jobtrack.application.pojo.dto.JobFairCommentDTO;
import com.jobtrack.application.pojo.dto.JobFairReactionDTO;
import com.jobtrack.application.pojo.dto.JobFairShareSettingsDTO;
import com.jobtrack.application.pojo.dto.PrivateJobFairCreateDTO;
import com.jobtrack.application.pojo.vo.JobFairCommentVO;
import com.jobtrack.application.pojo.vo.JobFairPublicVO;
import com.jobtrack.application.pojo.vo.JobFairShareVO;
import com.jobtrack.system.service.AvatarService;

/**
 * 招聘会公开链接与公开评论。
 *
 * <p>公开链接独立于投递分享的 share_link：设置保存在 job_fair_share，
 * 评论统一保存在 comment_record（target_type = job_fair）。访客只能只读查看招聘会内容，不能修改任何业务数据。</p>
 */
public interface JobFairShareService {

    /** 生成或修改招聘会公开链接；requestId 来自请求头 X-Request-Id。 */
    JobFairShareVO save(String jobFairId, JobFairShareSettingsDTO request, String requestId);

    /** 查询本人招聘会公开链接设置；尚未生成时返回 null。 */
    JobFairShareVO get(String jobFairId);

    /** 开启 / 关闭招聘会公开链接；关闭后公开页立即失效。requestId 来自请求头 X-Request-Id。 */
    JobFairShareVO setEnabled(String jobFairId, boolean enabled, String requestId);

    /** 公开页：按 shareUuid 校验有效期与密码后返回只读内容与评论。 */
    JobFairPublicVO view(String shareUuid, String visitorId, String password);

    /** 公开页：发表评论（实名需登录，匿名需链接开启匿名评论）。 */
    JobFairCommentVO addComment(String shareUuid, JobFairCommentDTO request, String password);

    /** 公开页：对评论点赞 / 点踩，Redis 记录明细并同步数据库计数。 */
    JobFairCommentVO react(String shareUuid, String commentId, JobFairReactionDTO request,
                           String password);

    /** 公开页：读取评论者头像；匿名评论返回「未设置头像」。 */
    AvatarService.AvatarData commentAvatar(String commentId);

    /** 加入私人投递：从公开招聘会复制所选企业与岗位，并生成仅本人登录后可见的专属链接。 */
    JobFairShareVO createPrivateDelivery(PrivateJobFairCreateDTO request, String requestId);
}
