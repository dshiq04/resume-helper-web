package com.jobtrack.application.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelProperty;

/**
 * Excel 导入的原始行：所有列先按字符串读取，再逐行转换与校验。
 *
 * <p>这样即使某个单元格类型不正确（例如「年度」填了文本），也只影响该行，
 * 可以在导入结果里返回「第 N 行：年度必须为数字」，而不是整份文件失败。</p>
 */
@Data
@Schema(description = "Excel 导入原始行：POST /api/applications/import 解析上传文件时的读取模型，"
        + "列序同导入模板（年度 / 投递类型 / 公司 / 投递地址 / 时间），五列全部按字符串接收再逐行转换校验")
public class ApplicationImportRow {

    @Schema(description = "「年度」列：按字符串读取，转换成正整数后作为投递年度；留空时按投递时间或当前年份补全，"
            + "非数字只让该行失败并提示「年度必须为数字，例如 2026」", example = "2027")
    @ExcelProperty("年度")
    private String year;

    @Schema(description = "「投递类型」列：必填，接受中文 春招 / 秋招 / 实习 / 社招 与英文 "
            + "spring / autumn / internship / social（大小写不敏感），非法值该行计入失败原因", example = "秋招")
    @ExcelProperty("投递类型")
    private String category;

    @Schema(description = "「公司」列：必填，去空格后作为投递记录的公司名称；空单元格该行按「公司名称不能为空」跳过",
            example = "字节跳动")
    @ExcelProperty("公司")
    private String company;

    @Schema(description = "「投递地址」列：必填，去空格后作为投递记录的投递链接；空单元格该行按「投递地址不能为空」跳过",
            example = "https://jobs.bytedance.com/experienced/position/7000000000/detail")
    @ExcelProperty("投递地址")
    private String link;

    @Schema(description = "「时间」列：投递时间，支持 yyyy-M-d、yyyy/M/d、yyyy-MM-dd HH:mm 与带秒的写法，"
            + "留空按导入当天时间；导入产生的记录状态固定为初筛（screening）", example = "2026-09-15 10:00")
    @ExcelProperty("时间")
    private String time;
}
