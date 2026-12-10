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

    @Schema(description = "「年度」列（第 1 列，列宽 10）：取自投递记录的所属年度；与导入模板同名，可直接回灌",
            example = "2027")
    @ExcelProperty("年度")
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

    @Schema(description = "「公司」列（第 3 列，列宽 26）：投递记录的公司名称；与导入模板同名", example = "字节跳动")
    @ExcelProperty("公司")
    @ColumnWidth(26)
    @HeadStyle(horizontalAlignment = HorizontalAlignmentEnum.CENTER,
            verticalAlignment = VerticalAlignmentEnum.CENTER)
    private String company;

    @Schema(description = "「投递地址」列（第 4 列，列宽 46）：由 HyperlinkStringConverter 渲染为可点击超链接；与导入模板同名",
            example = "https://jobs.bytedance.com/experienced/position/7000000000/detail")
    @ExcelProperty(value = "投递地址", converter = HyperlinkStringConverter.class)
    @ColumnWidth(46)
    @HeadStyle(horizontalAlignment = HorizontalAlignmentEnum.CENTER,
            verticalAlignment = VerticalAlignmentEnum.CENTER)
    private String link;

    @Schema(description = "「时间」列（第 5 列，列宽 20）：服务器时区的 yyyy-MM-dd HH:mm，无投递时间时留空；与导入模板同名",
            example = "2026-09-15 10:00")
    @ExcelProperty("时间")
    @ColumnWidth(20)
    @HeadStyle(horizontalAlignment = HorizontalAlignmentEnum.CENTER,
            verticalAlignment = VerticalAlignmentEnum.CENTER)
    private String time;

    // ==================== 全字段导出（与导入可往返） ====================

    @Schema(description = "「状态」列：待定 / 初筛 / 笔试 / 面试 / Offer / 淘汰")
    @ExcelProperty("状态")
    @ColumnWidth(12)
    private String status;

    @Schema(description = "「岗位名称」列")
    @ExcelProperty("岗位名称")
    @ColumnWidth(26)
    private String position;

    @Schema(description = "「投递渠道」列")
    @ExcelProperty("投递渠道")
    @ColumnWidth(16)
    private String channel;

    @Schema(description = "「工作城市」列")
    @ExcelProperty("工作城市")
    @ColumnWidth(16)
    private String city;

    @Schema(description = "「薪资范围」列")
    @ExcelProperty("薪资范围")
    @ColumnWidth(18)
    private String salary;

    @Schema(description = "「联系人」列")
    @ExcelProperty("联系人")
    @ColumnWidth(16)
    private String contact;

    @Schema(description = "「联系方式」列")
    @ExcelProperty("联系方式")
    @ColumnWidth(24)
    private String contactInfo;

    @Schema(description = "「工作方式」列：onsite / hybrid / remote")
    @ExcelProperty("工作方式")
    @ColumnWidth(14)
    private String workMode;

    @Schema(description = "「优先级」列：high / medium / low")
    @ExcelProperty("优先级")
    @ColumnWidth(12)
    private String priority;

    @Schema(description = "「面试轮次」列")
    @ExcelProperty("面试轮次")
    @ColumnWidth(12)
    private Integer interviewRound;

    @Schema(description = "「下次跟进」列")
    @ExcelProperty("下次跟进")
    @ColumnWidth(20)
    private String nextActionAt;

    @Schema(description = "「备注」列")
    @ExcelProperty("备注")
    @ColumnWidth(40)
    private String notes;

    @Schema(description = "「置顶」列：是 / 否")
    @ExcelProperty("置顶")
    @ColumnWidth(10)
    private String pinned;

    @Schema(description = "「创建时间」列")
    @ExcelProperty("创建时间")
    @ColumnWidth(20)
    private String createdAt;

    @Schema(description = "「更新时间」列")
    @ExcelProperty("更新时间")
    @ColumnWidth(20)
    private String updatedAt;
}
