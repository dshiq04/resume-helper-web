package com.jobtrack.application.pojo.dto;

import com.jobtrack.application.excel.HyperlinkStringConverter;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelProperty;
import org.apache.fesod.sheet.annotation.write.style.ColumnWidth;
import org.apache.fesod.sheet.annotation.write.style.ContentFontStyle;
import org.apache.fesod.sheet.annotation.write.style.ContentRowHeight;
import org.apache.fesod.sheet.annotation.write.style.HeadFontStyle;
import org.apache.fesod.sheet.annotation.write.style.HeadRowHeight;
import org.apache.fesod.sheet.annotation.write.style.HeadStyle;
import org.apache.fesod.sheet.enums.BooleanEnum;
import org.apache.fesod.sheet.enums.poi.HorizontalAlignmentEnum;
import org.apache.fesod.sheet.enums.poi.VerticalAlignmentEnum;

/**
 * Excel 导出行：年份 / 投递类型 / 公司名称 / 投递链接 / 投递时间。
 * 列顺序与表头即导出文件的最终展示内容。
 */
@Data
@HeadRowHeight(30)
@ContentRowHeight(22)
@HeadFontStyle(fontHeightInPoints = 12, bold = BooleanEnum.TRUE)
@ContentFontStyle(fontHeightInPoints = 11)
@Schema(description = "Excel 导出行：GET /api/applications/export 生成的「投递台账」表的列定义，"
        + "按投递时间倒序，列序为 年份 / 投递类型 / 公司名称 / 投递链接 / 投递时间；"
        + "不是 HTTP 请求体，表头与导入模板不完全一致，回灌导入前需按模板调整列名")
public class ApplicationExportDTO {

    @Schema(description = "「年份」列（第 1 列，列宽 10）：取自投递记录的所属年度", example = "2027")
    @ExcelProperty("年份")
    @ColumnWidth(10)
    @HeadStyle(horizontalAlignment = HorizontalAlignmentEnum.CENTER,
            verticalAlignment = VerticalAlignmentEnum.CENTER)
    private Integer year;

    @Schema(description = "「投递类型」列（第 2 列，列宽 14）：导出为中文标签，spring 春招 / autumn 秋招 "
            + "/ internship 实习 / social 社招，类型缺失时按春招写入", example = "秋招")
    @ExcelProperty("投递类型")
    @ColumnWidth(14)
    @HeadStyle(horizontalAlignment = HorizontalAlignmentEnum.CENTER,
            verticalAlignment = VerticalAlignmentEnum.CENTER)
    private String category;

    @Schema(description = "「公司名称」列（第 3 列，列宽 26）：投递记录的公司名称", example = "字节跳动")
    @ExcelProperty("公司名称")
    @ColumnWidth(26)
    @HeadStyle(horizontalAlignment = HorizontalAlignmentEnum.CENTER,
            verticalAlignment = VerticalAlignmentEnum.CENTER)
    private String company;

    @Schema(description = "「投递链接」列（第 4 列，列宽 46）：由 HyperlinkStringConverter 渲染为可点击超链接",
            example = "https://jobs.bytedance.com/experienced/position/7000000000/detail")
    @ExcelProperty(value = "投递链接", converter = HyperlinkStringConverter.class)
    @ColumnWidth(46)
    @HeadStyle(horizontalAlignment = HorizontalAlignmentEnum.CENTER,
            verticalAlignment = VerticalAlignmentEnum.CENTER)
    private String link;

    @Schema(description = "「投递时间」列（第 5 列，列宽 20）：服务器时区的 yyyy-MM-dd HH:mm，无投递时间时留空",
            example = "2026-09-15 10:00")
    @ExcelProperty("投递时间")
    @ColumnWidth(20)
    @HeadStyle(horizontalAlignment = HorizontalAlignmentEnum.CENTER,
            verticalAlignment = VerticalAlignmentEnum.CENTER)
    private String time;
}
