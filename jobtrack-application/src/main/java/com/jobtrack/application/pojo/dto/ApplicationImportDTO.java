package com.jobtrack.application.pojo.dto;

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
 * Excel 导入行：年度 / 投递类型 / 公司 / 投递地址 / 时间。
 * 样式注解同时用于生成导入模板。
 */
@Data
@HeadRowHeight(30)
@ContentRowHeight(22)
@HeadFontStyle(fontHeightInPoints = 12, bold = BooleanEnum.TRUE)
@ContentFontStyle(fontHeightInPoints = 11)
@Schema(description = "Excel 导入模板行：GET /api/applications/template 生成的「投递导入模板」表的列定义，"
        + "列序为 年度 / 投递类型 / 公司 / 投递地址 / 时间；本身不是 HTTP 请求体，读取上传文件用 ApplicationImportRow")
public class ApplicationImportDTO {

    @Schema(description = "「年度」列（第 1 列，列宽 10）：四位年份数字，留空时服务端按投递时间或当前年份补全",
            example = "2027")
    @ExcelProperty("年度")
    @ColumnWidth(10)
    @HeadStyle(horizontalAlignment = HorizontalAlignmentEnum.CENTER,
            verticalAlignment = VerticalAlignmentEnum.CENTER)
    private Integer year;

    @Schema(description = "「投递类型」列（第 2 列，列宽 14）：必填，模板已给该列加下拉校验，"
            + "取值 春招 / 秋招 / 实习 / 社招（导入时也接受 spring、autumn、internship、social）", example = "秋招")
    @ExcelProperty("投递类型")
    @ColumnWidth(14)
    @HeadStyle(horizontalAlignment = HorizontalAlignmentEnum.CENTER,
            verticalAlignment = VerticalAlignmentEnum.CENTER)
    private String category;

    @Schema(description = "「公司」列（第 3 列，列宽 26）：必填，对应投递记录的公司名称", example = "字节跳动")
    @ExcelProperty("公司")
    @ColumnWidth(26)
    @HeadStyle(horizontalAlignment = HorizontalAlignmentEnum.CENTER,
            verticalAlignment = VerticalAlignmentEnum.CENTER)
    private String company;

    @Schema(description = "「投递地址」列（第 4 列，列宽 46）：必填，对应投递记录的投递链接，原样保存不补协议",
            example = "https://jobs.bytedance.com/experienced/position/7000000000/detail")
    @ExcelProperty("投递地址")
    @ColumnWidth(46)
    @HeadStyle(horizontalAlignment = HorizontalAlignmentEnum.CENTER,
            verticalAlignment = VerticalAlignmentEnum.CENTER)
    private String link;

    @Schema(description = "「时间」列（第 5 列，列宽 20）：投递时间，建议填 yyyy-MM-dd，"
            + "留空则按导入当天时间记为投递时间", example = "2026-09-15")
    @ExcelProperty("时间")
    @ColumnWidth(20)
    @HeadStyle(horizontalAlignment = HorizontalAlignmentEnum.CENTER,
            verticalAlignment = VerticalAlignmentEnum.CENTER)
    private String time;
}
