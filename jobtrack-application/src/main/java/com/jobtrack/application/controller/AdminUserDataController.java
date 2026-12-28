package com.jobtrack.application.controller;

import com.jobtrack.common.api.Result;

import com.jobtrack.application.pojo.po.ApplicationRecord;
import com.jobtrack.application.pojo.po.Resume;
import com.jobtrack.application.pojo.dto.ApplicationCollectionItemAddDTO;
import com.jobtrack.application.pojo.dto.ApplicationCollectionUpdateDTO;
import com.jobtrack.application.pojo.dto.ApplicationDTO;
import com.jobtrack.application.pojo.dto.ApplicationHistoryAppendDTO;
import com.jobtrack.application.pojo.dto.WeeklyGoalDTO;
import com.jobtrack.application.pojo.dto.ApplicationUpdateDTO;
import com.jobtrack.application.pojo.dto.IdsDTO;
import com.jobtrack.application.pojo.dto.JobFairCompanyCreateDTO;
import com.jobtrack.application.pojo.dto.JobFairCompanyUpdateDTO;
import com.jobtrack.application.pojo.dto.JobFairCreateDTO;
import com.jobtrack.application.pojo.dto.JobFairShareSettingsDTO;
import com.jobtrack.application.pojo.dto.JobFairShareStatusDTO;
import com.jobtrack.application.pojo.dto.JobFairUpdateDTO;
import com.jobtrack.application.pojo.dto.PendingEventDTO;
import com.jobtrack.application.pojo.dto.PendingEventUpdateDTO;
import com.jobtrack.application.pojo.dto.ResumeUpdateDTO;
import com.jobtrack.application.pojo.dto.ShareLinkUpdateDTO;
import com.jobtrack.system.pojo.dto.UserResumeCreateDTO;
import com.jobtrack.system.pojo.dto.UserResumeUpdateDTO;
import com.jobtrack.system.pojo.vo.UserResumeSummaryVO;
import com.jobtrack.system.pojo.vo.UserResumeVO;
import com.jobtrack.system.security.AuthPrincipal;
import com.jobtrack.system.service.UserResumeService;
import com.jobtrack.application.pojo.vo.ApplicationCollectionItemVO;
import com.jobtrack.application.pojo.vo.ApplicationCollectionVO;
import com.jobtrack.application.pojo.vo.ApplicationSuggestVO;
import com.jobtrack.application.pojo.vo.DailyStatsVO;
import com.jobtrack.application.pojo.vo.EnhancedStatsVO;
import com.jobtrack.application.pojo.vo.FunnelVO;
import com.jobtrack.application.pojo.vo.GoalVO;
import com.jobtrack.application.pojo.vo.HistoryVO;
import com.jobtrack.application.pojo.vo.JobFairCompanyVO;
import com.jobtrack.application.pojo.vo.JobFairShareVO;
import com.jobtrack.application.pojo.vo.JobFairVO;
import com.jobtrack.application.pojo.vo.PendingEventVO;
import com.jobtrack.application.pojo.vo.ResumeListVO;
import com.jobtrack.application.pojo.vo.ResumeVO;
import com.jobtrack.application.pojo.vo.ShareLinkDetailVO;
import com.jobtrack.application.pojo.vo.ShareLinkInfoVO;
import com.jobtrack.application.pojo.vo.ShareLinkManageVO;
import com.jobtrack.application.pojo.vo.ShareLinkVO;
import com.jobtrack.application.pojo.vo.StatsVO;
import com.jobtrack.application.pojo.vo.TrashItemVO;
import com.jobtrack.application.pojo.vo.UserNotificationDetailVO;
import com.jobtrack.application.pojo.vo.UserNotificationVO;
import com.jobtrack.application.pojo.vo.YearListVO;
import com.jobtrack.application.service.ApplicationCollectionService;
import com.jobtrack.application.service.ApplicationService;
import com.jobtrack.application.service.JobFairService;
import com.jobtrack.application.service.JobFairShareService;
import com.jobtrack.application.service.NotificationService;
import com.jobtrack.application.service.PendingEventService;
import com.jobtrack.application.service.ResumeService;
import com.jobtrack.application.service.ShareLinkService;
import com.jobtrack.application.service.StatsService;
import com.jobtrack.application.service.TrashService;
import com.jobtrack.common.api.PageResult;
import com.jobtrack.common.context.TenantContext;
import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
import com.jobtrack.system.mapper.SysUserMapper;
import com.jobtrack.system.pojo.po.SysUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 管理员查看指定用户的投递、简历库与招聘会。
 *
 * <p>管理员请求默认携带自己的租户上下文，这里临时切换到目标用户的租户，
 * 复用现有的投递 / 简历 / 招聘会查询逻辑，返回结果不会串到管理员自己的工作区。</p>
 */
@Tag(name = "管理后台-用户数据代管", description = """
        管理员以目标用户身份访问其业务数据：投递台账、状态时间线、分享链接、待处理事项、简历库、简历集与招聘会，
        路径统一以 /api/admin/users/{userId} 开头。

        实现方式：请求默认携带管理员自己的租户上下文，这里临时切换到目标用户的租户，
        复用现有的投递 / 简历 / 分享 / 招聘会服务逻辑，返回结果不会串到管理员自己的工作区，
        目标用户不存在时返回 404。需要 ADMIN / ADMIN_CONSOLE / ADMIN_USERS 角色。""")
@RestController
@RequestMapping("/api/admin/users/{userId}")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearer-jwt")
public class AdminUserDataController {

    /** 防重复提交的请求标识请求头：由 axios 统一生成 UUID 后随请求发送。 */
    private static final String REQUEST_ID_HEADER = "X-Request-Id";

