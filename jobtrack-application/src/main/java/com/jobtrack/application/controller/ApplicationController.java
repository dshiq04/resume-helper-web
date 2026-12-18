package com.jobtrack.application.controller;

import com.jobtrack.common.api.Result;

import com.jobtrack.application.pojo.vo.ApplicationChangeVO;
import com.jobtrack.application.pojo.vo.ApplicationSuggestVO;
import com.jobtrack.application.pojo.vo.DuplicateGroupVO;
import com.jobtrack.application.pojo.dto.ApplicationDTO;
import com.jobtrack.application.pojo.dto.ApplicationHistoryAppendDTO;
import com.jobtrack.application.pojo.dto.ApplicationUpdateDTO;
import com.jobtrack.application.pojo.dto.BatchCategoryDTO;
import com.jobtrack.application.pojo.dto.BatchStatusDTO;
import com.jobtrack.application.pojo.vo.HistoryVO;
import com.jobtrack.application.pojo.dto.IdsDTO;
import com.jobtrack.application.pojo.po.ApplicationRecord;
import com.jobtrack.application.pojo.vo.ImportResultVO;
import com.jobtrack.application.service.ApplicationImportService;
import com.jobtrack.application.service.ApplicationService;
import com.jobtrack.common.api.PageResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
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
import org.springframework.web.multipart.MultipartFile;

import org.springframework.format.annotation.DateTimeFormat;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 投递台账：增删改查、批量操作与 Excel 导入导出。
 */
@Tag(name = "投递台账", description = """
        求职投递记录的主数据接口：多条件分页查询、单条增删改查、批量删除/改状态/改类型、
        年度选项、重复投递检测、公司名与投递记录联想、状态时间线查询与补录，
        以及 Excel 模板下载、批量导入与条件导出。

        受授权码 applications 数据范围约束。所有写操作都会清理投递、年度、统计、仪表盘与日历缓存。
        删除采用软删除：记录连同时间线快照进入回收站（见「回收站」分组），可恢复。""")
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearer-jwt")
public class ApplicationController {

    /** 防重复提交的请求标识请求头：由前端 axios 统一生成 UUID 后随请求发送。 */
    private static final String REQUEST_ID_HEADER = "X-Request-Id";

    private final ApplicationService applicationService;
    private final ApplicationImportService applicationImportService;

    @Operation(summary = "分页查询投递记录", operationId = "listApplications", description = """
            台账列表。search 为全文关键字，同时模糊匹配公司名称、投递链接、岗位、备注、
            城市、渠道、薪资与联系人（大小写不敏感）；category、status、channel、priority、year
            为精确筛选；from / to 按投递时间 appliedAt 划定闭区间。

            排序：置顶优先，其次投递时间倒序。pageSize 服务端收敛到 1-100。
            category 或 status 非法、结束时间早于开始时间时返回 400。
            结果走 Spring Cache，返回前按当前时间补算 statusDays 与 screeningDays。""")
    @GetMapping("/applications")
    public Result<PageResult<ApplicationRecord>> list(
            @Parameter(description = "全文关键字：公司 / 岗位 / 链接 / 备注 / 城市 / 渠道 / 薪资 / 联系人")
            @RequestParam(required = false) String search,
            @Parameter(description = "投递类型精确筛选：spring 春招 / autumn 秋招 / internship 实习 / social 社招",
                    schema = @Schema(allowableValues = {"spring", "autumn", "internship", "social"},
                            example = "autumn"))
            @RequestParam(required = false) String category,
            @Parameter(description = "投递状态精确筛选：pending / screening / written / interview / offer / rejected",
                    schema = @Schema(allowableValues = {"pending", "screening", "written",
                            "interview", "offer", "rejected"}, example = "interview"))
            @RequestParam(required = false) String status,
            @Parameter(description = "投递渠道精确筛选，如 官网 / 内推 / Boss直聘", example = "内推")
            @RequestParam(required = false) String channel,
            @Parameter(description = "优先级精确筛选：high / medium / low", example = "high")
            @RequestParam(required = false) String priority,
            @Parameter(description = "投递年度，如 2027；留空表示不限年度", example = "2027")
            @RequestParam(required = false) Integer year,
            @Parameter(description = "投递时间起（含）：yyyy-MM-dd 或 ISO 日期时间", example = "2026-09-01")
            @RequestParam(required = false) String from,
            @Parameter(description = "投递时间止（含）：必须不早于 from", example = "2026-12-31")
            @RequestParam(required = false) String to,
            @Parameter(description = "页码，从 1 开始", example = "1")
            @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页条数，最大 100", example = "10")
            @RequestParam(defaultValue = "10") int pageSize) {
        return Result.success(applicationService.list(search, category, status, channel, priority,
                year, from, to, page, pageSize));
    }

