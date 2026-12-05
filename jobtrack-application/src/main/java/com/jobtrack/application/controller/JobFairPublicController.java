package com.jobtrack.application.controller;

import com.jobtrack.application.pojo.dto.JobFairCommentDTO;
import com.jobtrack.application.pojo.dto.JobFairReactionDTO;
import com.jobtrack.application.pojo.vo.JobFairCommentVO;
import com.jobtrack.application.pojo.vo.JobFairPublicVO;
import com.jobtrack.application.service.JobFairShareService;
import com.jobtrack.common.api.Result;
import com.jobtrack.system.service.AvatarService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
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

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * 招聘会公开页（SecurityConfig 中 permitAll）。
 *
 * <p>访客通过 share_uuid 只读查看招聘会基本信息、意向企业与评论，不能修改任何业务数据。
 * 未公开链接必须每次请求携带 password；链接有效期由服务端校验。</p>
 */
@Tag(name = "招聘会公开页", description = """
        招聘会公开页公开接口（SecurityConfig 中 permitAll）：通过 share_uuid 查看招聘会、
        意向企业与评论。访客无需登录，只读展示，不提供任何修改入口。

        门禁规则：链接存在且启用、在有效期内、公开或密码匹配。
        评论设置由公开链接控制：实名评论需要登录，匿名评论需链接开启匿名评论。""")
@RestController
@RequestMapping("/api/job-fair-share")
@RequiredArgsConstructor
public class JobFairPublicController {

    private final JobFairShareService jobFairShareService;

    @Operation(summary = "查看招聘会公开页", operationId = "viewJobFairShare", description = """
            访客打开招聘会公开链接的主接口，返回招聘会基本信息、意向企业与评论列表。
            未公开链接缺失密码返回 401，密码不匹配返回 403；
            链接未生效或已过期返回 403，链接不存在返回 404。""")
    @SecurityRequirement(name = "bearer-jwt")
    @GetMapping("/{uuid}")
    public Result<JobFairPublicVO> view(
            @Parameter(description = "招聘会公开链接 uuid", required = true)
            @PathVariable String uuid,
            @Parameter(description = "匿名访客标识，前端本地生成，最长 64 字符")
            @RequestParam(required = false) String visitorId,
            @Parameter(description = "访问密码，仅未公开链接需要")
            @RequestParam(required = false) String password) {
        return Result.success(jobFairShareService.view(uuid, visitorId, password));
    }

    @Operation(summary = "发表招聘会评论", operationId = "addJobFairComment", description = """
            在招聘会公开页发表评论。未开放评论返回 403；匿名评论需链接开启匿名评论且填写昵称；
            实名评论需要登录态，未登录返回 401。评论成功返回脱敏后的评论视图。""")
    @SecurityRequirement(name = "bearer-jwt")
    @PostMapping("/{uuid}/comments")
    public Result<JobFairCommentVO> addComment(
            @Parameter(description = "招聘会公开链接 uuid", required = true)
            @PathVariable String uuid,
            @Valid @RequestBody JobFairCommentDTO request,
            @Parameter(description = "访问密码，仅未公开链接需要")
            @RequestParam(required = false) String password) {
        return Result.success(jobFairShareService.addComment(uuid, request, password));
    }

    @Operation(summary = "评论点赞 / 点踩", operationId = "reactJobFairComment", description = """
            对招聘会公开页评论点赞或点踩。Redis 保存每个访客的反应明细，
            公开页读取时快速得到计数与当前访客状态；数据库同步保留权威计数。
            reaction 为 like / dislike，action 为 add（默认）或 remove（取消）。
            未登录时必须携带 visitorId，否则返回 400。""")
    @SecurityRequirement(name = "bearer-jwt")
    @PostMapping("/{uuid}/comments/{commentId}/reaction")
    public Result<JobFairCommentVO> react(
            @Parameter(description = "招聘会公开链接 uuid", required = true)
            @PathVariable String uuid,
            @Parameter(description = "评论 ID", required = true)
            @PathVariable String commentId,
            @Valid @RequestBody JobFairReactionDTO request,
            @Parameter(description = "访问密码，仅未公开链接需要")
            @RequestParam(required = false) String password) {
        return Result.success(jobFairShareService.react(uuid, commentId, request, password));
    }

    @Operation(summary = "读取招聘会评论者头像", operationId = "getJobFairCommentAvatar", description = """
            评论者头像：按评论序号读取，避免在评论数据中暴露评论者用户 ID。
            与公开接口同域 permitAll，便于 img 直接展示；匿名评论返回默认占位头像。""")
    @SecurityRequirement(name = "bearer-jwt")
    @GetMapping("/comments/{commentId}/avatar")
    public void commentAvatar(
            @Parameter(description = "评论 ID", required = true) @PathVariable String commentId,
            HttpServletResponse response) throws IOException {
        AvatarService.AvatarData data = jobFairShareService.commentAvatar(commentId);
        response.setContentType(data.contentType());
        response.setHeader(HttpHeaders.CACHE_CONTROL, "max-age=600, public");
        response.setContentLength(data.data().length);
        response.getOutputStream().write(data.data());
    }
}
