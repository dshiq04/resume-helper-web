package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.ApplicationChange;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 时间线节点，附带与上一阶段的间隔和在该状态停留的天数。
 */
@Data
@Schema(description = "时间线节点：投递的一次状态变更记录，用于详情接口的状态时间轴与补录历史后回写的完整时间线")
public class ApplicationChangeVO {

    @Schema(description = "时间线记录 ID；历史缺失时按当前状态补全的节点尚未落库，此字段为空",
            example = "1853216789901234568")
    private String id;

    @Schema(description = "所属投递记录 ID，与详情接口的投递编号一致", example = "1853216789901234567")
    private String applicationId;

    @Schema(description = "该节点对应的投递状态：pending 待投递 / screening 初筛 / written 笔试 "
            + "/ interview 面试 / offer Offer / rejected 淘汰",
            allowableValues = {"pending", "screening", "written", "interview", "offer", "rejected"},
            example = "interview")
    private String status;

    @Schema(description = "进入该状态的时间，服务器时区的 ISO-8601（秒为 0 时省略秒位）",
            example = "2026-09-15T10:00:00")
    private String changedAt;

    @Schema(description = "同一投递的笔试 / 面试出现多轮时，当前节点是第几轮（从 1 开始按时间顺序编号）；"
            + "单轮或其他状态为空", example = "2")
    private Integer round;

    @Schema(description = "与上一节点的时间差天数（向下取整，负值按 0 计）；首个节点不计算，补录历史接口返回的"
            + "时间线也不计算此字段，均为空",
            example = "5", accessMode = Schema.AccessMode.READ_ONLY)
    private Integer daysSincePrevious;

    @Schema(description = "在该状态停留的天数：有下一节点时算到下一节点时间，最后一个节点算到当前服务器时间；"
            + "补录历史接口返回的时间线不计算此字段",
            example = "7", accessMode = Schema.AccessMode.READ_ONLY)
    private Integer daysInStatus;

    public static ApplicationChangeVO of(ApplicationChange change) {
        ApplicationChangeVO view = new ApplicationChangeVO();
        view.setId(change.getId());
        view.setApplicationId(change.getApplicationId());
        view.setStatus(change.getStatus());
        view.setChangedAt(change.getChangedAt() == null ? null : change.getChangedAt().toString());
        return view;
    }
}
