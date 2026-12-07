package com.jobtrack.application.controller;

import com.jobtrack.application.pojo.dto.ShareAccessVerifyDTO;
import com.jobtrack.application.pojo.dto.ShareCommentDTO;
import com.jobtrack.application.pojo.dto.ShareReactionDTO;
import com.jobtrack.application.pojo.vo.SharedApplicationViewVO;
import com.jobtrack.application.pojo.vo.SharedCommentVO;
import com.jobtrack.application.service.SharePublicService;
import com.jobtrack.common.api.Result;
import com.jobtrack.system.service.AvatarService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * 分享页公开接口（SecurityConfig 中 permitAll）：
 * 通过 share_uuid 查看投递、浏览评论、发表评论与点赞/踩。
 */
@Tag(name = "分享页-公开访问", description = """
        分享页公开接口（SecurityConfig 中 permitAll）：通过 share_uuid 查看投递、浏览评论、
        发表评论与点赞/踩。访客无需登录，携带 token 时过滤器仍会识别身份，
        登录用户评论会显示真实头像与昵称。

        门禁规则由服务层统一校验：链接存在且启用、在有效期内、公开或已通过密码校验。
        链接状态先查 Redis 门禁缓存（只缓存「可用」与「不存在」两种状态，TTL 兜底），
        未命中回源数据库评估并回写；密码是否匹配不参与缓存，访客每次请求都要带上密码。
        创建者修改或关闭链接会立即清缓存生效。

        返回内容均为脱敏视图：不暴露投递记录 ID、租户与联系方式等隐私字段。""")
@RestController
@RequestMapping("/api/share")
@RequiredArgsConstructor
public class SharePublicController {

    private final SharePublicService sharePublicService;

    @Operation(summary = "校验链接访问密码", operationId = "verifyShareAccess", description = """
            未公开链接首次进入：校验一次性图形验证码与访问密码。
            顺序是先验验证码再验密码，避免绕过验证码反复猜测密码；
            密码最多 6 位、区分大小写，验证码功能关闭时 captchaId / captchaCode 可留空。

            注意：本接口只做一次校验，不落访问凭证——链接可用状态虽被缓存，
            密码匹配结果不缓存，后续查看、评论、点赞仍需继续携带 password 参数。""")
    @PostMapping("/{uuid}/verify")
    public Result<Map<String, Object>> verifyAccess(
            @Parameter(description = "分享链接 uuid", required = true)
            @PathVariable String uuid,
            @Valid @RequestBody ShareAccessVerifyDTO request) {
        sharePublicService.verifyAccess(uuid, request);
        return Result.success(Map.of("verified", true));
    }

    @Operation(summary = "查看分享内容", operationId = "viewSharedApplication", description = """
            访客打开分享页的主接口，返回脱敏后的投递信息（公司、岗位、类型、状态时间线、
            进度与公开填写的字段）以及赞/踩与评论计数；投递集链接返回合集视图。

            visitorId 为前端本地生成并持久化的匿名标识（最长 64 字符），
            用于统计「我是否已经点过赞」；已登录访客可不传。
            未公开链接必须每次带 password，缺失返回 401、不匹配返回 403。""")
    @SecurityRequirement(name = "bearer-jwt")
    @GetMapping("/{uuid}")
    public Result<SharedApplicationViewVO> view(
            @Parameter(description = "分享链接 uuid", required = true)
            @PathVariable String uuid,
            @Parameter(description = "匿名访客标识，前端本地生成，最长 64 字符")
            @RequestParam(required = false) String visitorId,
            @Parameter(description = "访问密码，仅未公开链接需要")
            @RequestParam(required = false) String password) {
        return Result.success(sharePublicService.view(uuid, visitorId, password));
    }

    @Operation(summary = "查看评论列表", operationId = "listSharedComments", description = """
            返回该分享链接的评论树（顶级评论 + 子回复），按创建时间正序，
            只包含 enabled 的评论；链接未开启评论（allowComment=false）时返回空数组而不是报错。
            传入 visitorId 时会标记每条当前访客的点赞/点踩关系；未通过门禁时返回 401 或 403。""")
    @SecurityRequirement(name = "bearer-jwt")
    @GetMapping("/{uuid}/comments")
    public Result<List<SharedCommentVO>> comments(
            @Parameter(description = "分享链接 uuid", required = true)
            @PathVariable String uuid,
            @Parameter(description = "匿名访客标识")
            @RequestParam(required = false) String visitorId,
            @Parameter(description = "访问密码，仅未公开链接需要")
            @RequestParam(required = false) String password) {
        return Result.success(sharePublicService.comments(uuid, visitorId, password));
    }

    @Operation(summary = "发表评论", operationId = "addSharedComment", description = """
            在分享页发表评论或回复。content 必填且不超过 1000 字；parentId 为空表示顶级评论。
            匿名评论必须填写昵称（≤64 字），且链接需开启匿名评论开关，否则返回 403；
            非匿名评论需要登录态。contact（≤128 字）仅对链接创建者可见，不会公开展示。""")
    @SecurityRequirement(name = "bearer-jwt")
    @PostMapping("/{uuid}/comments")
    public Result<SharedCommentVO> addComment(
            @Parameter(description = "分享链接 uuid", required = true)
            @PathVariable String uuid,
            @Valid @RequestBody ShareCommentDTO request,
            @Parameter(description = "访问密码，仅未公开链接需要")
            @RequestParam(required = false) String password) {
        return Result.success(sharePublicService.addComment(uuid, request, password));
    }

    @Operation(summary = "点赞或点踩", operationId = "reactOnSharedContent", description = """
            对分享链接或某条评论点赞/点踩。targetType 为 link 或 comment，
            其中 comment 的 targetId 是评论序号（不是评论主键），避免暴露内部 ID；
            reaction 为 like / dislike，action 为 add（默认）或 remove（取消）。
            同一操作者对同一目标只保留一个方向，改踩会自动取消赞。
            未登录时必须携带 visitorId（1-64 字符），否则返回 400。""")
    @SecurityRequirement(name = "bearer-jwt")
    @PostMapping("/{uuid}/reactions")
    public Result<Map<String, Object>> react(
            @Parameter(description = "分享链接 uuid", required = true)
            @PathVariable String uuid,
            @Valid @RequestBody ShareReactionDTO request,
            @Parameter(description = "访问密码，仅未公开链接需要")
            @RequestParam(required = false) String password) {
        return Result.success(sharePublicService.react(uuid, request, password));
    }

    /**
     * 评论者头像：按评论序号读取，避免在评论数据中暴露评论者用户 ID。
     * 与公开分享接口同域 permitAll，便于 &lt;img&gt; 直接展示。
     */
    @Operation(summary = "读取评论者头像", operationId = "getSharedCommentAvatar", description = """
            评论者头像：按评论序号读取，避免在评论数据中暴露评论者用户 ID。
            与公开分享接口同域 permitAll，便于 <img> 直接展示。
            登录评论者返回其本人头像，匿名评论返回默认占位头像，带 max-age=600 公共缓存。""")
    @GetMapping("/comments/{commentId}/avatar")
    public void commentAvatar(
            @Parameter(description = "评论序号（分享页暴露的评论标识，非数据库主键）", required = true)
            @PathVariable String commentId, HttpServletResponse response)
            throws IOException {
        AvatarService.AvatarData data = sharePublicService.commentAvatar(commentId);
        response.setContentType(data.contentType());
        response.setHeader(HttpHeaders.CACHE_CONTROL, "max-age=600, public");
        response.setContentLength(data.data().length);
        response.getOutputStream().write(data.data());
    }
}
