package com.jobtrack.application.pojo.po;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 回收站条目。完整快照放在 payloadJson 中，便于以后继续加字段而不用改回收站表。
 */
@Data
@TableName("deleted_applications")
@Schema(description = "回收站条目：投递记录被删除时保留的整体快照，对应 deleted_applications 表。"
        + "完整内容存在 payloadJson 中，恢复投递与清理回收站都依据它；本实体只服务于回收站内部逻辑")
public class DeletedApplication {

    @Schema(description = "回收站条目 ID（雪花算法字符串），恢复与彻底删除接口使用它",
            example = "1853216789901234572")
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @JsonIgnore
    private String tenantId;

    @Schema(description = "原投递记录 ID；恢复时会生成新的投递编号，不复用它",
            example = "1853216789901234567")
    private String originalId;

    @Schema(description = "冗余保存的公司名称，便于回收站列表不解析快照也能展示与搜索", example = "字节跳动")
    private String companyName;

    @Schema(description = "冗余保存的投递类型：spring 春招 / autumn 秋招 / internship 实习 / social 社招",
            allowableValues = {"spring", "autumn", "internship", "social"}, example = "autumn")
    private String category;

    @Schema(description = "删除时所处的投递状态：pending 待投递 / screening 初筛 / written 笔试 "
            + "/ interview 面试 / offer Offer / rejected 淘汰",
            allowableValues = {"pending", "screening", "written", "interview", "offer", "rejected"},
            example = "rejected")
    private String status;

    @Schema(description = "冗余保存的投递链接，最长 2048 字符",
            example = "https://jobs.bytedance.com/experienced/position/7000000000/detail")
    private String link;

    @Schema(description = "投递完整快照的 JSON 字符串（LONGTEXT），结构为 TrashPayload："
            + "application 是投递记录全部字段，history 是状态里程碑数组；解析失败时恢复接口报数据已损坏",
            example = "{\"application\":{\"companyName\":\"字节跳动\"},\"history\":[]}",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String payloadJson;

    @Schema(description = "移入回收站的时间，服务器时区的 ISO-8601，列表按它倒序排列",
            example = "2026-12-01T08:20:00")
    private LocalDateTime deletedAt;

    @Schema(description = "创建时间，由 MyBatis-Plus 在插入时自动填充",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-12-01T08:20:00")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
