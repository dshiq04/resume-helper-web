package com.jobtrack.application.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "投递状态时间线：详情接口 history 区块的返回模型，"
        + "按阶段顺序排列节点，附带缺失阶段提示、初筛停留天数与投递时间")
public class HistoryVO {

    @Schema(description = "时间线节点列表：先按阶段先后（pending 待投递 / screening 初筛 / written 笔试 "
            + "/ interview 面试 / offer 与 rejected 并列终态）再按变更时间升序；"
            + "笔试 / 面试出现多轮时同一阶段按时间正序排列并返回 round 轮次编号；"
            + "高于当前状态的残留记录与互斥终态记录会被过滤，当前状态缺节点时自动补一条",
            accessMode = Schema.AccessMode.READ_ONLY)
    private List<ApplicationChangeVO> items;

    @Schema(description = "必经链路上缺失的状态列表，取值同投递状态；用于提示用户补录历史。"
            + "时间线里已存在更低阶段记录时不提示缺失，此时为空数组",
            allowableValues = {"pending", "screening", "written", "interview", "offer", "rejected"},
            accessMode = Schema.AccessMode.READ_ONLY)
    private List<String> missingStatuses;

    @Schema(description = "停留在初筛的天数：从最后一次进入 screening 的时间（没有时间线记录时取投递时间）"
            + "算到当前服务器时间；当前状态不是初筛时固定为 0",
            example = "7", accessMode = Schema.AccessMode.READ_ONLY)
    private int screeningDays;

    @Schema(description = "该投递的投递时间，服务器时区的 ISO-8601；时间线缺少待定节点时作为起点",
            example = "2026-09-15T10:00:00", accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime appliedAt;
}
