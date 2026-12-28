package com.jobtrack.application.controller;

import com.jobtrack.application.pojo.dto.IdsDTO;
import com.jobtrack.application.pojo.dto.JobFairCompanyCreateDTO;
import com.jobtrack.application.pojo.dto.JobFairCompanyUpdateDTO;
import com.jobtrack.application.pojo.dto.JobFairCreateDTO;
import com.jobtrack.application.pojo.dto.JobFairFairedDTO;
import com.jobtrack.application.pojo.dto.JobFairShareSettingsDTO;
import com.jobtrack.application.pojo.dto.JobFairShareStatusDTO;
import com.jobtrack.application.pojo.dto.JobFairUpdateDTO;
import com.jobtrack.application.pojo.dto.PrivateJobFairCreateDTO;
import com.jobtrack.application.pojo.vo.JobFairCompanyVO;
import com.jobtrack.application.pojo.vo.JobFairShareVO;
import com.jobtrack.application.pojo.vo.JobFairVO;
import com.jobtrack.application.service.JobFairService;
import com.jobtrack.application.service.JobFairShareService;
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
import org.springframework.web.bind.annotation.PatchMapping;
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
 * 招聘会管理（需登录）。
 *
 * <p>提供招聘会列表、详情、新增、修改、删除与批量删除，以及招聘会下的意向企业
 * 增删改查与模糊搜索。所有写操作都先从请求头 X-Request-Id 读取 requestId：
 * 已存在说明同一请求已经成功执行，直接返回 409；招聘会开始后不允许新增或修改意向企业。</p>
 */
@Tag(name = "招聘会", description = """
        记录计划参加或关注的招聘会，并维护招聘会下的意向企业。
        招聘会包含名称、省市区、详细地点、起止时间、预期企业数量与备注；
        查看详情时服务端把招聘会基本信息与意向企业组合返回。

        所有写操作都要求前端生成 requestId（请求头 X-Request-Id），服务端先检查
        request_record 中是否已经存在成功记录：存在即视为同一请求已成功执行并拒绝重复执行。
        写入条数不符合预期时由 @Transactional 回滚。招聘会开始后（进行中 / 已结束）
        不允许新增或修改意向企业。""")
@RestController
@RequestMapping("/api/job-fairs")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearer-jwt")
public class JobFairController {

    /** 防重复提交的请求标识请求头：由 axios 统一生成 UUID 后随请求发送。 */
    private static final String REQUEST_ID_HEADER = "X-Request-Id";

    private final JobFairService jobFairService;
    private final JobFairShareService jobFairShareService;

    @Operation(summary = "分页查询招聘会", operationId = "listJobFairs", description = """
            按创建时间倒序分页返回招聘会列表。search 模糊匹配名称、省市区、详细地点与备注；
            province / city / district 为省市区精确筛选，可只传省份或逐级传市、区。
            每条记录附带已加入的意向企业数量与实时状态。""")
    @GetMapping
    public Result<PageResult<JobFairVO>> list(
            @Parameter(description = "关键字：招聘会名称 / 地点 / 备注")
            @RequestParam(required = false) String search,
            @Parameter(description = "省份筛选，例如：辽宁省")
            @RequestParam(required = false) String province,
            @Parameter(description = "城市筛选，例如：抚顺市")
            @RequestParam(required = false) String city,
            @Parameter(description = "区县筛选，例如：新抚区")
            @RequestParam(required = false) String district,
            @Parameter(description = "类型筛选：不传或 all 返回全部 / normal 普通招聘会 / private 私人投递")
            @RequestParam(required = false) String type,
            @Parameter(description = "页码，从 1 开始", example = "1")
            @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页条数，最大 100", example = "10")
            @RequestParam(defaultValue = "10") int pageSize) {
        return Result.success(jobFairService.list(
                search, province, city, district, type, page, pageSize));
    }

    @Operation(summary = "查看招聘会详情", operationId = "getJobFair", description = """
            先校验招聘会是否存在（不存在返回 404），再把招聘会基本信息与意向企业列表
            组合封装返回。status 按服务器当前时间计算：
            not_started 未开始 / coming_soon 即将开始（开始前 1 天内）/
            ongoing 进行中 / ended 已结束。""")
    @GetMapping("/{id}")
    public Result<JobFairVO> detail(
            @Parameter(description = "招聘会 ID", required = true) @PathVariable String id) {
        return Result.success(jobFairService.detail(id));
    }

    @Operation(summary = "新增招聘会", operationId = "createJobFair", description = """
            新增一场招聘会。Spring Validation 校验名称、省市区、详细地点与起止时间，
            服务端再从请求头 X-Request-Id 读取前端生成的 UUID，检查 requestId 是否已存在：
            不存在则插入，命中唯一索引返回 409；插入受影响行数不是 1 时抛出异常并回滚。""")
    @PostMapping
    public Result<JobFairVO> create(
            @Parameter(hidden = true)
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody JobFairCreateDTO request) {
        return Result.success(jobFairService.create(request, requestId));
    }