    @Operation(summary = "下载 Excel 导入模板", operationId = "downloadImportTemplate", description = """
            返回 .xlsx 模板二进制流（不包裹统一响应结构）。列顺序固定为
            年度 / 投递类型 / 公司 / 投递地址 / 时间，其中「投递类型」列带下拉校验
            （春招、秋招、实习、社招），填错会在校验框中提示。""")
    @ApiResponses(@ApiResponse(responseCode = "200", description = "xlsx 文件流",
            content = @Content(mediaType =
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
            headers = @Header(name = "Content-Disposition", description = "attachment 文件名")))
    @GetMapping("/applications/template")
    public void template(HttpServletResponse response) throws IOException {
        writeFile(response, applicationImportService.template(),
                "resume-trail-import-template.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    }

    @Operation(summary = "Excel 批量导入投递", operationId = "importApplications", description = """
            上传按模板填写的 .xlsx（multipart/form-data）。每列先按字符串读取再逐行转换校验，
            因此单元格类型错误只影响该行，不会让整份文件失败。

            返回 ImportResultVO：成功条数、跳过条数、总行数与错误明细（最多 20 条，
            形如「第 N 行：年度必须为数字」）。导入的记录同样进入当前工作区并刷新统计缓存。""")
    @PostMapping("/applications/import")
    public Result<ImportResultVO> importApplications(
            @Parameter(description = "Excel 文件（.xlsx），按模板列顺序填写", required = true)
            @RequestParam("file") MultipartFile file) {
        return Result.success(applicationImportService.importFile(file));
    }

    /**
     * 导出投递记录：可按投递类型与投递时间范围筛选。
     * 不传参数时导出当前工作区的全部投递记录（注销账号前可用）。
     */
    @Operation(summary = "导出投递记录", operationId = "exportApplications", description = """
            导出投递记录：可按投递类型与投递时间范围筛选，支持 xlsx / csv / json 三种格式。
            不传参数时导出当前工作区的全部投递记录（注销账号前可用）。

            xlsx 为全字段格式，可直接回灌导入（表头与导入行一致）；csv 带 UTF-8 BOM；
            json 为 ApplicationRecord 数组。通过 Content-Disposition 传递文件名，前端直接落盘。""")
    @GetMapping("/applications/export")
    public void exportApplications(
            @Parameter(description = "投递类型，可重复传参多选；留空表示全部类型",
                    array = @ArraySchema(schema = @Schema(
                            allowableValues = {"spring", "autumn", "internship", "social"})))
            @RequestParam(required = false) List<String> categories,
            @Parameter(description = "投递时间起（含）", example = "2026-01-01")
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "投递时间止（含）", example = "2026-12-31")
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @Parameter(description = "导出格式：xlsx / csv / json", example = "xlsx")
            @RequestParam(defaultValue = "xlsx") String format,
            HttpServletResponse response) throws IOException {
        String normalized = format == null ? "xlsx" : format.trim().toLowerCase();
        switch (normalized) {
            case "csv" -> writeFile(response,
                    applicationImportService.exportCsv(categories, from, to),
                    "resume-trail-applications.csv", "text/csv;charset=UTF-8");
            case "json" -> writeFile(response,
                    applicationImportService.exportJson(categories, from, to),
                    "resume-trail-applications.json", "application/json;charset=UTF-8");
            default -> writeFile(response,
                    applicationImportService.exportApplications(categories, from, to),
                    "resume-trail-applications.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        }
    }

    @Operation(summary = "查询导出数据", operationId = "exportApplicationRecords", description = """
            返回与导出接口相同筛选条件的原始投递记录数组，供前端 PDF 模板直接渲染。
            不分页，通常只用于当前工作区规模内的导出。""")
    @GetMapping("/applications/export-data")
    public Result<List<ApplicationRecord>> exportData(
            @RequestParam(required = false) List<String> categories,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return Result.success(applicationImportService.exportRecords(categories, from, to));
    }

    private void writeFile(HttpServletResponse response, byte[] content, String fileName,
                           String contentType) throws IOException {
        response.setContentType(contentType);
        response.setHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");
        response.setContentLength(content.length);
        response.getOutputStream().write(content);
    }

    @Operation(summary = "查询可选年度", operationId = "listApplicationYears", description = """
            返回当前工作区实际存在投递记录的年度集合（去重、倒序），供统计页与台账页的年度筛选器使用，
            避免出现没有数据的空年度选项。""")
    @GetMapping("/applications/years")
    public Result<com.jobtrack.application.pojo.vo.YearListVO> years() {
        return Result.success(applicationService.years());
    }

    /** 同公司同岗位重复投递检测：返回出现次数大于 1 的分组，用于合并提示。 */
    @Operation(summary = "检测重复投递", operationId = "listDuplicateApplications", description = """
            同公司同岗位重复投递检测：返回出现次数大于 1 的分组，用于合并提示。
            分组键为公司名 + 岗位名（去首尾空格、大小写不敏感），组内按投递时间正序，
            便于判断哪一条是需要保留的主记录。""")
    @GetMapping("/applications/duplicates")
    public Result<List<DuplicateGroupVO>> duplicates() {
        return Result.success(applicationService.duplicates());
    }

    @Operation(summary = "新增投递记录", operationId = "createApplication", description = """
            新建一条投递。只有公司名称与投递链接必填（投递类型与状态也必须选择），其余字段选填；
            服务端统一 trim 并把空串归一为 NULL。nextActionAt 接受本地时间或带偏移的 ISO 字符串，
            由服务端换算到服务器时区；到期后会在仪表盘生成待处理事项。

            幂等：从请求头 X-Request-Id 读取前端生成的 UUID，同一标识重复提交返回 409。""")
    @PostMapping("/applications")
    public Result<ApplicationRecord> create(
            @Parameter(description = "幂等请求标识（UUID），来自请求头 X-Request-Id",
                    required = true, example = "6f1c1b2e-5a4d-4c9f-9a77-2d0e8f3c4b51")
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody ApplicationDTO request) {
        return Result.success(applicationService.create(request, requestId));
    }

    @Operation(summary = "查询投递详情", operationId = "getApplication", description = """
            按投递记录 ID 读取单条记录，含状态持续天数等派生字段；记录不存在或不属于当前工作区返回 404。""")
    @GetMapping("/application/{id}")
    public Result<ApplicationRecord> get(
            @Parameter(description = "投递记录 ID", required = true)
            @PathVariable String id) {
        return Result.success(applicationService.get(id));
    }

    @Operation(summary = "修改投递记录", operationId = "updateApplication", description = """
            全量更新一条投递。与新增的区别：选填字段传 null 或空串会被真正写回 NULL
            （字段声明了 updateStrategy = ALWAYS），因此前端清空输入框即可清除该项。
            状态变更会同步影响时间线与统计。

            幂等：从请求头 X-Request-Id 读取前端生成的 UUID，同一标识重复提交返回 409。""")
    @PutMapping("/application/{id}")
    public Result<ApplicationRecord> update(
            @Parameter(description = "投递记录 ID", required = true)
            @PathVariable String id,
            @Parameter(description = "幂等请求标识（UUID），来自请求头 X-Request-Id",
                    required = true, example = "6f1c1b2e-5a4d-4c9f-9a77-2d0e8f3c4b51")
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody ApplicationUpdateDTO request) {
        return Result.success(applicationService.update(id, request, requestId));
    }

    @Operation(summary = "删除投递记录", operationId = "deleteApplication", description = """
            软删除：记录连同完整状态时间线以 JSON 快照写入回收站后删除原记录，
            随时可在回收站恢复（恢复时会分配新的记录 ID）。返回 deleted=1。

            幂等：从请求头 X-Request-Id 读取前端生成的 UUID，同一标识重复提交返回 409。""")
    @DeleteMapping("/application/{id}")
    public Result<Map<String, Object>> delete(
            @Parameter(description = "投递记录 ID", required = true)
            @PathVariable String id,
            @Parameter(description = "幂等请求标识（UUID），来自请求头 X-Request-Id",
                    required = true, example = "6f1c1b2e-5a4d-4c9f-9a77-2d0e8f3c4b51")
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId) {
        applicationService.delete(id, requestId);
        return Result.success(Map.of("deleted", 1));
    }

    @Operation(summary = "批量删除投递记录", operationId = "batchDeleteApplications", description = """
            按 ID 集合批量软删除，逐条走回收站快照逻辑，返回实际删除条数；
            不存在或不属于当前工作区的 ID 会被跳过。""")
    @PostMapping("/applications/batch-delete")
    public Result<Map<String, Object>> batchDelete(@Valid @RequestBody IdsDTO request) {
        return Result.success(Map.of("deleted", applicationService.batchDelete(request.getIds())));
    }

    @Operation(summary = "批量修改投递状态", operationId = "batchUpdateStatus", description = """
            把选中的多条投递统一改为目标状态，返回实际更新条数。
            状态取值必须是 pending / screening / written / interview / offer / rejected 之一，
            否则返回 400。""")
    @PatchMapping("/applications/batch-status")
    public Result<Map<String, Object>> batchStatus(@Valid @RequestBody BatchStatusDTO request) {
        return Result.success(Map.of("updated", applicationService.batchStatus(request.getIds(), request.getStatus())));
    }

    @Operation(summary = "批量修改投递类型", operationId = "batchUpdateCategory", description = """
            把选中的多条投递统一改为目标招聘类型（春招 / 秋招 / 实习 / 社招），返回实际更新条数，
            用于导入后快速归类。""")
    @PatchMapping("/applications/batch-category")
    public Result<Map<String, Object>> batchCategory(@Valid @RequestBody BatchCategoryDTO request) {
        return Result.success(Map.of("updated", applicationService.batchCategory(request.getIds(), request.getCategory())));
    }

    @Operation(summary = "公司名补全建议", operationId = "listCompanySuggestions", description = """
            表单里的公司名称自动补全：按关键字对历史公司名去重匹配，
            名称正序最多返回 20 条，包装在 items 数组中。""")
    @GetMapping("/applications/companies")
    public Result<Map<String, Object>> companies(
            @Parameter(description = "公司名关键字，留空返回最近的 20 个去重公司名")
            @RequestParam(required = false) String search) {
        return Result.success(Map.of("items", applicationService.companySuggestions(search)));
    }

    /** 事项表单公司搜索联想：返回匹配的投递记录（含编号、类型、年度），按年度降序分页。 */
    @Operation(summary = "投递记录联想", operationId = "suggestApplications", description = """
            事项表单公司搜索联想：返回匹配的投递记录（含编号、类型、年度），按年度降序分页。
            只返回表单需要的精简字段，pageSize 上限 50，避免新建事项时误选同名公司的历史投递。""")
    @GetMapping("/applications/suggest")
    public Result<PageResult<ApplicationSuggestVO>> suggest(
            @Parameter(description = "公司名关键字，大小写不敏感模糊匹配")
            @RequestParam(required = false) String search,
            @Parameter(description = "页码，从 1 开始", example = "1")
            @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页条数，最大 50", example = "20")
            @RequestParam(defaultValue = "20") int pageSize) {
        return Result.success(applicationService.suggest(search, page, pageSize));
    }

    @Operation(summary = "查询状态时间线", operationId = "getApplicationHistory", description = """
            返回该投递的完整阶段时间线：按 pending → screening → written → interview →
            offer / rejected 的顺序组织，含每个阶段的日期、与上一阶段的间隔天数与停留天数。
            投递不存在时返回 404。""")
    @GetMapping("/application/{id}/history")
    public Result<HistoryVO> history(
            @Parameter(description = "投递记录 ID", required = true)
            @PathVariable String id) {
        return Result.success(applicationService.history(id));
    }

    @Operation(summary = "补录状态时间线", operationId = "appendApplicationHistory", description = """
            历史记录缺失时补录某个阶段的到达时间。请求体为 {status, changedAt}：
            status 必须是合法投递状态，changedAt 留空取服务器当前时间，
            支持 yyyy-MM-dd、yyyy-MM-dd HH:mm:ss 与带偏移的 ISO 字符串。

            到达该阶段之前缺失的中间阶段会按规则自动补齐（如补 interview 会连带补齐
            pending / screening / written），返回补全后的全部时间线条目。""")
    @PostMapping("/application/{id}/history")
    public Result<Map<String, Object>> appendHistory(
            @Parameter(description = "投递记录 ID", required = true)
            @PathVariable String id,
            @Parameter(description = "补录内容：status 目标状态，changedAt 到达时间（可留空）", required = true)
            @Valid @RequestBody ApplicationHistoryAppendDTO body) {
        List<ApplicationChangeVO> items = applicationService.appendHistory(
                id, body.getStatus(), body.getChangedAt());
        return Result.success(Map.of("items", items));
    }

    @Operation(summary = "删除状态时间线记录", operationId = "deleteApplicationHistory", description = """
            删除指定的一条时间线记录。删除当前状态节点且剩余记录中不再有该状态时，
            按剩余时间线中的最高阶段回退投递状态；若没有剩余记录则回退为待定。
            同时解除待处理事项对该时间线记录的关联。""")
    @DeleteMapping("/application/{id}/history/{changeId}")
    public Result<HistoryVO> deleteHistory(
            @Parameter(description = "投递记录 ID", required = true)
            @PathVariable String id,
            @Parameter(description = "时间线记录 ID", required = true)
            @PathVariable String changeId) {
        return Result.success(applicationService.deleteHistory(id, changeId));
    }
}
