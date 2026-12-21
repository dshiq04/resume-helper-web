package com.jobtrack.application.controller;

import com.jobtrack.application.pojo.dto.IdsDTO;
import com.jobtrack.application.pojo.dto.ShareLinkCreateDTO;
import com.jobtrack.application.pojo.dto.ShareLinkUpdateDTO;
import com.jobtrack.application.pojo.vo.ShareLinkDetailVO;
import com.jobtrack.application.pojo.vo.ShareLinkInfoVO;
import com.jobtrack.application.pojo.vo.ShareLinkManageVO;
import com.jobtrack.application.pojo.vo.ShareLinkVO;
import com.jobtrack.application.service.ShareLinkService;
import com.jobtrack.common.api.PageResult;
import com.jobtrack.common.api.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 本人端分享链接管理（需登录）。
 */
@Tag(name = "分享链接-本人管理", description = """
        投递分享链接的创建与治理（需登录）：为某条投递生成带 uuid 的分享链接，
        设置限时区间、公开方式（公开 / 密码访问）、评论与匿名评论开关，
        查看管理列表、评论与赞踩详情、关闭（软删除）与删除（硬删除），
        以及分享弹窗所需的地址与二维码素材。

        访客侧接口见「分享页-公开访问」；管理员代管同能力见「管理后台-用户数据」。""")
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearer-jwt")
public class ShareLinkController {

    private static final String REQUEST_ID_HEADER = "X-Request-Id";

    private final ShareLinkService shareLinkService;

    @Operation(summary = "生成投递分享链接", operationId = "createShareLink", description = """
            为指定投递创建一条分享链接；一个投递条目只能生成一条链接，已存在时返回 409。
            requestId 由前端随机生成，用于幂等防重复提交——同一 requestId 已存在时直接拒绝。
            startAt / endAt 定义可见区间，留空表示不限制；isPublic=false 时必须提供不超过 6 位、
            区分大小写的访问密码；allowAnonymousComment 需与 allowComment 同时开启。""")
    @PostMapping("/application/{id}/share-links")
    public Result<ShareLinkVO> create(
            @Parameter(description = "投递记录 ID", required = true)
            @PathVariable String id,
            @Parameter(hidden = true)
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody ShareLinkCreateDTO request) {
        return Result.success(shareLinkService.create(id, request, requestId));
    }

    @Operation(summary = "查询某投递的分享链接", operationId = "listShareLinksByApplication", description = """
            列出该投递已生成的全部分享链接（含已关闭），按创建时间倒序，
            用于投递详情页的「已分享」标记与链接管理入口。""")
    @GetMapping("/application/{id}/share-links")
    public Result<List<ShareLinkVO>> list(
            @Parameter(description = "投递记录 ID", required = true)
            @PathVariable String id) {
        return Result.success(shareLinkService.list(id));
    }

    /** 管理页：当前工作区创建、管理的全部分享链接（含投递摘要与赞/踩/评论计数）。 */
    @Operation(summary = "查询全部分享链接", operationId = "listAllShareLinks", description = """
            管理页：当前工作区创建、管理的全部分享链接（含投递摘要与赞/踩/评论计数）。
            同时包含投递分享与投递集分享，未公开链接会返回是否已设置密码，便于列表提示补设。
            支持按关键字搜索企业名称 / 投递集名称（MySQL 使用 ngram 全文分词）以及状态、类型筛选。""")
    @GetMapping("/share-links")
    public Result<PageResult<ShareLinkManageVO>> listAll(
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
        return Result.success(shareLinkService.listAll(page, pageSize, search, status, type));
    }

    /** 修改链接：限时范围、公开方式、评论/匿名评论开关、启用状态。 */
    @Operation(summary = "修改分享链接", operationId = "updateShareLink", description = """
            修改链接：限时范围、公开方式、评论/匿名评论开关、启用状态。
            已开启的链接必须先关闭后才能修改（仅允许本次请求把 enabled 置为 false 来关闭）；
            未公开（isPublic=false）的可用链接必须设置访问密码；已关闭的链接允许先关闭再补密码，
            以免历史数据无法处理。enabled 置为 true 可重新开启已关闭的链接，
            修改后会立即清理门禁状态缓存，访客侧生效无需等待。""")
    @PutMapping("/share-links/{uuid}")
    public Result<ShareLinkVO> update(
            @Parameter(description = "分享链接 uuid（访客地址中的标识）", required = true)
            @PathVariable String uuid,
            @Parameter(hidden = true)
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody ShareLinkUpdateDTO request) {
        return Result.success(shareLinkService.update(uuid, request, requestId));
    }