    @Operation(summary = "修改招聘会", operationId = "updateJobFair", description = """
            修改招聘会基本信息，字段规则与新增一致，先由 Spring Validation 校验请求体。
            每次修改从请求头 X-Request-Id 读取新的 requestId，已存在说明重复提交，返回 409
            并回滚事务；招聘会不存在返回 404。仅「未开始」状态允许修改，即将开始、进行中
            或已结束返回 409 并回滚事务。公开链接处于启用状态时同样禁止修改并回滚。""")
    @PutMapping("/{id}")
    public Result<JobFairVO> update(
            @Parameter(description = "招聘会 ID", required = true) @PathVariable String id,
            @Parameter(hidden = true)
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody JobFairUpdateDTO request) {
        return Result.success(jobFairService.update(id, request, requestId));
    }

    @Operation(summary = "删除招聘会", operationId = "deleteJobFair", description = """
            删除招聘会及其下的全部意向企业。先从请求头 X-Request-Id 读取 requestId：
            已存在说明同一请求此前已经成功执行，返回 409 拒绝重复执行；首次请求先占位，
            再校验招聘会存在（不存在返回 404）。公开链接处于启用状态时禁止删除并回滚；
            删除失败时抛异常并整体回滚。""")
    @DeleteMapping("/{id}")
    public Result<Map<String, Object>> delete(
            @Parameter(description = "招聘会 ID", required = true) @PathVariable String id,
            @Parameter(hidden = true)
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId) {
        jobFairService.delete(id, requestId);
        return Result.success(Map.of("deleted", 1));
    }

    @Operation(summary = "批量删除招聘会", operationId = "batchDeleteJobFairs", description = """
            按 ID 集合批量删除招聘会及其意向企业，返回实际删除条数。先从请求头
            X-Request-Id 读取 requestId，已存在说明请求已经成功执行过，返回 409；
            不存在或不属于当前工作区的 ID 会被跳过。所选记录中任意一场公开链接仍处于
            启用状态时，整批拒绝并回滚。""")
    @PostMapping("/batch-delete")
    public Result<Map<String, Object>> batchDelete(
            @Parameter(hidden = true)
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody IdsDTO request) {
        return Result.success(Map.of("deleted", jobFairService.batchDelete(request.getIds(), requestId)));
    }

    @Operation(summary = "查询意向企业", operationId = "listJobFairCompanies", description = """
            先校验招聘会存在，再返回该招聘会下的意向企业列表。
            search 模糊匹配企业名称、展位、行业、岗位、联系人、电话与备注。""")
    @GetMapping("/{id}/companies")
    public Result<List<JobFairCompanyVO>> companies(
            @Parameter(description = "招聘会 ID", required = true) @PathVariable String id,
            @Parameter(description = "关键字：企业名称 / 展位 / 行业 / 岗位 / 联系人")
            @RequestParam(required = false) String search) {
        return Result.success(jobFairService.companies(id, search));
    }

    @Operation(summary = "新增意向企业", operationId = "addJobFairCompany", description = """
            为招聘会新增一家意向企业。校验顺序：必填字段 → 从请求头 X-Request-Id 读取
            requestId 并检查是否重复 → 招聘会是否存在 → 公开链接是否已关闭 →
            招聘会是否尚未开始（进行中 / 已结束返回 409）。插入失败时回滚。""")
    @PostMapping("/{id}/companies")
    public Result<JobFairCompanyVO> addCompany(
            @Parameter(description = "招聘会 ID", required = true) @PathVariable String id,
            @Parameter(hidden = true)
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody JobFairCompanyCreateDTO request) {
        return Result.success(jobFairService.addCompany(id, request, requestId));
    }

    @Operation(summary = "修改意向企业", operationId = "updateJobFairCompany", description = """
            修改意向企业，规则与新增一致：requestId 从请求头 X-Request-Id 读取且不重复、
            招聘会存在、公开链接已关闭且尚未开始，并额外校验企业记录存在且属于该招聘会。""")
    @PutMapping("/{id}/companies/{companyId}")
    public Result<JobFairCompanyVO> updateCompany(
            @Parameter(description = "招聘会 ID", required = true) @PathVariable String id,
            @Parameter(description = "意向企业 ID", required = true) @PathVariable String companyId,
            @Parameter(hidden = true)
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody JobFairCompanyUpdateDTO request) {
        return Result.success(jobFairService.updateCompany(id, companyId, request, requestId));
    }

