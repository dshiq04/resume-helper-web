package com.jobtrack.application.controller;

import com.jobtrack.application.pojo.dto.ApplicationCollectionCreateDTO;
import com.jobtrack.application.pojo.dto.ApplicationCollectionItemAddDTO;
import com.jobtrack.application.pojo.dto.ApplicationCollectionUpdateDTO;
import com.jobtrack.application.pojo.vo.ApplicationCollectionItemVO;
import com.jobtrack.application.pojo.vo.ApplicationCollectionVO;
import com.jobtrack.application.service.ApplicationCollectionService;
import com.jobtrack.common.api.PageResult;
import com.jobtrack.common.api.Result;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 本人端投递集管理（需登录）。
 */
@RestController
@RequestMapping("/api/application-collections")
@RequiredArgsConstructor
public class ApplicationCollectionController {

    private final ApplicationCollectionService applicationCollectionService;

    /** 生成投递集，并同步写入 share_link 分享记录。 */
    @PostMapping
    public Result<ApplicationCollectionVO> create(
            @Valid @RequestBody ApplicationCollectionCreateDTO request) {
        return Result.success(applicationCollectionService.create(request));
    }

    @GetMapping
    public Result<List<ApplicationCollectionVO>> list() {
        return Result.success(applicationCollectionService.list());
    }

    @GetMapping("/{id}")
    public Result<ApplicationCollectionVO> get(@PathVariable String id) {
        return Result.success(applicationCollectionService.get(id));
    }

    /** 修改投递集基本信息（名称、有效期、公开方式、密码、评论设置）。 */
    @PutMapping("/{id}")
    public Result<ApplicationCollectionVO> update(@PathVariable String id,
                                                  @Valid @RequestBody
                                                  ApplicationCollectionUpdateDTO request) {
        return Result.success(applicationCollectionService.update(id, request));
    }

    /** 投递集子项分页：支持搜索与投递类型筛选。 */
    @GetMapping("/{id}/items")
    public Result<PageResult<ApplicationCollectionItemVO>> items(
            @PathVariable String id,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String category,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int pageSize) {
        return Result.success(applicationCollectionService.items(id, search, category, page, pageSize));
    }

    /** 新增投递到投递集：逐条校验投递存在、投递集存在且未重复。 */
    @PostMapping("/{id}/items")
    public Result<Map<String, Object>> addItems(@PathVariable String id,
                                                @Valid @RequestBody
                                                ApplicationCollectionItemAddDTO request) {
        return Result.success(Map.of("added", applicationCollectionService.addItems(id, request)));
    }

    /** 从投递集删除一条投递。 */
    @DeleteMapping("/{id}/items/{itemId}")
    public Result<Map<String, Object>> removeItem(@PathVariable String id,
                                                  @PathVariable String itemId) {
        applicationCollectionService.removeItem(id, itemId);
        return Result.success(Map.of("deleted", 1));
    }
}
