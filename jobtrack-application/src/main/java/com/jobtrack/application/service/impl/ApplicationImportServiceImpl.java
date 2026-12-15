package com.jobtrack.application.service.impl;

import com.jobtrack.application.service.ApplicationImportService;
import com.jobtrack.application.service.ApplicationService;

import com.jobtrack.application.pojo.dto.ApplicationImportDTO;
import com.jobtrack.application.pojo.dto.ApplicationImportRow;
import com.jobtrack.application.pojo.dto.ApplicationExportDTO;
import com.jobtrack.application.pojo.po.ApplicationRecord;
import com.jobtrack.application.pojo.dto.ApplicationDTO;
import com.jobtrack.application.pojo.vo.ImportResultVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.jobtrack.common.constant.DomainConstants;
import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
import com.jobtrack.common.util.JsonUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fesod.sheet.FesodSheet;
import org.apache.fesod.sheet.context.AnalysisContext;
import org.apache.fesod.sheet.read.listener.ReadListener;
import org.apache.fesod.sheet.write.handler.SheetWriteHandler;
import org.apache.fesod.sheet.write.metadata.holder.WriteSheetHolder;
import org.apache.fesod.sheet.write.metadata.holder.WriteWorkbookHolder;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipFile;
import org.apache.commons.compress.utils.SeekableInMemoryByteChannel;
import org.apache.poi.ss.usermodel.DataValidation;
import org.apache.poi.ss.usermodel.DataValidationConstraint;
import org.apache.poi.ss.usermodel.DataValidationHelper;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.usermodel.XSSFDataValidation;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;

