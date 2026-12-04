package com.jobtrack.application.controller;

import com.jobtrack.common.api.Result;

import com.jobtrack.application.pojo.vo.ApplicationChangeVO;
import com.jobtrack.application.pojo.vo.ApplicationSuggestVO;
import com.jobtrack.application.pojo.vo.DuplicateGroupVO;
import com.jobtrack.application.pojo.dto.ApplicationDTO;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import org.springframework.format.annotation.DateTimeFormat;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ApplicationController {

    private final ApplicationService applicationService;
    private final ApplicationImportService applicationImportService;

    @GetMapping("/applications")
    public Result<PageResult<ApplicationRecord>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String channel,
            @RequestParam(required = false) String priority,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int pageSize) {
        return Result.success(applicationService.list(search, category, status, channel, priority,
                year, from, to, page, pageSize));
    }

    @GetMapping("/applications/template")
    public void template(HttpServletResponse response) throws IOException {
        writeFile(response, applicationImportService.template(),
                "resume-trail-import-template.xlsx");
    }

    @PostMapping("/applications/import")
    public Result<ImportResultVO> importApplications(@RequestParam("file") MultipartFile file) {
        return Result.success(applicationImportService.importFile(file));
    }

    /**
     * 导出投递记录：可按投递类型与投递时间范围筛选。
     * 不传参数时导出当前工作区的全部投递记录（注销账号前可用）。
     */
    @GetMapping("/applications/export")
    public void exportApplications(
            @RequestParam(required = false) List<String> categories,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            HttpServletResponse response) throws IOException {
        writeFile(response,
                applicationImportService.exportApplications(categories, from, to),
                "resume-trail-applications.xlsx");
    }

    private void writeFile(HttpServletResponse response, byte[] content, String fileName)
            throws IOException {
        response.setContentType(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");
        response.setContentLength(content.length);
        response.getOutputStream().write(content);
    }

    @GetMapping("/applications/years")
    public Result<com.jobtrack.application.pojo.vo.YearListVO> years() {
        return Result.success(applicationService.years());
    }

    /** 同公司同岗位重复投递检测：返回出现次数大于 1 的分组，用于合并提示。 */
    @GetMapping("/applications/duplicates")
    public Result<List<DuplicateGroupVO>> duplicates() {
        return Result.success(applicationService.duplicates());
    }

    @PostMapping("/applications")
    public Result<ApplicationRecord> create(@Valid @RequestBody ApplicationDTO request) {
        return Result.success(applicationService.create(request));
    }

    @GetMapping("/application/{id}")
    public Result<ApplicationRecord> get(@PathVariable String id) {
        return Result.success(applicationService.get(id));
    }

    @PutMapping("/application/{id}")
    public Result<ApplicationRecord> update(@PathVariable String id,
                                    @Valid @RequestBody ApplicationUpdateDTO request) {
        return Result.success(applicationService.update(id, request));
    }

    @DeleteMapping("/application/{id}")
    public Result<Map<String, Object>> delete(@PathVariable String id) {
        applicationService.delete(id);
        return Result.success(Map.of("deleted", 1));
    }

    @PostMapping("/applications/batch-delete")
    public Result<Map<String, Object>> batchDelete(@Valid @RequestBody IdsDTO request) {
        return Result.success(Map.of("deleted", applicationService.batchDelete(request.getIds())));
    }

    @PatchMapping("/applications/batch-status")
    public Result<Map<String, Object>> batchStatus(@Valid @RequestBody BatchStatusDTO request) {
        return Result.success(Map.of("updated", applicationService.batchStatus(request.getIds(), request.getStatus())));
    }

    @PatchMapping("/applications/batch-category")
    public Result<Map<String, Object>> batchCategory(@Valid @RequestBody BatchCategoryDTO request) {
        return Result.success(Map.of("updated", applicationService.batchCategory(request.getIds(), request.getCategory())));
    }

    @GetMapping("/applications/companies")
    public Result<Map<String, Object>> companies(@RequestParam(required = false) String search) {
        return Result.success(Map.of("items", applicationService.companySuggestions(search)));
    }

    /** 事项表单公司搜索联想：返回匹配的投递记录（含编号、类型、年度），按年度降序分页。 */
    @GetMapping("/applications/suggest")
    public Result<PageResult<ApplicationSuggestVO>> suggest(
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return Result.success(applicationService.suggest(search, page, pageSize));
    }

    @GetMapping("/application/{id}/history")
    public Result<HistoryVO> history(@PathVariable String id) {
        return Result.success(applicationService.history(id));
    }

    @PostMapping("/application/{id}/history")
    public Result<Map<String, Object>> appendHistory(@PathVariable String id,
                                             @RequestBody Map<String, String> body) {
        List<ApplicationChangeVO> items = applicationService.appendHistory(
                id, body.get("status"), body.get("changedAt"));
        return Result.success(Map.of("items", items));
    }
}