    /** 关闭链接（软删除，历史地址立即失效；可用 update 的 enabled 重新开启）。 */
    @Operation(summary = "关闭分享链接", operationId = "closeShareLink", description = """
            关闭链接（软删除，历史地址立即失效；可用 update 的 enabled 重新开启）。
            评论与赞踩数据保留，重新开启后访客仍能看到原有互动。""")
    @PutMapping("/share-links/{uuid}/close")
    public Result<Map<String, Object>> revoke(
            @Parameter(description = "分享链接 uuid", required = true)
            @PathVariable String uuid,
            @Parameter(hidden = true)
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId) {
        shareLinkService.revoke(uuid, requestId);
        return Result.success(Map.of("revoked", 1));
    }

    /**
     * 删除链接（硬删除，连带评论与赞踩记录，并清理 Redis 中的
     * 门禁状态缓存与赞踩集合）。
     *
     * <p>检查流程：链接存在 → 投递存在 → 状态为已关闭，任一不通过抛异常；
     * 删除条数与预期不符抛异常，事务回滚。</p>
     */
    @Operation(summary = "删除分享链接", operationId = "deleteShareLink", description = """
            删除链接（硬删除，连带评论与赞踩记录，并清理 Redis 中的门禁状态缓存与赞踩集合）。

            检查流程：链接存在 → 投递存在 → 状态为已关闭，任一不通过抛异常；
            删除条数与预期不符抛异常，事务回滚。因此必须先调用关闭接口才能删除。""")
    @DeleteMapping("/share-links/{uuid}")
    public Result<Map<String, Object>> delete(
            @Parameter(description = "分享链接 uuid", required = true)
            @PathVariable String uuid,
            @Parameter(hidden = true)
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId) {
        shareLinkService.delete(uuid, requestId);
        return Result.success(Map.of("deleted", 1));
    }

    @Operation(summary = "批量关闭分享链接", operationId = "batchRevokeShareLinks",
            description = "单事务批量关闭；已关闭的链接幂等跳过。requestId 来自请求头 X-Request-Id。")
    @PostMapping("/share-links/batch-close")
    public Result<Map<String, Object>> batchRevoke(
            @Parameter(hidden = true)
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody IdsDTO request) {
        return Result.success(shareLinkService.batchRevoke(request.getIds(), requestId));
    }

    @Operation(summary = "批量重新开启分享链接", operationId = "batchReopenShareLinks",
            description = "单事务批量开启；任一链接未公开且缺少访问密码时整体回滚。")
    @PostMapping("/share-links/batch-reopen")
    public Result<Map<String, Object>> batchReopen(
            @Parameter(hidden = true)
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody IdsDTO request) {
        return Result.success(shareLinkService.batchReopen(request.getIds(), requestId));
    }

    @Operation(summary = "批量删除分享链接", operationId = "batchDeleteShareLinks",
            description = "单事务批量删除；任一链接仍启用或不存在时整体回滚，禁用状态检查同单条删除。")
    @PostMapping("/share-links/batch-delete")
    public Result<Map<String, Object>> batchDelete(
            @Parameter(hidden = true)
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody IdsDTO request) {
        return Result.success(shareLinkService.batchDelete(request.getIds(), requestId));
    }

    /** 链接详情：分享记录基础字段 + 评论树（含每条的赞/踩计数与匿名联系方式）。 */
    @Operation(summary = "查询分享链接详情", operationId = "getShareLinkDetail", description = """
            链接详情：分享记录本身的基础字段（copyLink）+ 评论树。
            评论按创建时间正序组装为顶级评论与子回复，每条附带 Redis 实时计算的点赞/点踩数量、
            评论者头像地址（按评论序号生成，不暴露用户 ID）与匿名联系方式（仅本人端返回）。
            注意：本接口只给计数，不返回点赞/点踩的用户 ID 名单。""")
    @GetMapping("/share-links/{uuid}")
    public Result<ShareLinkDetailVO> detail(
            @Parameter(description = "分享链接 uuid", required = true)
            @PathVariable String uuid) {
        return Result.success(shareLinkService.detail(uuid));
    }

    /**
     * 分享操作弹窗：按分享记录 ID 校验分享记录、投递记录与未公开密码，
     * 通过后返回前端生成二维码/分享地址所需内容。
     */
    @Operation(summary = "查询分享弹窗素材", operationId = "getShareInfo", description = """
            分享操作弹窗：按分享记录 ID 校验分享记录、投递记录与未公开密码，
            通过后返回前端生成二维码/分享地址所需内容。

            严格按「分享记录 → 投递或投递集 → 未公开密码」顺序校验：
            链接或投递已被删除返回 404；未公开链接没设密码返回 400 提示先设置密码，
            密码超过 6 位同样拒绝，避免把不可用的分享地址推到社交软件里。""")
    @GetMapping("/share-links/{id}/share-info")
    public Result<ShareLinkInfoVO> shareInfo(
            @Parameter(description = "分享记录 ID（非 uuid）", required = true)
            @PathVariable String id) {
        return Result.success(shareLinkService.info(id));
    }
}
