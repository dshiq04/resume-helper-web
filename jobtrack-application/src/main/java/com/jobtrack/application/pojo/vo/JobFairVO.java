package com.jobtrack.application.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 招聘会视图：列表与详情共用。
 *
 * <p>列表中 {@code companies} 为空；查看详情时由服务端把招聘会基本信息与
 * 该招聘会下的意向企业组合在一起返回。状态根据服务器当前时间实时计算：
 * 未开始 / 即将开始（开始前 1 天内）/ 进行中 / 已结束。</p>
 */
@Data
@Schema(description = "招聘会：列表与详情共用的视图。status 由服务端按当前时间计算，"
        + "详情接口会额外返回 companies 意向企业列表")
public class JobFairVO {

    /** 未开始：距离开始时间超过 1 天。 */
    public static final String STATUS_NOT_STARTED = "not_started";
    /** 即将开始：开始时间在 1 天以内，但尚未开始。 */
    public static final String STATUS_COMING_SOON = "coming_soon";
    /** 进行中：当前时间已到开始时间且尚未到结束时间。 */
    public static final String STATUS_ONGOING = "ongoing";
    /** 已结束：当前时间已到结束时间。 */
    public static final String STATUS_ENDED = "ended";

    @Schema(description = "招聘会 ID", example = "1853216789901234570")
    private String id;

    @Schema(description = "类型：normal 普通招聘会 / private 私人投递", example = "normal")
    private String type;

    @Schema(description = "关联分享链接 UUID；招聘会尚未生成链接时为空",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String shareUuid;

    @Schema(description = "招聘会名称", example = "2027 届秋季校园招聘会")
    private String name;

    @Schema(description = "省 / 直辖市", example = "广东省")
    private String province;

    @Schema(description = "城市", example = "深圳市")
    private String city;

    @Schema(description = "区 / 县", example = "南山区")
    private String district;

    @Schema(description = "详细地点", example = "深圳湾体育中心 1 号馆")
    private String address;

    @Schema(description = "完整地点：省 + 市 + 区 + 详细地点，服务端拼接后便于列表直接展示",
            example = "广东省 深圳市 南山区 深圳湾体育中心 1 号馆", accessMode = Schema.AccessMode.READ_ONLY)
    private String location;

    @Schema(description = "预期企业数量，未填写时为空", example = "120")
    private Integer expectedCompanyCount;

    @Schema(description = "招聘会开始时间", example = "2026-12-20T09:00:00")
    private LocalDateTime startAt;

    @Schema(description = "招聘会结束时间", example = "2026-12-20T17:00:00")
    private LocalDateTime endAt;

    @Schema(description = "备注", example = "重点关注后端与基础架构岗位")
    private String remarks;

    @Schema(description = "状态：not_started 未开始 / coming_soon 即将开始（开始前 1 天内）/ "
            + "ongoing 进行中 / ended 已结束，由服务端按当前时间计算",
            allowableValues = {"not_started", "coming_soon", "ongoing", "ended"},
            accessMode = Schema.AccessMode.READ_ONLY, example = "coming_soon")
    private String status;

    @Schema(description = "已加入的意向企业数量", example = "8", accessMode = Schema.AccessMode.READ_ONLY)
    private long companyCount;

    @Schema(description = "公开链接是否处于启用状态；启用期间禁止修改或删除招聘会基本信息",
            example = "false", accessMode = Schema.AccessMode.READ_ONLY)
    private Boolean publicLinkEnabled;

    @Schema(description = "意向企业列表：仅详情接口返回，列表接口不返回",
            accessMode = Schema.AccessMode.READ_ONLY)
    private List<JobFairCompanyVO> companies;

    @Schema(description = "创建时间", accessMode = Schema.AccessMode.READ_ONLY,
            example = "2026-12-01T09:30:00")
    private LocalDateTime createdAt;

    @Schema(description = "最后修改时间", accessMode = Schema.AccessMode.READ_ONLY,
            example = "2026-12-05T18:12:00")
    private LocalDateTime updatedAt;

    /**
     * 计算招聘会状态。
     *
     * <p>结束时间早于等于当前时间 → 已结束；开始时间已到 → 进行中；
     * 开始时间在 24 小时内 → 即将开始；否则未开始。</p>
     */
    public static String resolveStatus(LocalDateTime startAt, LocalDateTime endAt,
                                       LocalDateTime now) {
        LocalDateTime current = now == null ? LocalDateTime.now() : now;
        if (endAt != null && !current.isBefore(endAt)) {
            return STATUS_ENDED;
        }
        if (startAt != null) {
            if (!current.isBefore(startAt)) {
                return STATUS_ONGOING;
            }
            if (!current.isBefore(startAt.minusDays(1))) {
                return STATUS_COMING_SOON;
            }
        }
        return STATUS_NOT_STARTED;
    }

    public static JobFairVO of(com.jobtrack.application.pojo.po.JobFair fair,
                               long companyCount,
                               List<JobFairCompanyVO> companies) {
        JobFairVO vo = new JobFairVO();
        vo.setId(fair.getId());
        vo.setType(fair.getType() == null
                ? com.jobtrack.application.pojo.po.JobFair.TYPE_NORMAL : fair.getType());
        vo.setName(fair.getName());
        vo.setProvince(fair.getProvince());
        vo.setCity(fair.getCity());
        vo.setDistrict(fair.getDistrict());
        vo.setAddress(fair.getAddress());
        vo.setLocation(buildLocation(fair));
        vo.setExpectedCompanyCount(fair.getExpectedCompanyCount());
        vo.setStartAt(fair.getStartAt());
        vo.setEndAt(fair.getEndAt());
        vo.setRemarks(fair.getRemarks());
        vo.setStatus(resolveStatus(fair.getStartAt(), fair.getEndAt(), LocalDateTime.now()));
        vo.setCompanyCount(companyCount);
        vo.setCompanies(companies);
        vo.setCreatedAt(fair.getCreatedAt());
        vo.setUpdatedAt(fair.getUpdatedAt());
        return vo;
    }

    private static String buildLocation(com.jobtrack.application.pojo.po.JobFair fair) {
        StringBuilder builder = new StringBuilder();
        append(builder, fair.getProvince());
        append(builder, fair.getCity());
        append(builder, fair.getDistrict());
        append(builder, fair.getAddress());
        return builder.toString();
    }

    private static void append(StringBuilder builder, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        if (builder.length() > 0) {
            builder.append(' ');
        }
        builder.append(value.trim());
    }
}
