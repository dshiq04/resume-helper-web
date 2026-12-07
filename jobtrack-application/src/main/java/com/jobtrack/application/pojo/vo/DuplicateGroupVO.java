package com.jobtrack.application.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 同公司同岗位重复投递检测分组：
 * 一组代表「同一企业 + 同一岗位（忽略大小写，岗位可空）」下的多条投递记录，
 * 前端据此给出合并 / 清理提示。
 */
@Data
@Schema(description = "重复投递分组：同企业同岗位（忽略大小写）的多条投递归为一组，"
        + "供台账顶部的合并与清理提示使用；只返回出现 2 条及以上的分组")
public class DuplicateGroupVO {

    @Schema(description = "分组内的企业名称，取最早一条投递的原值（未做大小写归一）",
            example = "字节跳动", accessMode = Schema.AccessMode.READ_ONLY)
    private String companyName;

    @Schema(description = "分组内的岗位名称，取最早一条投递的原值；"
            + "岗位为空的记录只与其他同企业且岗位为空的记录合并",
            example = "后端开发工程师", accessMode = Schema.AccessMode.READ_ONLY)
    private String position;

    @Schema(description = "组内重复的投递记录，按投递时间升序；整个列表按组内条数降序、"
            + "条数相同时按企业名称忽略大小写升序",
            accessMode = Schema.AccessMode.READ_ONLY)
    private List<DuplicateItem> items;

    @Data
    @Schema(description = "重复投递条目：判定是否合并所需的台账关键字段")
    public static class DuplicateItem {

        @Schema(description = "投递记录 ID，删除或跳转编辑时使用", example = "1853216789901234567")
        private String id;

        @Schema(description = "企业名称（可能大小写不同，分组时已忽略大小写）", example = "字节跳动")
        private String companyName;

        @Schema(description = "岗位名称，可为空", example = "后端开发工程师")
        private String position;

        @Schema(description = "该条投递的当前状态：pending 待投递 / screening 初筛 / written 笔试 "
                + "/ interview 面试 / offer Offer / rejected 淘汰",
                allowableValues = {"pending", "screening", "written", "interview", "offer", "rejected"},
                example = "screening")
        private String status;

        @Schema(description = "投递类型：spring 春招 / autumn 秋招 / internship 实习 / social 社招",
                allowableValues = {"spring", "autumn", "internship", "social"}, example = "autumn")
        private String category;

        @Schema(description = "投递所属年度", example = "2027")
        private Integer year;

        @Schema(description = "投递时间，服务器时区的 ISO-8601；组内按它升序排列",
                example = "2026-09-15T10:00:00")
        private LocalDateTime appliedAt;
    }
}
