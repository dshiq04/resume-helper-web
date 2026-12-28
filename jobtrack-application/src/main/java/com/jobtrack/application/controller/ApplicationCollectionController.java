package com.jobtrack.application.controller;

import com.jobtrack.application.pojo.dto.ApplicationCollectionCreateDTO;
import com.jobtrack.application.pojo.dto.ApplicationCollectionItemAddDTO;
import com.jobtrack.application.pojo.dto.ApplicationCollectionUpdateDTO;
import com.jobtrack.application.pojo.vo.ApplicationCollectionItemVO;
import com.jobtrack.application.pojo.vo.ApplicationCollectionVO;
import com.jobtrack.application.service.ApplicationCollectionService;
import com.jobtrack.common.api.PageResult;
import com.jobtrack.common.api.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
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
 * 本人端投递集管理（需登录）。
 */
@Tag(name = "投递集", description = """
        把多条投递打包成一个可分享的「投递集」（例如「2027 秋招 · 大厂投递进度」）：
        创建、列表、详情、基本信息维护、子项分页与增删。

        投递集与分享链接一体：创建时同步写入 share_link 分享记录并共用其 uuid、有效期、
        公开方式与评论设置，访客侧统一走「分享页-公开访问」。
        创建约束：至少 2 条不同投递、必须选择有效期、未公开时必须设置 6 位以内访问密码、
        开启匿名评论前必须先开启评论；requestId 命中唯一索引时按重复提交拒绝（409）。""")
@RestController
@RequestMapping("/api/application-collections")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearer-jwt")
public class ApplicationCollectionController {

    private static final String REQUEST_ID_HEADER = "X-Request-Id";

    private final ApplicationCollectionService applicationCollectionService;

    /** 生成投递集，并同步写入 share_link 分享记录。 */
    @Operation(summary = "创建投递集", operationId = "createApplicationCollection", description = """
            生成投递集，并同步写入 share_link 分享记录。校验顺序：requestId 必填 →
            有效期必填且结束晚于开始 → 未公开必须设密码 → 匿名评论依赖评论开关 →
            至少 2 条不同投递 → 逐条确认投递存在。

            requestId 有唯一索引，重复提交返回 409「请勿重复提交」；
            投递集或子项写入条数不符合预期即整体回滚，不会留下半截数据。""")
    @PostMapping
    public Result<ApplicationCollectionVO> create(
            @Parameter(hidden = true)
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody ApplicationCollectionCreateDTO request) {
        return Result.success(applicationCollectionService.create(request, requestId));
    }

    @Operation(summary = "查询投递集列表", operationId = "listApplicationCollections", description = """
            当前工作区的全部投递集，按创建时间倒序，附带每条的投递数量与分享状态，
            用于投递集管理页与「加入已有投递集」选择器。""")
    @GetMapping
    public Result<List<ApplicationCollectionVO>> list() {
        return Result.success(applicationCollectionService.list());
    }

    @Operation(summary = "查询投递集详情", operationId = "getApplicationCollection", description = """
            单个投递集的基本信息与分享设置（名称、有效期、公开方式、评论开关、分享 uuid）。
            不存在或不属于当前账号返回 404；子项列表请调用 items 接口分页获取。""")
    @GetMapping("/{id}")
    public Result<ApplicationCollectionVO> get(
            @Parameter(description = "投递集 ID", required = true)
            @PathVariable String id) {
        return Result.success(applicationCollectionService.get(id));
    }

    /** 修改投递集基本信息（名称、有效期、公开方式、密码、评论设置）。 */
    @Operation(summary = "修改投递集", operationId = "updateApplicationCollection", description = """
            修改投递集基本信息（名称、有效期、公开方式、密码、评论设置）。
            规则与创建一致，并额外要求 requestId；重复提交返回 409。
            关联分享链接处于已开启状态时禁止修改，需先在分享管理页关闭链接。
            变更会同步到关联的 share_link 并清理其门禁缓存，访客侧立即生效；
            分享记录缺失或更新条数不符时整体回滚。""")
    @PutMapping("/{id}")
    public Result<ApplicationCollectionVO> update(
            @Parameter(description = "投递集 ID", required = true)
            @PathVariable String id,
            @Parameter(hidden = true)
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody ApplicationCollectionUpdateDTO request) {
        return Result.success(applicationCollectionService.update(id, request, requestId));
    }

    /** 投递集子项分页：支持搜索与投递类型筛选。 */
    @Operation(summary = "分页查询投递集子项", operationId = "listApplicationCollectionItems", description = """
            投递集子项分页：支持搜索与投递类型筛选。
            按投递集内的人工排序（sortOrder）返回公司、岗位、状态与投递时间等摘要字段，
            即分享页访客看到的顺序。""")
    @GetMapping("/{id}/items")
    public Result<PageResult<ApplicationCollectionItemVO>> items(
            @Parameter(description = "投递集 ID", required = true)
            @PathVariable String id,
            @Parameter(description = "关键字：匹配公司或岗位名称")
            @RequestParam(required = false) String search,
            @Parameter(description = "投递类型筛选",
                    schema = @Schema(allowableValues = {"spring", "autumn", "internship", "social"}))
            @RequestParam(required = false) String category,
            @Parameter(description = "页码，从 1 开始", example = "1")
            @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页条数", example = "10")
            @RequestParam(defaultValue = "10") int pageSize) {
        return Result.success(applicationCollectionService.items(id, search, category, page, pageSize));
    }

    /** 新增投递到投递集：逐条校验投递存在、投递集存在且未重复。 */
    @Operation(summary = "向投递集添加投递", operationId = "addApplicationCollectionItems", description = """
            新增投递到投递集：逐条校验投递存在、投递集存在且未重复。
            任一校验不通过即中断并回滚：投递不存在返回 404，投递集不存在返回 404，
            已在集合中或命中唯一索引返回 409。新成员排在集合末尾（自动取下一个 sortOrder）。""")
    @PostMapping("/{id}/items")
    public Result<Map<String, Object>> addItems(
            @Parameter(description = "投递集 ID", required = true)
            @PathVariable String id,
            @Parameter(hidden = true)
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId,
            @Valid @RequestBody ApplicationCollectionItemAddDTO request) {
        return Result.success(Map.of("added", applicationCollectionService.addItems(id, request, requestId)));
    }

    /** 从投递集删除一条投递。 */
    @Operation(summary = "从投递集移除投递", operationId = "removeApplicationCollectionItem", description = """
            从投递集移除一条投递（只解绑集合关系，不删除投递记录本身，也不影响回收站）。
            投递集少于 2 条时分享页会失去合集意义，请谨慎移除；返回 deleted=1。""")
    @DeleteMapping("/{id}/items/{itemId}")
    public Result<Map<String, Object>> removeItem(
            @Parameter(description = "投递集 ID", required = true)
            @PathVariable String id,
            @Parameter(description = "投递集子项 ID", required = true)
            @PathVariable String itemId,
            @Parameter(hidden = true)
            @RequestHeader(value = REQUEST_ID_HEADER, required = false) String requestId) {
        applicationCollectionService.removeItem(id, itemId, requestId);
        return Result.success(Map.of("deleted", 1));
    }
}
