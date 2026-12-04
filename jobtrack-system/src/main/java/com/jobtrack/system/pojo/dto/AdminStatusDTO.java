package com.jobtrack.system.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 管理员修改用户状态：正常 / 注销 / 封禁。
 */
@Data
@Schema(description = "用户状态变更：管理员封禁、注销或恢复账号，对应 PUT /api/admin/users/{id}/status；"
        + "封禁写入封禁记录表并同步 Redis，任何状态变更后该用户的全部登录会话立即失效")
public class AdminStatusDTO {

    /** NORMAL / CANCELLED / BANNED */
    @Schema(description = "目标账号状态，必填：NORMAL 正常（同时解封）/ CANCELLED 注销 / BANNED 封禁；"
            + "服务端转大写后校验白名单，不允许把当前登录的管理员设为非 NORMAL",
            requiredMode = Schema.RequiredMode.REQUIRED,
            allowableValues = {"NORMAL", "CANCELLED", "BANNED"}, example = "BANNED")
    @NotBlank(message = "请选择用户状态")
    private String status;

    /** 封禁类型：PERMANENT / TEMPORARY；status=BANNED 时必填。 */
    @Schema(description = "封禁类型，仅 status=BANNED 时生效：PERMANENT 永久封禁 / TEMPORARY 暂时封禁；"
            + "留空按永久处理，其他值报「不支持的封禁类型」",
            allowableValues = {"PERMANENT", "TEMPORARY"}, example = "TEMPORARY")
    private String banType;

    /** 暂时封禁的到期时间；永久封禁时为空。 */
    @Schema(description = "暂时封禁的解封时间，banType=TEMPORARY 时必填且必须晚于当前时间，"
            + "格式为服务器时区的 ISO-8601；永久封禁时忽略该字段", example = "2026-12-31T23:59:59")
    private LocalDateTime banUntil;

    /** 封禁原因，会展示给被封禁用户。 */
    @Schema(description = "封禁原因，选填，最长 255 字符；随封禁提示展示给被禁用的用户",
            example = "多次导出他人投递数据")
    @Size(max = 255, message = "封禁原因不能超过 255 个字符")
    private String reason;
}
