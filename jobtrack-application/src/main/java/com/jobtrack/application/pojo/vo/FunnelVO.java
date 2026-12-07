package com.jobtrack.application.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Schema(description = "阶段转化漏斗：统计页漏斗接口的返回模型，含各阶段到达人数与转化率、"
        + "平均推进天数与各公司的面试/Offer 对比，结果按筛选条件缓存")
public class FunnelVO {

    @Schema(description = "筛选范围内的投递记录总数，作为各阶段转化率的分母；包含已淘汰记录",
            example = "120", accessMode = Schema.AccessMode.READ_ONLY)
    private long total;
    @Schema(description = "漏斗节点，固定按 applied 投递 / screening 初筛 / written 笔试 / interview 面试 / "
            + "offer Offer 的顺序给出；阶段数只采信真实时间线并按实际到达的最高阶段补齐前置阶段，"
            + "因此单调递减",
            accessMode = Schema.AccessMode.READ_ONLY)
    private List<FunnelStage> stages;
    @Schema(description = "投递到首次面试的平均天数：逐条按（面试时间 - 投递时间）的小时数除以 24 取整后求平均，"
            + "保留 1 位小数；只统计两个时间都存在且不为负的样本，无样本时为 0",
            example = "12.5", accessMode = Schema.AccessMode.READ_ONLY)
    private double averageDaysToInterview;
    @Schema(description = "首次面试到 Offer 的平均天数，口径同上；没有样本时为 0",
            example = "18.0", accessMode = Schema.AccessMode.READ_ONLY)
    private double averageInterviewToOffer;
    @Schema(description = "各公司漏斗：按投递条数降序、公司名升序取前 12 家；"
            + "公司名为空的记录统一归到占位符「—」",
            accessMode = Schema.AccessMode.READ_ONLY)
    private List<CompanyFunnel> companies;
    @Schema(description = "到达过面试阶段的记录数（含后续拿到 Offer 的），即 stages 中 interview 节点的 count",
            example = "30", accessMode = Schema.AccessMode.READ_ONLY)
    private long interviewCount;
    @Schema(description = "到达过 Offer 阶段的记录数，即 stages 中 offer 节点的 count",
            example = "4", accessMode = Schema.AccessMode.READ_ONLY)
    private long offerCount;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "漏斗节点：一个阶段的到达人数与转化率")
    public static class FunnelStage {
        @Schema(description = "阶段标识：applied 已投递（首节点，恒为全量） / screening 初筛 / written 笔试 "
                + "/ interview 面试 / offer Offer；不含待定与淘汰",
                allowableValues = {"applied", "screening", "written", "interview", "offer"},
                example = "interview", accessMode = Schema.AccessMode.READ_ONLY)
        private String key;
        @Schema(description = "到达过该阶段的投递记录数", example = "30",
                accessMode = Schema.AccessMode.READ_ONLY)
        private long count;
        @Schema(description = "转化率百分数（0-100，保留 1 位小数）：本阶段记录数除以投递总数，"
                + "不是相对上一阶段；投递总数为 0 时返回 0", example = "25.0",
                accessMode = Schema.AccessMode.READ_ONLY)
        private double conversion;
    }

    @Data
    @Schema(description = "公司维度漏斗：单家企业的投递量与面试、Offer 转化对比")
    public static class CompanyFunnel {
        @Schema(description = "公司名称（去首尾空格后的原值），为空时显示为占位符「—」",
                example = "字节跳动", accessMode = Schema.AccessMode.READ_ONLY)
        private String company;
        @Schema(description = "该企业在本筛选范围内的投递记录数", example = "6",
                accessMode = Schema.AccessMode.READ_ONLY)
        private long total;
        @Schema(description = "到达面试或 Offer 的投递数（到 Offer 必然经过面试）", example = "2",
                accessMode = Schema.AccessMode.READ_ONLY)
        private long interviews;
        @Schema(description = "拿到 Offer 的投递数", example = "1", accessMode = Schema.AccessMode.READ_ONLY)
        private long offers;
        @Schema(description = "面试率百分数（保留 1 位小数）：面试数除以该企业投递数，投递数为 0 时返回 0",
                example = "33.3", accessMode = Schema.AccessMode.READ_ONLY)
        private double interviewRate;
        @Schema(description = "面试转 Offer 率百分数：Offer 数除以面试数，面试数为 0 时返回 0",
                example = "50.0", accessMode = Schema.AccessMode.READ_ONLY)
        private double interviewToOfferRate;
        @Schema(description = "Offer 率百分数：Offer 数除以该企业投递数，投递数为 0 时返回 0",
                example = "16.7", accessMode = Schema.AccessMode.READ_ONLY)
        private double offerRate;
    }
}
