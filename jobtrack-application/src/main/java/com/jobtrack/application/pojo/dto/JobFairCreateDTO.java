package com.jobtrack.application.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 新增招聘会请求。
 *
 * <p>名称、省市区、详细地点、开始与结束时间为必填；预期企业数量与备注可选。
 * requestId 不再放在请求体中，由 axios 通过请求头 {@code X-Request-Id} 发送，
 * 服务端写入数据库唯一索引用于识别二次请求。</p>
 */
@Data
@Schema(description = "新增招聘会：POST /api/job-fairs 的请求体。名称、省市区、详细地点与起止时间必填；"
        + "防重复提交的 requestId 由请求头 X-Request-Id 发送，不放在请求体中")
public class JobFairCreateDTO {

    @Schema(description = "招聘会名称，必填，最长 128 字符",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "2027 届秋季校园招聘会")
    @NotBlank(message = "请输入招聘会名称")
    @Size(max = 128, message = "招聘会名称不能超过 128 个字符")
    private String name;

    @Schema(description = "省 / 直辖市，必填，最长 64 字符；由前端级联选择器产生",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "广东省")
    @NotBlank(message = "请选择省份")
    @Size(max = 64, message = "省份不能超过 64 个字符")
    private String province;

    @Schema(description = "城市，必填，最长 64 字符；由前端级联选择器产生",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "深圳市")
    @NotBlank(message = "请选择城市")
    @Size(max = 64, message = "城市不能超过 64 个字符")
    private String city;

    @Schema(description = "区 / 县，必填，最长 64 字符；由前端级联选择器产生",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "南山区")
    @NotBlank(message = "请选择区县")
    @Size(max = 64, message = "区县不能超过 64 个字符")
    private String district;

    @Schema(description = "详细地点（街道、场馆、楼层等），必填，最长 255 字符",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "深圳湾体育中心 1 号馆")
    @NotBlank(message = "请输入详细地点")
    @Size(max = 255, message = "详细地点不能超过 255 个字符")
    private String address;

    @Schema(description = "预期企业数量，可选，必须为非负整数", example = "120")
    @Min(value = 0, message = "预期企业数量不能为负数")
    @Max(value = 1_000_000, message = "预期企业数量不能超过 1000000")
    private Integer expectedCompanyCount;

    @Schema(description = "招聘会开始时间，必填，ISO-8601 的日期时间（服务器时区）",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12-20T09:00:00")
    @NotNull(message = "请选择招聘会开始时间")
    private LocalDateTime startAt;

    @Schema(description = "招聘会结束时间，必填且必须晚于开始时间",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12-20T17:00:00")
    @NotNull(message = "请选择招聘会结束时间")
    private LocalDateTime endAt;

    @Schema(description = "备注：想投的岗位、同行人、交通方式等，可选，最长 1000 字符",
            example = "重点关注后端与基础架构岗位")
    @Size(max = 1000, message = "备注不能超过 1000 个字符")
    private String remarks;

    /** 校验用派生属性，不是请求字段，文档中隐藏。 */
    @AssertTrue(message = "结束时间必须晚于开始时间")
    @Schema(hidden = true)
    public boolean isRangeValid() {
        return startAt == null || endAt == null || endAt.isAfter(startAt);
    }
}