    private final SysUserMapper userMapper;
    private final ApplicationService applicationService;
    private final ResumeService resumeService;
    private final ShareLinkService shareLinkService;
    private final PendingEventService pendingEventService;
    private final JobFairService jobFairService;
    private final JobFairShareService jobFairShareService;
    private final UserResumeService userResumeService;
    private final NotificationService notificationService;
    private final ApplicationCollectionService applicationCollectionService;
    private final StatsService statsService;
    private final TrashService trashService;

    @Operation(summary = "查询用户投递列表", operationId = "listUserApplications", description = """
            管理员分页查看指定用户的投递台账，筛选与排序规则与本人端完全一致
            （关键字覆盖公司、岗位、链接、备注等；置顶优先、投递时间倒序），
            返回结果会带上按当前时间补算的状态停留天数。""")
    @GetMapping("/applications")
    public Result<PageResult<ApplicationRecord>> applications(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "全文关键字：公司 / 岗位 / 链接 / 备注 / 城市 / 渠道 / 薪资 / 联系人")
            @RequestParam(required = false) String search,
            @Parameter(description = "投递类型筛选",
                    schema = @Schema(
                            allowableValues = {"spring", "autumn", "internship", "social"}))
            @RequestParam(required = false) String category,
            @Parameter(description = "投递状态筛选",
                    schema = @Schema(
                            allowableValues = {"pending", "screening", "written", "interview",
                                    "offer", "rejected"}))
            @RequestParam(required = false) String status,
            @Parameter(description = "投递渠道精确筛选", example = "内推")
            @RequestParam(required = false) String channel,
            @Parameter(description = "优先级筛选：high / medium / low", example = "high")
            @RequestParam(required = false) String priority,
            @Parameter(description = "投递年度，2000-2100", example = "2027")
            @RequestParam(required = false) Integer year,
            @Parameter(description = "投递时间起（含）", example = "2026-09-01")
            @RequestParam(required = false) String from,
            @Parameter(description = "投递时间止（含）", example = "2026-12-31")
            @RequestParam(required = false) String to,
            @Parameter(description = "页码，从 1 开始", example = "1")
            @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页条数，最大 100", example = "10")
            @RequestParam(defaultValue = "10") int pageSize) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(), () -> applicationService.list(search, category, status,
                channel, priority, year, from, to, page, pageSize)));
    }

    /** 管理员代目标用户新增投递，复用普通用户的创建逻辑。 */
    @Operation(summary = "代用户新增投递", operationId = "createUserApplication", description = """
            管理员代目标用户新增投递，复用普通用户的创建逻辑。
            校验规则、字段处理与缓存清理与本人端 POST /api/applications 一致，
            数据落在目标用户的租户下，不会进入管理员自己的工作区。""")
    @PostMapping("/applications")
    public Result<ApplicationRecord> createApplication(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "幂等请求标识（UUID），来自请求头 X-Request-Id",
                    required = true, example = "6f1c1b2e-5a4d-4c9f-9a77-2d0e8f3c4b51")
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody ApplicationDTO request) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> applicationService.create(request, requestId)));
    }

    /** 管理员查看目标用户的单条投递详情。 */
    @Operation(summary = "查询用户投递详情", operationId = "getUserApplication", description = """
            管理员查看目标用户的单条投递详情；该投递不属于目标用户时同样返回 404，
            避免跨账号读取。""")
    @GetMapping("/applications/{applicationId}")
    public Result<ApplicationRecord> application(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "投递记录 ID", required = true)
            @PathVariable String applicationId) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(), () -> applicationService.get(applicationId)));
    }

    /** 管理员查看目标用户投递的状态时间线。 */
    @Operation(summary = "查询用户投递时间线", operationId = "getUserApplicationHistory", description = """
            管理员查看目标用户投递的状态时间线：阶段顺序、每个阶段的到达日期、
            与上一阶段的间隔和停留天数。""")
    @GetMapping("/applications/{applicationId}/history")
    public Result<HistoryVO> applicationHistory(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "投递记录 ID", required = true)
            @PathVariable String applicationId) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(), () -> applicationService.history(applicationId)));
    }

    /** 管理员代目标用户补全状态时间线。 */
    @Operation(summary = "代用户补录时间线", operationId = "appendUserApplicationHistory", description = """
            管理员代目标用户补全状态时间线。请求体为 {status, changedAt}，
            changedAt 留空取服务器当前时间；缺失的中间阶段按规则自动补齐，
            返回补全后的全部时间线条目。""")
    @PostMapping("/applications/{applicationId}/history")
    public Result<Map<String, Object>> appendApplicationHistory(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "投递记录 ID", required = true)
            @PathVariable String applicationId,
            @Parameter(description = "补录内容：status 目标状态，changedAt 到达时间（可留空）", required = true)
            @Valid @RequestBody ApplicationHistoryAppendDTO body) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(), () -> {
            List<com.jobtrack.application.pojo.vo.ApplicationChangeVO> items =
                    applicationService.appendHistory(applicationId,
                            body.getStatus(), body.getChangedAt());
            return Map.of("items", items);
        }));
    }

    /** 管理员代目标用户删除一条时间线记录。 */
    @Operation(summary = "代用户删除时间线记录", operationId = "deleteUserApplicationHistory", description = """
            管理员代目标用户删除指定时间线记录；删除当前状态节点时按剩余时间线回退投递状态。""")
    @DeleteMapping("/applications/{applicationId}/history/{changeId}")
    public Result<HistoryVO> deleteApplicationHistory(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "投递记录 ID", required = true)
            @PathVariable String applicationId,
            @Parameter(description = "时间线记录 ID", required = true)
            @PathVariable String changeId) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> applicationService.deleteHistory(applicationId, changeId)));
    }

    /** 管理员代目标用户修改投递。 */
    @Operation(summary = "代用户修改投递", operationId = "updateUserApplication", description = """
            管理员代目标用户修改投递。选填字段传 null 或空串同样会被写回 NULL，
            与本人端 PUT /api/application/{id} 行为一致。""")
    @PutMapping("/applications/{applicationId}")
    public Result<ApplicationRecord> updateApplication(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "投递记录 ID", required = true)
            @PathVariable String applicationId,
            @Parameter(description = "幂等请求标识（UUID），来自请求头 X-Request-Id",
                    required = true, example = "6f1c1b2e-5a4d-4c9f-9a77-2d0e8f3c4b51")
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody ApplicationUpdateDTO request) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> applicationService.update(applicationId, request, requestId)));
    }

    /** 管理员代目标用户删除投递（与普通用户一致，进入目标用户的回收站）。 */
    @Operation(summary = "代用户删除投递", operationId = "deleteUserApplication", description = """
            管理员代目标用户删除投递（与普通用户一致，进入目标用户的回收站）。
            软删除：记录与时间线快照写入该用户的回收站，用户仍可自行恢复。""")
    @DeleteMapping("/applications/{applicationId}")
    public Result<Map<String, Object>> deleteApplication(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "投递记录 ID", required = true)
            @PathVariable String applicationId,
            @Parameter(description = "幂等请求标识（UUID），来自请求头 X-Request-Id",
                    required = true, example = "6f1c1b2e-5a4d-4c9f-9a77-2d0e8f3c4b51")
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(), () -> {
            applicationService.delete(applicationId, requestId);
            return Map.of("deleted", 1);
        }));
    }

    /** 管理员查看目标用户生成的全部分享链接。 */
    @Operation(summary = "查询用户分享链接", operationId = "listUserShareLinks", description = """
            管理员查看目标用户生成的全部分享链接（含投递摘要与赞/踩/评论计数），
            用于排查分享异常与处理举报。支持按关键字搜索企业名称 / 投递集名称以及状态、类型筛选。""")
    @GetMapping("/share-links")
    public Result<PageResult<ShareLinkManageVO>> shareLinks(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "页码，从 1 开始", example = "1")
            @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页条数，最大 100", example = "10")
            @RequestParam(defaultValue = "10") int pageSize,
            @Parameter(description = "关键字：按企业名称 / 投递集名称分词搜索")
            @RequestParam(required = false) String search,
            @Parameter(description = "状态筛选：enabled 启用中 / disabled 已关闭")
            @RequestParam(required = false) String status,
            @Parameter(description = "类型筛选：application 投递分享 / collection 投递集")
            @RequestParam(required = false) String type) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> shareLinkService.listAll(page, pageSize, search, status, type)));
    }

    @Operation(summary = "代用户批量关闭分享链接", operationId = "batchCloseUserShareLinks",
            description = "单事务批量关闭目标用户的分享链接。")
    @PostMapping("/share-links/batch-close")
    public Result<Map<String, Object>> batchCloseShareLinks(
            @PathVariable String userId,
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody IdsDTO request) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> shareLinkService.batchRevoke(request.getIds(), requestId)));
    }

    @Operation(summary = "代用户批量重新开启分享链接", operationId = "batchReopenUserShareLinks",
            description = "单事务批量重新开启目标用户的分享链接。")
    @PostMapping("/share-links/batch-reopen")
    public Result<Map<String, Object>> batchReopenShareLinks(
            @PathVariable String userId,
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody IdsDTO request) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> shareLinkService.batchReopen(request.getIds(), requestId)));
    }

    @Operation(summary = "代用户批量删除分享链接", operationId = "batchDeleteUserShareLinks",
            description = "单事务批量删除目标用户的分享链接；管理员不受启用状态限制，级联清理关联数据。")
    @PostMapping("/share-links/batch-delete")
    public Result<Map<String, Object>> batchDeleteShareLinks(
            @PathVariable String userId,
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody IdsDTO request) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> shareLinkService.batchDeleteAsAdmin(request.getIds(), requestId)));
    }

    /** 管理员代目标用户修改分享链接（有效期、公开方式、评论开关、启用状态）。 */
    @Operation(summary = "代用户修改分享链接", operationId = "updateUserShareLink", description = """
            管理员代目标用户修改分享链接（有效期、公开方式、评论开关、启用状态）。
            校验与缓存清理规则同本人端，修改后访客侧立即生效。""")
    @PutMapping("/share-links/{uuid}")
    public Result<ShareLinkVO> updateShareLink(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "分享链接 uuid", required = true)
            @PathVariable String uuid,
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody ShareLinkUpdateDTO request) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> shareLinkService.updateAsAdmin(uuid, request, requestId)));
    }

    /** 管理员代目标用户关闭分享链接。 */
    @Operation(summary = "代用户关闭分享链接", operationId = "closeUserShareLink", description = """
            管理员代目标用户关闭分享链接（软删除，访客地址立即失效，评论与赞踩保留）。
            用于违规内容止血，必要时可由用户或管理员重新开启。""")
    @PutMapping("/share-links/{uuid}/close")
    public Result<Map<String, Object>> closeShareLink(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "分享链接 uuid", required = true)
            @PathVariable String uuid,
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(), () -> {
            shareLinkService.revoke(uuid, requestId);
            return Map.of("revoked", 1);
        }));
    }

    /** 管理员代目标用户删除分享链接（不受启用状态限制）。 */
    @Operation(summary = "代用户删除分享链接", operationId = "deleteUserShareLink", description = """
            管理员代目标用户删除分享链接，不受链接启用状态限制。硬删除：连带评论、赞踩记录、
            投递集子项一并清除，并清理 Redis 门禁缓存。""")
    @DeleteMapping("/share-links/{uuid}")
    public Result<Map<String, Object>> deleteShareLink(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "分享链接 uuid", required = true)
            @PathVariable String uuid,
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(), () -> {
            shareLinkService.deleteAsAdmin(uuid, requestId);
            return Map.of("deleted", 1);
        }));
    }

    /** 管理员查看目标用户分享链接的评论与赞踩详情。 */
    @Operation(summary = "查询用户分享链接详情", operationId = "getUserShareLinkDetail", description = """
            管理员查看目标用户分享链接的评论与赞踩详情：评论树、点赞/点踩人数与登录用户名单，
            便于核实举报内容。""")
    @GetMapping("/share-links/{uuid}")
    public Result<ShareLinkDetailVO> shareLinkDetail(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "分享链接 uuid", required = true)
            @PathVariable String uuid) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> shareLinkService.detail(uuid)));
    }

    /** 管理员打开目标用户的分享操作弹窗信息。 */
    @Operation(summary = "查询用户分享弹窗素材", operationId = "getUserShareInfo", description = """
            管理员打开目标用户的分享操作弹窗信息：校验分享记录、投递记录与未公开密码，
            返回生成分享地址与二维码所需内容。""")
    @GetMapping("/share-links/{id}/share-info")
    public Result<ShareLinkInfoVO> shareLinkInfo(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "分享记录 ID（非 uuid）", required = true)
            @PathVariable String id) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> shareLinkService.info(id)));
    }

    /** 管理员查看目标用户的待处理事项分页。 */
    @Operation(summary = "查询用户待处理事项", operationId = "listUserPendingEvents", description = """
            管理员查看目标用户的待处理事项分页：支持关键字与事项类型筛选，
            事项状态按服务器当前时间推导。""")
    @GetMapping("/pending-events")
    public Result<PageResult<PendingEventVO>> pendingEvents(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "关键字：匹配公司名称")
            @RequestParam(required = false) String search,
            @Parameter(description = "事项类型筛选",
                    schema = @Schema(
                            allowableValues = {"pending", "written", "interview"}))
            @RequestParam(required = false) String eventType,
            @Parameter(description = "页码，从 1 开始", example = "1")
            @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页条数", example = "10")
            @RequestParam(defaultValue = "10") int pageSize) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> pendingEventService.list(search, eventType, page, pageSize)));
    }

    /** 管理员代目标用户新增待处理事项。 */
    @Operation(summary = "代用户新增待处理事项", operationId = "createUserPendingEvent", description = """
            管理员代目标用户新增待处理事项，联动规则与本人端一致：
            「待定」且未关联投递时自动补建投递，「笔试 / 面试」关联投递时同步提升其状态。""")
    @PostMapping("/pending-events")
    public Result<PendingEventVO> createPendingEvent(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody PendingEventDTO request) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> pendingEventService.create(request, requestId)));
    }

    /** 管理员查看目标用户的待处理事项详情。 */
    @Operation(summary = "查询用户待处理事项详情", operationId = "getUserPendingEvent", description = """
            管理员查看目标用户的待处理事项详情，事项不存在返回 404。""")
    @GetMapping("/pending-events/{eventId}")
    public Result<PendingEventVO> pendingEvent(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "待处理事项编号", required = true)
            @PathVariable String eventId) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> pendingEventService.get(eventId)));
    }

    /** 管理员代目标用户修改待处理事项。 */
    @Operation(summary = "代用户修改待处理事项", operationId = "updateUserPendingEvent", description = """
            管理员代目标用户修改待处理事项（起止时间、类型、公司、链接、备注、关联投递），
            同样会同步清理仪表盘与日历缓存。""")
    @PutMapping("/pending-events/{eventId}")
    public Result<PendingEventVO> updatePendingEvent(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "待处理事项编号", required = true)
            @PathVariable String eventId,
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody PendingEventUpdateDTO request) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> pendingEventService.update(eventId, request, requestId)));
    }

    /** 管理员代目标用户删除待处理事项。 */
    @Operation(summary = "代用户删除待处理事项", operationId = "deleteUserPendingEvent", description = """
            管理员代目标用户删除待处理事项，不影响已联动生成的投递记录。""")
    @DeleteMapping("/pending-events/{eventId}")
    public Result<Map<String, Object>> deletePendingEvent(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "待处理事项编号", required = true)
            @PathVariable String eventId,
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(), () -> {
            pendingEventService.delete(eventId, requestId);
            return Map.of("deleted", 1);
        }));
    }

    /** 管理员代目标用户编辑事项时的投递联想。 */
    @Operation(summary = "用户投递联想", operationId = "suggestUserApplications", description = """
            管理员代目标用户编辑事项时的投递联想：返回该公司名匹配的投递（含编号、类型、年度），
            按年度降序分页，避免误关联到其他账号的记录。""")
    @GetMapping("/applications/suggest")
    public Result<PageResult<ApplicationSuggestVO>> applicationSuggest(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "公司名关键字，大小写不敏感")
            @RequestParam(required = false) String search,
            @Parameter(description = "页码，从 1 开始", example = "1")
            @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页条数，最大 50", example = "20")
            @RequestParam(defaultValue = "20") int pageSize) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> applicationService.suggest(search, page, pageSize)));
    }

    @Operation(summary = "查询用户简历列表", operationId = "listUserResumes", description = """
            管理员查看目标用户的简历库元信息（不含文件内容），置顶优先、按上传时间倒序，
            支持按名称与标签搜索。""")
    @GetMapping("/resumes")
    public Result<ResumeListVO> resumes(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "关键字：匹配简历名称或标签")
            @RequestParam(required = false) String search) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(), () -> resumeService.list(search)));
    }

    /** 管理员代目标用户编辑投递时，使用该用户历史公司名作为补全建议。 */
    @Operation(summary = "用户公司名补全", operationId = "listUserCompanySuggestions", description = """
            管理员代目标用户编辑投递时，使用该用户历史公司名作为补全建议：
            去重、名称正序，最多 20 条，包装在 items 数组中。""")
    @GetMapping("/applications/companies")
    public Result<Map<String, Object>> applicationCompanies(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "公司名关键字")
            @RequestParam(required = false) String search) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> Map.of("items", applicationService.companySuggestions(search))));
    }

    /** 管理员代目标用户上传简历。 */
    @Operation(summary = "代用户上传简历", operationId = "createUserResume", description = """
            管理员代目标用户上传简历。文件同样以目标用户租户目录加密存储（AES-256-GCM），
            校验规则与本人端完全一致：name 必填（≤255 字符）、文件非空且在类型与体积限制内，
            原始文件名中的非法字符会被替换，留空时回落为 resume.扩展名。""")
    @PostMapping("/resumes")
    public Result<ResumeVO> createResume(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "简历名称", example = "2027 秋招 · 通用版")
            @RequestParam(required = false) String name,
            @Parameter(description = "标签，逗号分隔", example = "后端,可实习")
            @RequestParam(required = false) String tags,
            @Parameter(description = "简历文件", required = true)
            @RequestParam("file") MultipartFile file) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(), () -> resumeService.create(name, tags, file)));
    }

    /** 管理员代目标用户修改简历名称、标签或置顶状态。 */
    @Operation(summary = "代用户修改简历", operationId = "updateUserResume", description = """
            管理员代目标用户修改简历名称、标签或置顶状态（不替换文件本体）。""")
    @PutMapping("/resumes/{resumeId}")
    public Result<ResumeVO> updateResume(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "简历 ID", required = true)
            @PathVariable String resumeId,
            @Valid @RequestBody ResumeUpdateDTO request) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(), () -> resumeService.update(resumeId, request)));
    }

    /** 管理员代目标用户删除简历。 */
    @Operation(summary = "代用户删除简历", operationId = "deleteUserResume", description = """
            管理员代目标用户删除简历：移除元信息与对象存储中的加密文件，操作不可恢复。""")
    @DeleteMapping("/resumes/{resumeId}")
    public Result<Map<String, Object>> deleteResume(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "简历 ID", required = true)
            @PathVariable String resumeId) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(), () -> {
            resumeService.delete(resumeId);
            return Map.of("deleted", 1);
        }));
    }

    @Operation(summary = "下载用户简历文件", operationId = "downloadUserResumeFile", description = """
            管理员以目标用户身份读取简历文件：在同一租户上下文内完成解密，
            直接返回二进制流（不包裹统一响应结构），以 attachment 强制下载，
            并带 Content-Disposition 的双文件名（ASCII + RFC 5987 UTF-8）与 Cache-Control: no-store。""")
    @GetMapping("/resumes/{resumeId}/file")
    public void resumeFile(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "简历 ID", required = true)
            @PathVariable String resumeId,
            HttpServletResponse response) throws IOException {
        SysUser user = requireUser(userId);
        ResumeDownload file = inTenant(user.getTenantId(), () -> {
            Resume resume = resumeService.entity(resumeId);
            return new ResumeDownload(resume.getFileName(),
                    resumeService.contentType(resume), resumeService.readFile(resume));
        });
        response.setContentType(file.contentType());
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                contentDisposition("attachment", file.fileName()));
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        response.setContentLength(file.content().length);
        response.getOutputStream().write(file.content());
    }

    /** 管理员查看目标用户的结构化简历（简历集）列表。 */
    @Operation(summary = "查询用户简历集列表", operationId = "listUserResumeSets", description = """
            管理员查看目标用户的简历集摘要列表（结构化个人简历），规则与本人端「个人简历」完全一致：
            同一账号可保存多份命名简历，每份独立维护内容与公开主页展示开关。""")
    @GetMapping("/resume-sets")
    public Result<List<UserResumeSummaryVO>> resumeSets(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> userResumeService.list(asUserPrincipal(user))));
    }

    @Operation(summary = "代用户新建简历集简历", operationId = "createUserResumeSet", description = """
            管理员代目标用户在简历集中新建一份命名简历，可携带初始内容；
            新简历默认不展示在公开个人主页，需要再打开对应简历的展示开关。""")
    @PostMapping("/resume-sets")
    public Result<UserResumeVO> createResumeSet(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Valid @RequestBody UserResumeCreateDTO request) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> userResumeService.create(asUserPrincipal(user), request)));
    }

    @Operation(summary = "查询用户简历集详情", operationId = "getUserResumeSet", description = """
            管理员读取目标用户简历集中指定简历的完整表单内容与展示状态。""")
    @GetMapping("/resume-sets/{resumeId}")
    public Result<UserResumeVO> resumeSet(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "简历记录 ID", required = true)
            @PathVariable String resumeId) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> userResumeService.detail(asUserPrincipal(user), resumeId)));
    }

    @Operation(summary = "代用户修改简历集简历", operationId = "updateUserResumeSet", description = """
            管理员按需修改目标用户简历集中的指定简历：修改名称、切换公开主页展示开关或保存完整表单内容；
            同一账号可同时展示多份简历，变更后会清理目标用户租户下的结构化简历缓存。""")
    @PutMapping("/resume-sets/{resumeId}")
    public Result<UserResumeVO> updateResumeSet(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "简历记录 ID", required = true)
            @PathVariable String resumeId,
            @Valid @RequestBody UserResumeUpdateDTO request) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> userResumeService.update(asUserPrincipal(user), resumeId, request)));
    }

    @Operation(summary = "代用户删除简历集简历", operationId = "deleteUserResumeSet", description = """
            管理员删除目标用户简历集中的指定简历及其内容，并清理目标用户租户下的结构化简历缓存；
            删除后不可恢复。""")
    @DeleteMapping("/resume-sets/{resumeId}")
    public Result<Map<String, Object>> deleteResumeSet(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "简历记录 ID", required = true)
            @PathVariable String resumeId) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(), () -> {
            userResumeService.delete(asUserPrincipal(user), resumeId);
            return Map.of("deleted", true);
        }));
    }

    @Operation(summary = "查询用户招聘会列表", operationId = "listUserJobFairs", description = """
            管理员分页查看目标用户创建的招聘会，筛选与排序规则与本人端完全一致。
            每条记录附带意向企业数量、实时状态与公开链接启用状态。""")
    @GetMapping("/job-fairs")
    public Result<PageResult<JobFairVO>> jobFairs(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "关键字：招聘会名称 / 地点 / 备注")
            @RequestParam(required = false) String search,
            @Parameter(description = "省份筛选，例如：辽宁省")
            @RequestParam(required = false) String province,
            @Parameter(description = "城市筛选，例如：抚顺市")
            @RequestParam(required = false) String city,
            @Parameter(description = "区县筛选，例如：新抚区")
            @RequestParam(required = false) String district,
            @Parameter(description = "页码，从 1 开始", example = "1")
            @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页条数，最大 100", example = "10")
            @RequestParam(defaultValue = "10") int pageSize) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(), () -> jobFairService.list(
                search, province, city, district, null, page, pageSize)));
    }

    @Operation(summary = "查询用户招聘会详情", operationId = "getUserJobFair", description = """
            管理员查看目标用户的招聘会详情：基本信息、意向企业与实时状态。""")
    @GetMapping("/job-fairs/{jobFairId}")
    public Result<JobFairVO> jobFair(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "招聘会 ID", required = true)
            @PathVariable String jobFairId) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> jobFairService.detail(jobFairId)));
    }

    @Operation(summary = "代用户新增招聘会", operationId = "createUserJobFair", description = """
            管理员代目标用户新增招聘会，校验规则与本人端完全一致，
            数据落在目标用户的工作区下。""")
    @PostMapping("/job-fairs")
    public Result<JobFairVO> createJobFair(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(hidden = true)
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody JobFairCreateDTO request) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> jobFairService.create(request, requestId)));
    }

    @Operation(summary = "代用户修改招聘会", operationId = "updateUserJobFair", description = """
            管理员代目标用户修改招聘会基本信息。与本人端一致，仍要求招聘会处于「未开始」状态；
            但会忽略公开链接启用限制，管理员可直接修改内容，无需先关闭链接。""")
    @PutMapping("/job-fairs/{jobFairId}")
    public Result<JobFairVO> updateJobFair(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "招聘会 ID", required = true)
            @PathVariable String jobFairId,
            @Parameter(hidden = true)
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody JobFairUpdateDTO request) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> jobFairService.updateAsAdmin(jobFairId, request, requestId)));
    }

    @Operation(summary = "代用户删除招聘会", operationId = "deleteUserJobFair", description = """
            管理员代目标用户删除招聘会及其意向企业。与本人端一致会清理子表，
            但忽略公开链接启用限制，可直接删除违规内容。""")
    @DeleteMapping("/job-fairs/{jobFairId}")
    public Result<Map<String, Object>> deleteJobFair(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "招聘会 ID", required = true)
            @PathVariable String jobFairId,
            @Parameter(hidden = true)
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(), () -> {
            jobFairService.deleteAsAdmin(jobFairId, requestId);
            return Map.of("deleted", 1);
        }));
    }

    @Operation(summary = "代用户批量删除招聘会", operationId = "batchDeleteUserJobFairs", description = """
            管理员代目标用户批量删除招聘会，忽略公开链接启用限制，返回实际删除条数。""")
    @PostMapping("/job-fairs/batch-delete")
    public Result<Map<String, Object>> batchDeleteJobFairs(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(hidden = true)
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody IdsDTO request) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> Map.of("deleted",
                        jobFairService.batchDeleteAsAdmin(request.getIds(), requestId))));
    }

    @Operation(summary = "查询用户招聘会意向企业", operationId = "listUserJobFairCompanies", description = """
            管理员查看目标用户某场招聘会下的意向企业，支持关键字搜索。""")
    @GetMapping("/job-fairs/{jobFairId}/companies")
    public Result<List<JobFairCompanyVO>> jobFairCompanies(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "招聘会 ID", required = true)
            @PathVariable String jobFairId,
            @Parameter(description = "关键字：企业名称 / 展位 / 行业 / 岗位 / 联系人")
            @RequestParam(required = false) String search) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> jobFairService.companies(jobFairId, search)));
    }

    @Operation(summary = "代用户新增意向企业", operationId = "addUserJobFairCompany", description = """
            管理员代目标用户新增意向企业。校验规则与本人端一致，仍要求招聘会尚未开始；
            但忽略公开链接启用限制。""")
    @PostMapping("/job-fairs/{jobFairId}/companies")
    public Result<JobFairCompanyVO> addJobFairCompany(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "招聘会 ID", required = true)
            @PathVariable String jobFairId,
            @Parameter(hidden = true)
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody JobFairCompanyCreateDTO request) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> jobFairService.addCompanyAsAdmin(jobFairId, request, requestId)));
    }

    @Operation(summary = "代用户修改意向企业", operationId = "updateUserJobFairCompany", description = """
            管理员代目标用户修改意向企业。校验规则与本人端一致，仍要求招聘会尚未开始；
            但忽略公开链接启用限制。""")
    @PutMapping("/job-fairs/{jobFairId}/companies/{companyId}")
    public Result<JobFairCompanyVO> updateJobFairCompany(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "招聘会 ID", required = true)
            @PathVariable String jobFairId,
            @Parameter(description = "意向企业 ID", required = true)
            @PathVariable String companyId,
            @Parameter(hidden = true)
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody JobFairCompanyUpdateDTO request) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> jobFairService.updateCompanyAsAdmin(
                        jobFairId, companyId, request, requestId)));
    }

    @Operation(summary = "代用户删除意向企业", operationId = "deleteUserJobFairCompany", description = """
            管理员代目标用户删除意向企业，忽略公开链接启用限制，同步维护招聘会企业数量。""")
    @DeleteMapping("/job-fairs/{jobFairId}/companies/{companyId}")
    public Result<Map<String, Object>> deleteJobFairCompany(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "招聘会 ID", required = true)
            @PathVariable String jobFairId,
            @Parameter(description = "意向企业 ID", required = true)
            @PathVariable String companyId,
            @Parameter(hidden = true)
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(), () -> {
            jobFairService.deleteCompanyAsAdmin(jobFairId, companyId, requestId);
            return Map.of("deleted", 1);
        }));
    }

    @Operation(summary = "查询用户招聘会公开链接", operationId = "getUserJobFairShare", description = """
            管理员查看目标用户招聘会的公开链接设置，尚未生成时 data 为空。""")
    @GetMapping("/job-fairs/{jobFairId}/share")
    public Result<JobFairShareVO> jobFairShare(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "招聘会 ID", required = true)
            @PathVariable String jobFairId) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> jobFairShareService.get(jobFairId)));
    }

    @Operation(summary = "代用户生成或修改招聘会公开链接", operationId = "saveUserJobFairShare", description = """
            管理员代目标用户生成或修改招聘会公开链接，校验规则与本人端一致。""")
    @PostMapping("/job-fairs/{jobFairId}/share")
    public Result<JobFairShareVO> saveJobFairShare(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "招聘会 ID", required = true)
            @PathVariable String jobFairId,
            @Parameter(hidden = true)
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody JobFairShareSettingsDTO request) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> jobFairShareService.save(jobFairId, request, requestId)));
    }

    @Operation(summary = "代用户开启或关闭招聘会公开链接", operationId = "setUserJobFairShareEnabled", description = """
            管理员代目标用户开启或关闭招聘会公开链接，关闭后公开页立即失效。""")
    @PatchMapping("/job-fairs/{jobFairId}/share/enabled")
    public Result<JobFairShareVO> setJobFairShareEnabled(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "招聘会 ID", required = true)
            @PathVariable String jobFairId,
            @Parameter(hidden = true)
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody JobFairShareStatusDTO request) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> jobFairShareService.setEnabled(
                        jobFairId, Boolean.TRUE.equals(request.getEnabled()), requestId)));
    }

    @Operation(summary = "管理员查看用户投递集详情", operationId = "getUserApplicationCollection")
    @GetMapping("/application-collections/{collectionId}")
    public Result<ApplicationCollectionVO> applicationCollection(
            @PathVariable String userId, @PathVariable String collectionId) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> applicationCollectionService.get(collectionId)));
    }

    @Operation(summary = "管理员修改用户投递集", operationId = "updateUserApplicationCollection",
            description = "管理员代目标用户修改投递集，不受分享链接启用状态限制。")
    @PutMapping("/application-collections/{collectionId}")
    public Result<ApplicationCollectionVO> updateApplicationCollection(
            @PathVariable String userId,
            @PathVariable String collectionId,
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody ApplicationCollectionUpdateDTO request) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> applicationCollectionService.updateAsAdmin(collectionId, request, requestId)));
    }

    @Operation(summary = "管理员查看用户投递集子项", operationId = "listUserApplicationCollectionItems")
    @GetMapping("/application-collections/{collectionId}/items")
    public Result<PageResult<ApplicationCollectionItemVO>> applicationCollectionItems(
            @PathVariable String userId,
            @PathVariable String collectionId,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String category,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int pageSize) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> applicationCollectionService.items(
                        collectionId, search, category, page, pageSize)));
    }

    @Operation(summary = "管理员向用户投递集新增投递", operationId = "addUserApplicationCollectionItems")
    @PostMapping("/application-collections/{collectionId}/items")
    public Result<Map<String, Object>> addApplicationCollectionItems(
            @PathVariable String userId,
            @PathVariable String collectionId,
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody ApplicationCollectionItemAddDTO request) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(), () ->
                Map.of("added", applicationCollectionService.addItems(
                        collectionId, request, requestId))));
    }

    @Operation(summary = "管理员从用户投递集移除投递", operationId = "removeUserApplicationCollectionItem",
            description = "管理员代目标用户移除投递集子项，不受分享链接启用状态限制。")
    @DeleteMapping("/application-collections/{collectionId}/items/{itemId}")
    public Result<Map<String, Object>> removeApplicationCollectionItem(
            @PathVariable String userId,
            @PathVariable String collectionId,
            @PathVariable String itemId,
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(), () -> {
            applicationCollectionService.removeItemAsAdmin(collectionId, itemId, requestId);
            return Map.of("deleted", 1);
        }));
    }

    @Operation(summary = "管理员查询用户投递年度列表", operationId = "listUserApplicationYears")
    @GetMapping("/applications/years")
    public Result<YearListVO> applicationYears(@PathVariable String userId) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(), () -> applicationService.years()));
    }

    @Operation(summary = "管理员查看用户统计分析概览", operationId = "getUserStats")
    @GetMapping("/stats")
    public Result<StatsVO> stats(
            @PathVariable String userId,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) Integer year) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(), () -> statsService.stats(from, to, year)));
    }

    @Operation(summary = "管理员查看用户按天投递趋势", operationId = "getUserDailyStats")
    @GetMapping("/stats/daily")
    public Result<DailyStatsVO> dailyStats(
            @PathVariable String userId,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) Integer year) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(), () -> statsService.daily(from, to, year)));
    }

    @Operation(summary = "管理员查看用户阶段转化漏斗", operationId = "getUserFunnel")
    @GetMapping("/stats/funnel")
    public Result<FunnelVO> funnel(
            @PathVariable String userId,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) Integer year) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(), () -> statsService.funnel(from, to, year)));
    }

    @Operation(summary = "管理员查看用户增强统计", operationId = "getUserEnhancedStats")
    @GetMapping("/stats/enhanced")
    public Result<EnhancedStatsVO> enhanced(
            @PathVariable String userId,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) Integer year) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(), () -> statsService.enhanced(from, to, year)));
    }

    @Operation(summary = "管理员查询用户周投递目标", operationId = "getUserWeeklyGoal")
    @GetMapping("/stats/goal")
    public Result<GoalVO> goal(@PathVariable String userId) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(), () -> statsService.weeklyGoal(null)));
    }

    @Operation(summary = "管理员设置用户周投递目标", operationId = "updateUserWeeklyGoal")
    @PutMapping("/stats/goal")
    public Result<GoalVO> updateGoal(
            @PathVariable String userId,
            @Valid @RequestBody(required = false) WeeklyGoalDTO request) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(), () ->
                statsService.weeklyGoal(request == null ? null : request.getWeeklyGoal())));
    }

    @Operation(summary = "管理员查看用户回收站", operationId = "listUserTrash")
    @GetMapping("/trash")
    public Result<PageResult<TrashItemVO>> trash(
            @PathVariable String userId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int pageSize) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(), () -> trashService.list(page, pageSize)));
    }

    @Operation(summary = "管理员恢复用户回收站投递", operationId = "restoreUserTrashItem")
    @PostMapping("/trash/{trashId}/restore")
    public Result<ApplicationRecord> restoreTrash(
            @PathVariable String userId, @PathVariable String trashId) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(), () -> trashService.restore(trashId)));
    }

    @Operation(summary = "管理员永久删除用户回收站投递", operationId = "deleteUserTrashItem")
    @DeleteMapping("/trash/{trashId}")
    public Result<Map<String, Object>> deleteTrash(
            @PathVariable String userId, @PathVariable String trashId) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> Map.of("deleted", trashService.delete(trashId))));
    }

    @Operation(summary = "管理员清空用户回收站", operationId = "emptyUserTrash")
    @DeleteMapping("/trash")
    public Result<Map<String, Object>> emptyTrash(@PathVariable String userId) {
        SysUser user = requireUser(userId);
        return Result.success(inTenant(user.getTenantId(),
                () -> Map.of("deleted", trashService.empty())));
    }

    @Operation(summary = "查询用户端通知列表", operationId = "listUserNotifications", description = """
            管理员分页查看指定用户收到的通知：规则与用户端通知中心一致，
            search 按标题使用 ngram 分词检索，status 支持 READ / UNREAD 筛选。""")
    @GetMapping("/notifications")
    public Result<PageResult<UserNotificationVO>> notifications(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "页码，从 1 开始", example = "1")
            @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页条数，最大 100", example = "10")
            @RequestParam(defaultValue = "10") int pageSize,
            @Parameter(description = "按通知标题分词搜索") @RequestParam(required = false) String search,
            @Parameter(description = "阅读状态筛选：READ / UNREAD，空表示全部")
            @RequestParam(required = false) String status) {
        SysUser user = requireUser(userId);
        return Result.success(notificationService.pageForUser(
                asUserPrincipal(user), page, pageSize, search, status));
    }

    @Operation(summary = "查询用户端通知详情", operationId = "getUserNotificationDetail", description = """
            管理员查看指定用户的一条通知详情（按该用户的阅读状态返回）。""")
    @GetMapping("/notifications/{notificationId}")
    public Result<UserNotificationDetailVO> notificationDetail(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "通知 ID", required = true)
            @PathVariable String notificationId) {
        SysUser user = requireUser(userId);
        return Result.success(notificationService.detailForUser(
                notificationId, asUserPrincipal(user)));
    }

    private record ResumeDownload(String fileName, String contentType, byte[] content) {
    }

    private SysUser requireUser(String userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw BusinessException.notFound(ErrorCodes.USER_NOT_FOUND, "用户不存在");
        }
        return user;
    }

    /** 以目标用户身份调用业务服务，确保归属校验与缓存 key 都落在目标用户名下。 */
    private AuthPrincipal asUserPrincipal(SysUser user) {
        return new AuthPrincipal(user.getId(), user.getTenantId(), user.getUsername(),
                user.getDisplayName(), user.getRole(), null);
    }

    private <T> T inTenant(String tenantId, Supplier<T> action) {
        String previous = TenantContext.get();
        TenantContext.set(tenantId);
        try {
            return action.get();
        } finally {
            if (previous == null) {
                TenantContext.clear();
            } else {
                TenantContext.set(previous);
            }
        }
    }

    private String contentDisposition(String mode, String fileName) {
        String name = fileName == null || fileName.isBlank() ? "resume" : fileName;
        String ascii = name.replaceAll("[^\\x20-\\x7E]", "_").replace("\"", "_");
        if (ascii.isBlank()) {
            ascii = "resume";
        }
        String encoded = URLEncoder.encode(name, StandardCharsets.UTF_8).replace("+", "%20");
        return mode + "; filename=\"" + ascii + "\"; filename*=UTF-8''" + encoded;
    }
}
