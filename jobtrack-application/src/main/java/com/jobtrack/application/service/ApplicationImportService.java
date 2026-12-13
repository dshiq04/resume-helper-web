package com.jobtrack.application.service;

import com.jobtrack.application.pojo.po.ApplicationRecord;
import com.jobtrack.application.pojo.vo.ImportResultVO;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;

/**
 * 投递台账导入与导出（Excel / CSV / JSON）。
 */
public interface ApplicationImportService {

    byte[] template();

    ImportResultVO importFile(MultipartFile file);

    /**
     * 全字段 Excel 导出（与导入可往返）。
     *
     * @param categories 投递类型，为空表示全部类型
     * @param from       投递时间范围起点（含），为空表示不限
     * @param to         投递时间范围终点（含），为空表示不限
     */
    byte[] exportApplications(List<String> categories, LocalDate from, LocalDate to);

    /** CSV 导出（全字段，带 UTF-8 BOM，Excel 可直接打开）。 */
    byte[] exportCsv(List<String> categories, LocalDate from, LocalDate to);

    /** JSON 导出（全字段）。 */
    byte[] exportJson(List<String> categories, LocalDate from, LocalDate to);

    /** 供前端 PDF 模板使用的原始记录，筛选条件与导出一致。 */
    List<ApplicationRecord> exportRecords(List<String> categories, LocalDate from, LocalDate to);
}