    @Operation(summary = "删除意向企业", operationId = "deleteJobFairCompany", description = """
            删除一家意向企业。先从请求头 X-Request-Id 读取 requestId：已存在说明请求
            已经成功执行过，返回 409；首次请求再校验招聘会存在、企业记录存在且属于该招聘会，
            任一校验不通过返回 404；删除失败时抛异常并回滚。""")
    @DeleteMapping("/{id}/companies/{companyId}")
    public Result<Map<String, Object>> deleteCompany(
            @Parameter(description = "招聘会 ID", required = true) @PathVariable String id,
            @Parameter(description = "意向企业 ID", required = true) @PathVariable String companyId,
            @Parameter(hidden = true)
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId) {
        jobFairService.deleteCompany(id, companyId, requestId);
        return Result.success(Map.of("deleted", 1));
    }

    @Operation(summary = "加入私人投递", operationId = "createPrivateJobFair", description = """
            从公开招聘会公开链接中选择若干意向企业，复制生成一条 type=private 的招聘会、
            对应的企业与岗位（均默认 is_faired=0 未投递），并生成一条仅本人登录后可查看的专属链接。
            原公开招聘会数据保持不变。""")
    @PostMapping("/private-deliveries")
    public Result<JobFairShareVO> createPrivateDelivery(
            @Parameter(hidden = true)
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody PrivateJobFairCreateDTO request) {
        return Result.success(jobFairShareService.createPrivateDelivery(request, requestId));
    }

    @Operation(summary = "标记私人投递企业是否投递完毕", operationId = "setJobFairCompanyFaired",
            description = "仅私人投递招聘会可用：将企业及其全部岗位同步标记为投递完毕或未投递。")
    @PatchMapping("/{id}/companies/{companyId}/faired")
    public Result<JobFairCompanyVO> setCompanyFaired(
            @Parameter(description = "招聘会 ID", required = true) @PathVariable String id,
            @Parameter(description = "意向企业 ID", required = true) @PathVariable String companyId,
            @Parameter(hidden = true)
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody JobFairFairedDTO request) {
        return Result.success(jobFairService.setCompanyFaired(
                id, companyId, Boolean.TRUE.equals(request.getIsFaired()), requestId));
    }

    @Operation(summary = "标记私人投递岗位是否投递完毕", operationId = "setJobFairPositionFaired",
            description = "仅私人投递招聘会可用：标记单个岗位是否投递完毕，并同步企业的整体投递状态。")
    @PatchMapping("/{id}/companies/{companyId}/positions/{positionId}/faired")
    public Result<JobFairCompanyVO> setPositionFaired(
            @Parameter(description = "招聘会 ID", required = true) @PathVariable String id,
            @Parameter(description = "意向企业 ID", required = true) @PathVariable String companyId,
            @Parameter(description = "意向岗位 ID", required = true) @PathVariable String positionId,
            @Parameter(hidden = true)
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody JobFairFairedDTO request) {
        return Result.success(jobFairService.setPositionFaired(
                id, companyId, positionId, Boolean.TRUE.equals(request.getIsFaired()), requestId));
    }

    @Operation(summary = "查询招聘会公开链接", operationId = "getJobFairShare", description = """
            返回本人招聘会的公开链接设置（分享 UUID、有效期、公开方式、密码与评论开关），
            用于「查看链接」弹窗展示二维码、链接与密码；尚未生成时 data 为空。""")
    @GetMapping("/{id}/share")
    public Result<JobFairShareVO> getShare(
            @Parameter(description = "招聘会 ID", required = true) @PathVariable String id) {
        return Result.success(jobFairShareService.get(id));
    }

    @Operation(summary = "生成或修改招聘会公开链接", operationId = "saveJobFairShare", description = """
            为招聘会生成公开链接，或修改已有链接的有效期、公开方式、访问密码与评论设置。
            该链接独立于投递分享的 share_link，不会写入分享链接表。

            校验顺序：请求头 X-Request-Id 不重复 → 招聘会存在 → 有效期合法 →
            未公开必须设置密码 → 匿名评论依赖评论开关。写入条数不符合预期时回滚。""")
    @PostMapping("/{id}/share")
    public Result<JobFairShareVO> saveShare(
            @Parameter(description = "招聘会 ID", required = true) @PathVariable String id,
            @Parameter(hidden = true)
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody JobFairShareSettingsDTO request) {
        return Result.success(jobFairShareService.save(id, request, requestId));
    }

    @Operation(summary = "开启或关闭招聘会公开链接", operationId = "setJobFairShareEnabled", description = """
            关闭后公开链接立即失效，访客无法继续访问，但链接记录、评论与设置都会保留；
            重新开启后立即恢复访问。请求头 X-Request-Id 用于幂等，重复提交返回 409。""")
    @PatchMapping("/{id}/share/enabled")
    public Result<JobFairShareVO> setShareEnabled(
            @Parameter(description = "招聘会 ID", required = true) @PathVariable String id,
            @Parameter(hidden = true)
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody JobFairShareStatusDTO request) {
        return Result.success(jobFairShareService.setEnabled(
                id, Boolean.TRUE.equals(request.getEnabled()), requestId));
    }
}
