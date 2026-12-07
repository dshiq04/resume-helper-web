package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.ApplicationChange;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Schema(description = "回收站条目：GET /api/trash 列表项，展示删除时保存的投递快照与完整状态时线，"
        + "供恢复前预览；恢复后将按新编号写回投递表")
public class TrashItemVO {

    @Schema(description = "回收站条目编号（deleted_applications.id），恢复与彻底删除接口使用它",
            accessMode = Schema.AccessMode.READ_ONLY, example = "1853216789901234575")
    private String id;

    @Schema(description = "删除前的原投递记录编号；多租户下恢复会生成新主键，此编号仅作溯源展示",
            accessMode = Schema.AccessMode.READ_ONLY, example = "1853216789901234560")
    private String originalId;

    @Schema(description = "公司名称：优先取删除快照，快照损坏时回退回收站冗余列",
            accessMode = Schema.AccessMode.READ_ONLY, example = "字节跳动")
    private String companyName;

    @Schema(description = "删除时的招聘类型：spring 春招 / autumn 秋招 / internship 实习 / social 社招",
            allowableValues = {"spring", "autumn", "internship", "social"},
            accessMode = Schema.AccessMode.READ_ONLY, example = "autumn")
    private String category;

    @Schema(description = "删除时的投递状态：pending 待投递 / screening 初筛 / written 笔试 / "
            + "interview 面试 / offer Offer / rejected 淘汰",
            allowableValues = {"pending", "screening", "written", "interview", "offer", "rejected"},
            accessMode = Schema.AccessMode.READ_ONLY, example = "rejected")
    private String status;

    @Schema(description = "删除时的投递链接", accessMode = Schema.AccessMode.READ_ONLY,
            example = "https://jobs.bytedance.com/experienced/position/7000000000/detail")
    private String link;

    @Schema(description = "删除时是否置顶，仅能从快照恢复；快照损坏时为 null",
            accessMode = Schema.AccessMode.READ_ONLY, example = "false")
    private Boolean pinned;

    @Schema(description = "删除时的投递时间，服务器时区 ISO-8601；恢复后年度为空时按它的年份回填",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-09-15T10:00:00")
    private LocalDateTime appliedAt;

    @Schema(description = "移入回收站的时间，列表按它倒序排列",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-12-01T08:20:00")
    private LocalDateTime deletedAt;

    @Schema(description = "删除时保存的完整状态时线（application_changes 快照，按变更时间升序），"
            + "恢复时原样写回；快照损坏时为空数组", accessMode = Schema.AccessMode.READ_ONLY)
    private List<ApplicationChange> history;
}