/**
 * 投递台账 Excel 导入与导出：模板列为 年度 / 投递类型 / 公司 / 投递地址 / 时间。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ApplicationImportServiceImpl implements ApplicationImportService {

    private static final long MAX_BYTES = 10L * 1024 * 1024;
    /** 解压后总大小上限，防止压缩炸弹。 */
    private static final long MAX_UNCOMPRESSED_BYTES = 100L * 1024 * 1024;
    private static final int MAX_ZIP_ENTRIES = 2000;
    private static final int MAX_ROWS = 5000;
    private static final String[] TEMPLATE_CATEGORIES = {"春招", "秋招", "实习", "社招"};
    /** 下拉与默认行高覆盖到第 1000 行，足够日常导入使用。 */
    private static final int TEMPLATE_VALIDATION_LAST_ROW = 999;
    private static final List<DateTimeFormatter> TIME_FORMATS = List.of(
            DateTimeFormatter.ofPattern("yyyy-M-d"),
            DateTimeFormatter.ofPattern("yyyy/M/d"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
            DateTimeFormatter.ofPattern("yyyy-M-d HH:mm"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy-M-d HH:mm:ss"));

    private final ApplicationService applicationService;
    private final com.jobtrack.application.mapper.ApplicationRecordMapper applicationRecordMapper;

    public byte[] template() {
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            FesodSheet.write(output, ApplicationImportDTO.class)
                    .registerWriteHandler(new TemplateSheetWriteHandler())
                    .sheet("投递导入模板")
                    .doWrite(List.of());
            return output.toByteArray();
        } catch (Exception exception) {
            throw BusinessException.internal(ErrorCodes.TEMPLATE_FAILED, "生成导入模板失败");
        }
    }

    /**
     * 按界面选择的投递类型与时间范围导出投递记录。
     * 类型为空时导出全部；时间范围为空的一侧不限制。
     */
    @Override
    public byte[] exportApplications(List<String> categories, LocalDate from, LocalDate to) {
        List<ApplicationRecord> records = exportRecords(categories, from, to);
        List<ApplicationExportDTO> rows = new ArrayList<>();
        for (ApplicationRecord record : records) {
            rows.add(toExportRow(record));
        }
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            FesodSheet.write(output, ApplicationExportDTO.class)
                    .sheet("投递台账")
                    .doWrite(rows);
            return output.toByteArray();
        } catch (Exception exception) {
            log.error("导出投递台账失败", exception);
            throw BusinessException.internal(ErrorCodes.EXPORT_FAILED, "导出投递台账失败");
        }
    }

    @Override
    public byte[] exportCsv(List<String> categories, LocalDate from, LocalDate to) {
        List<ApplicationRecord> records = exportRecords(categories, from, to);
        String[] headers = {
                "年度", "投递类型", "公司", "投递地址", "时间", "状态", "岗位名称",
                "投递渠道", "工作城市", "薪资范围", "联系人", "联系方式", "工作方式",
                "优先级", "面试轮次", "下次跟进", "备注", "置顶", "创建时间", "更新时间"
        };
        StringBuilder builder = new StringBuilder();
        // UTF-8 BOM：Excel 直接双击打开 CSV 时不会乱码。
        builder.append('\uFEFF');
        builder.append(String.join(",", headers)).append("\r\n");
        for (ApplicationRecord record : records) {
            ApplicationExportDTO row = toExportRow(record);
            Object[] values = {
                    row.getYear(), row.getCategory(), row.getCompany(), row.getLink(),
                    row.getTime(), row.getStatus(), row.getPosition(), row.getChannel(),
                    row.getCity(), row.getSalary(), row.getContact(), row.getContactInfo(),
                    row.getWorkMode(), row.getPriority(), row.getInterviewRound(),
                    row.getNextActionAt(), row.getNotes(), row.getPinned(),
                    row.getCreatedAt(), row.getUpdatedAt()
            };
            for (int index = 0; index < values.length; index++) {
                if (index > 0) {
                    builder.append(',');
                }
                builder.append(csvValue(values[index]));
            }
            builder.append("\r\n");
        }
        return builder.toString().getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public byte[] exportJson(List<String> categories, LocalDate from, LocalDate to) {
        try {
            String json = JsonUtils.mapper().writerWithDefaultPrettyPrinter()
                    .writeValueAsString(exportRecords(categories, from, to));
            return json.getBytes(StandardCharsets.UTF_8);
        } catch (Exception exception) {
            log.error("导出投递台账 JSON 失败", exception);
            throw BusinessException.internal(ErrorCodes.EXPORT_FAILED, "导出 JSON 失败");
        }
    }

    @Override
    public List<ApplicationRecord> exportRecords(List<String> categories, LocalDate from,
                                                 LocalDate to) {
        LambdaQueryWrapper<ApplicationRecord> query = Wrappers.<ApplicationRecord>lambdaQuery()
                .orderByDesc(ApplicationRecord::getAppliedAt);
        List<String> normalizedCategories = normalizeCategories(categories);
        if (!normalizedCategories.isEmpty()) {
            query.in(ApplicationRecord::getCategory, normalizedCategories);
        }
        if (from != null) {
            query.ge(ApplicationRecord::getAppliedAt, from.atStartOfDay());
        }
        if (to != null) {
            // 结束日期按整天包含，导出 to 当天 23:59:59 之前的记录。
            query.lt(ApplicationRecord::getAppliedAt, to.plusDays(1).atStartOfDay());
        }
        return applicationRecordMapper.selectList(query);
    }

    private ApplicationExportDTO toExportRow(ApplicationRecord record) {
        DateTimeFormatter timeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
        ApplicationExportDTO row = new ApplicationExportDTO();
        row.setYear(record.getApplyYear());
        row.setCategory(categoryLabel(record.getCategory()));
        row.setCompany(record.getCompanyName());
        row.setLink(record.getLink());
        row.setTime(record.getAppliedAt() == null
                ? "" : record.getAppliedAt().format(timeFormatter));
        row.setStatus(statusLabel(record.getStatus()));
        row.setPosition(record.getPosition());
        row.setChannel(record.getChannel());
        row.setCity(record.getCity());
        row.setSalary(record.getSalary());
        row.setContact(record.getContact());
        row.setContactInfo(record.getContactInfo());
        row.setWorkMode(record.getWorkMode());
        row.setPriority(record.getPriority());
        row.setInterviewRound(record.getInterviewRound());
        row.setNextActionAt(record.getNextActionAt() == null
                ? "" : record.getNextActionAt().format(timeFormatter));
        row.setNotes(record.getNotes());
        row.setPinned(Boolean.TRUE.equals(record.getPinned()) ? "是" : "否");
        row.setCreatedAt(record.getCreatedAt() == null
                ? "" : record.getCreatedAt().format(timeFormatter));
        row.setUpdatedAt(record.getUpdatedAt() == null
                ? "" : record.getUpdatedAt().format(timeFormatter));
        return row;
    }

    private String csvValue(Object value) {
        if (value == null) {
            return "";
        }
        String text = String.valueOf(value);
        if (text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r")) {
            return '"' + text.replace("\"", "\"\"") + '"';
        }
        return text;
    }

    /**
     * 过滤空值与未知类型，「全部」或空集合都表示不限制类型。
     */
    private List<String> normalizeCategories(List<String> categories) {
        if (categories == null || categories.isEmpty()) {
            return List.of();
        }
        List<String> normalized = new ArrayList<>();
        for (String category : categories) {
            String value = DomainConstants.normalize(category);
            if (value.isEmpty() || "all".equals(value)) {
                return List.of();
            }
            if (DomainConstants.isValidCategory(value)) {
                normalized.add(value);
            }
        }
        return normalized;
    }

    private String categoryLabel(String category) {
        if (category == null) {
            return "春招";
        }
        return switch (category.toLowerCase(Locale.ROOT)) {
            case "autumn" -> "秋招";
            case "internship" -> "实习";
            case "social" -> "社招";
            default -> "春招";
        };
    }

    public ImportResultVO importFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.FILE_REQUIRED, "请选择要导入的 Excel 文件");
        }
        if (file.getSize() > MAX_BYTES) {
            throw BusinessException.badRequest(ErrorCodes.FILE_TOO_LARGE, "文件不能超过 10 MB");
        }
        byte[] content;
        try {
            content = file.getBytes();
        } catch (Exception exception) {
            throw BusinessException.badRequest(ErrorCodes.FILE_UNREADABLE, "无法读取上传的文件");
        }
        requireExcel(file.getOriginalFilename(), content);

        List<ApplicationImportRow> rows = new ArrayList<>();
        try (InputStream input = new ByteArrayInputStream(content)) {
            FesodSheet.read(input, ApplicationImportRow.class, new ReadListener<ApplicationImportRow>() {
                @Override
                public void invoke(ApplicationImportRow row, AnalysisContext context) {
                    if (row != null) {
                        rows.add(row);
                    }
                }

                @Override
                public void doAfterAllAnalysed(AnalysisContext context) {
                    // 无需额外处理。
                }
            }).sheet().doRead();
        } catch (Exception exception) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_EXCEL,
                    "无法解析 Excel，请使用提供的模板");
        }
        if (rows.size() > MAX_ROWS) {
            throw BusinessException.badRequest(ErrorCodes.TOO_MANY_ROWS,
                    "单次最多导入 " + MAX_ROWS + " 行，请拆分后重试");
        }

        int imported = 0;
        int skipped = 0;
        List<String> errors = new ArrayList<>();
        for (int index = 0; index < rows.size(); index++) {
            ApplicationImportRow row = rows.get(index);
            try {
                applicationService.create(toRequest(row), null);
                imported++;
            } catch (BusinessException exception) {
                skipped++;
                addError(errors, index, exception.getMessage());
            } catch (Exception exception) {
                skipped++;
                addError(errors, index, "该行数据不完整");
            }
        }
        return new ImportResultVO(imported, skipped, rows.size(), errors);
    }

    /**
     * 只接受真正的 Excel 文件：先看扩展名，再看文件头（xlsx 为 ZIP 的 PK，
     * 旧版 xls 为 OLE2 的 D0 CF 11 E0），避免把 .txt 之类的文件当成“0 行”导入。
     */
    private void requireExcel(String filename, byte[] content) {
        String name = filename == null ? "" : filename.trim().toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        String extension = dot < 0 ? "" : name.substring(dot + 1);
        if (!"xlsx".equals(extension) && !"xls".equals(extension)) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_FILE_TYPE,
                    "仅支持 .xlsx / .xls 格式的 Excel 文件，请使用提供的模板");
        }
        if (!looksLikeExcel(content)) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_FILE_TYPE,
                    "文件内容不是有效的 Excel，请使用提供的模板");
        }
    }

    private boolean looksLikeExcel(byte[] content) {
        if (content == null || content.length < 4) {
            return false;
        }
        // xlsx：ZIP 容器（PK\x03\x04 / PK\x05\x06 / PK\x07\x08）。
        if (content[0] == 'P' && content[1] == 'K') {
            return isValidXlsx(content);
        }
        // xls：OLE2 复合文档。
        return content.length >= 8
                && (content[0] & 0xFF) == 0xD0 && (content[1] & 0xFF) == 0xCF
                && (content[2] & 0xFF) == 0x11 && (content[3] & 0xFF) == 0xE0
                && (content[4] & 0xFF) == 0xA1 && (content[5] & 0xFF) == 0xB1
                && (content[6] & 0xFF) == 0x1A && (content[7] & 0xFF) == 0xE1;
    }

    /**
     * 校验 xlsx 的 OOXML 结构并限制解压规模，避免仅凭 PK 头就放行任意 ZIP
     * （压缩炸弹 / 非 Excel 内容）。
     *
     * <p>Fesod 写出的 xlsx 在本地文件头中把未压缩大小记为 0，但中央目录中的
     * 大小是正确的。{@link java.util.zip.ZipInputStream} 顺序读取时会据此认为
     * 条目已经结束，遇到真实数据就抛 “invalid entry size”；因此这里改用基于
     * 中央目录的 {@link ZipFile}，既能读取系统自己生成的模板与导出文件，也能
     * 继续限制条目数与解压总大小。</p>
     */
    private boolean isValidXlsx(byte[] content) {
        boolean hasContentTypes = false;
        boolean hasWorkbook = false;
        int entries = 0;
        long totalUncompressed = 0;
        try (ZipFile zip = ZipFile.builder()
                .setSeekableByteChannel(new SeekableInMemoryByteChannel(content))
                .get()) {
            Enumeration<ZipArchiveEntry> items = zip.getEntries();
            while (items.hasMoreElements()) {
                ZipArchiveEntry entry = items.nextElement();
                entries++;
                if (entries > MAX_ZIP_ENTRIES) {
                    return false;
                }
                String name = entry.getName();
                if ("[Content_Types].xml".equals(name)) {
                    hasContentTypes = true;
                }
                if ("xl/workbook.xml".equals(name)) {
                    hasWorkbook = true;
                }
                // 逐个读取条目并统计真实解压大小，避免伪造中央目录大小绕过压缩炸弹限制。
                try (InputStream entryInput = zip.getInputStream(entry)) {
                    byte[] buffer = new byte[8192];
                    int read;
                    while ((read = entryInput.read(buffer)) != -1) {
                        totalUncompressed += read;
                        if (totalUncompressed > MAX_UNCOMPRESSED_BYTES) {
                            return false;
                        }
                    }
                }
            }
        } catch (Exception exception) {
            return false;
        }
        return hasContentTypes && hasWorkbook;
    }

    private ApplicationDTO toRequest(ApplicationImportRow row) {
        String company = trim(row.getCompany());
        if (company.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.COMPANY_REQUIRED, "公司名称不能为空");
        }
        String link = trim(row.getLink());
        if (link.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.LINK_REQUIRED, "投递地址不能为空");
        }
        LocalDateTime appliedAt = parseTime(row.getTime());

        ApplicationDTO request = new ApplicationDTO();
        request.setCompanyName(company);
        request.setLink(link);
        request.setCategory(mapCategory(row.getCategory()));
        request.setStatus(mapStatus(row.getStatus()));
        request.setYear(parseYear(row.getYear(), appliedAt));
        request.setAppliedAt(appliedAt == null ? null : appliedAt.toString());
        request.setPosition(trimOrNull(row.getPosition()));
        request.setChannel(trimOrNull(row.getChannel()));
        request.setCity(trimOrNull(row.getCity()));
        request.setSalary(trimOrNull(row.getSalary()));
        request.setContact(trimOrNull(row.getContact()));
        request.setContactInfo(trimOrNull(row.getContactInfo()));
        request.setWorkMode(trimOrNull(row.getWorkMode()));
        request.setPriority(trimOrNull(row.getPriority()));
        request.setInterviewRound(parseInteger(row.getInterviewRound(), "面试轮次"));
        LocalDateTime nextAction = parseTime(row.getNextActionAt());
        request.setNextActionAt(nextAction == null ? null : nextAction.toString());
        request.setNotes(trimOrNull(row.getNotes()));
        request.setPinned(parseBoolean(row.getPinned()));
        return request;
    }

    private String statusLabel(String status) {
        if (status == null) {
            return "初筛";
        }
        return switch (status.toLowerCase(Locale.ROOT)) {
            case "pending" -> "待定";
            case "written" -> "笔试";
            case "interview" -> "面试";
            case "offer" -> "Offer";
            case "rejected" -> "淘汰";
            default -> "初筛";
        };
    }

    private String mapStatus(String raw) {
        String value = trim(raw).toLowerCase(Locale.ROOT);
        if (value.isEmpty()) {
            return DomainConstants.STATUS_SCREENING;
        }
        return switch (value) {
            case "pending", "待定", "待投递" -> DomainConstants.STATUS_PENDING;
            case "screening", "初筛" -> DomainConstants.STATUS_SCREENING;
            case "written", "笔试" -> DomainConstants.STATUS_WRITTEN;
            case "interview", "面试" -> DomainConstants.STATUS_INTERVIEW;
            case "offer", "录用", "已录用" -> DomainConstants.STATUS_OFFER;
            case "rejected", "淘汰", "已淘汰" -> DomainConstants.STATUS_REJECTED;
            default -> throw BusinessException.badRequest(ErrorCodes.INVALID_STATUS,
                    "状态不存在，请填写：待定、初筛、笔试、面试、Offer、淘汰");
        };
    }

    private Integer parseInteger(String raw, String field) {
        String value = trim(raw);
        if (value.isEmpty()) {
            return null;
        }
        try {
            String normalized = value.endsWith(".0")
                    ? value.substring(0, value.length() - 2) : value;
            return Integer.parseInt(normalized);
        } catch (NumberFormatException exception) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_PARAMS,
                    field + "必须为数字");
        }
    }

    private Boolean parseBoolean(String raw) {
        String value = trim(raw).toLowerCase(Locale.ROOT);
        if (value.isEmpty()) {
            return Boolean.FALSE;
        }
        return value.equals("是") || value.equals("true") || value.equals("1")
                || value.equals("yes") || value.equals("y");
    }

    private String trimOrNull(String value) {
        String text = trim(value);
        return text.isEmpty() ? null : text;
    }

    /**
     * 「年度」以字符串读入后逐行转换，类型错误只影响当前行。
     * 留空时按投递时间（或当前年份）补全，保持原有行为。
     */
    private Integer parseYear(String raw, LocalDateTime appliedAt) {
        String value = trim(raw);
        if (value.isEmpty()) {
            return appliedAt == null ? LocalDate.now().getYear() : appliedAt.getYear();
        }
        String normalized = value.endsWith(".0")
                ? value.substring(0, value.length() - 2) : value;
        try {
            int year = Integer.parseInt(normalized);
            if (year <= 0) {
                throw new NumberFormatException("year must be positive");
            }
            return year;
        } catch (NumberFormatException exception) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_YEAR, "年度必须为数字，例如 2026");
        }
    }

    private String mapCategory(String raw) {
        String value = trim(raw).toLowerCase(Locale.ROOT);
        if (value.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.CATEGORY_REQUIRED,
                    "投递类型不能为空，请填写：春招、秋招、实习、社招");
        }
        return switch (value) {
            case "spring", "春招" -> DomainConstants.CATEGORY_SPRING;
            case "autumn", "秋招" -> DomainConstants.CATEGORY_AUTUMN;
            case "internship", "实习" -> DomainConstants.CATEGORY_INTERNSHIP;
            case "social", "社招", "社会招聘" -> DomainConstants.CATEGORY_SOCIAL;
            default -> throw BusinessException.badRequest(ErrorCodes.CATEGORY_INVALID,
                    "投递类型不存在，请填写：春招、秋招、实习、社招");
        };
    }

    private LocalDateTime parseTime(String raw) {
        String value = trim(raw);
        if (value.isEmpty()) {
            return null;
        }
        for (DateTimeFormatter formatter : TIME_FORMATS) {
            try {
                if (value.length() <= 10) {
                    return LocalDate.parse(value, formatter).atStartOfDay();
                }
                return LocalDateTime.parse(value, formatter);
            } catch (Exception ignored) {
                // 尝试下一个格式。
            }
        }
        throw BusinessException.badRequest(ErrorCodes.INVALID_TIME, "时间格式应为 yyyy-MM-dd");
    }

    private void addError(List<String> errors, int index, String message) {
        if (errors.size() < 20) {
            errors.add("第 " + (index + 2) + " 行：" + message);
        }
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }

    /**
     * 生成模板时的样式补充：统一数据行默认行高，并给「投递类型」列加下拉校验。
     */
    private static final class TemplateSheetWriteHandler implements SheetWriteHandler {

        @Override
        public void afterSheetCreate(WriteWorkbookHolder workbookHolder, WriteSheetHolder sheetHolder) {
            Sheet sheet = sheetHolder.getSheet();
            sheet.setDefaultRowHeightInPoints(22f);

            DataValidationHelper helper = sheet.getDataValidationHelper();
            DataValidationConstraint constraint =
                    helper.createExplicitListConstraint(TEMPLATE_CATEGORIES);
            // 第 2 行到第 1000 行，B 列（投递类型）。
            CellRangeAddressList range = new CellRangeAddressList(
                    1, TEMPLATE_VALIDATION_LAST_ROW, 1, 1);
            DataValidation validation = helper.createValidation(constraint, range);
            validation.setShowErrorBox(true);
            validation.setErrorStyle(DataValidation.ErrorStyle.STOP);
            validation.createErrorBox("投递类型不正确", "请从下拉列表中选择：春招、秋招、实习、社招");
            validation.setShowPromptBox(true);
            validation.createPromptBox("投递类型", "请选择：春招、秋招、实习、社招");
            // XSSF 的 showDropDown 标记语义与 HSSF 相反。
            validation.setSuppressDropDownArrow(validation instanceof XSSFDataValidation);
            sheet.addValidationData(validation);
        }
    }
}
