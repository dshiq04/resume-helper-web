package com.jobtrack.system.pojo.po;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 按租户隔离的键值配置，例如闲置自动锁定。
 */
@Data
@TableName("tenant_setting")
@Schema(description = "租户配置：按工作区隔离的键值配置项，对应 tenant_setting 表。"
        + "闲置自动锁定、每周投递目标等偏好都存在这里，读取走 Redis 缓存（30 分钟），写入时同步穿透更新")
public class TenantSetting {

    @Schema(description = "配置记录 ID（雪花算法字符串）", example = "1853216789901234583")
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @Schema(description = "所属租户（工作区）ID，与 settingKey 组成唯一索引；"
            + "查询条件由租户拦截器自动追加", accessMode = Schema.AccessMode.READ_ONLY,
            example = "1853216789901234500")
    private String tenantId;

    @Schema(description = "配置键，必填，最长 128 字符：preferences.idleLockEnabled 闲置自动锁定开关 "
            + "/ preferences.idleLockMinutes 闲置锁定分钟 / stats.weeklyGoal 每周投递目标；"
            + "键集合可扩展，实际取值可能超出该列表",
            allowableValues = {"preferences.idleLockEnabled", "preferences.idleLockMinutes",
                    "stats.weeklyGoal"}, example = "preferences.idleLockMinutes")
    private String settingKey;

    @Schema(description = "配置值，统一按字符串保存（TEXT）：布尔写 true / false，"
            + "数值写十进制字符串，例如锁定分钟取 1-240（默认 15）、每周目标默认 0", example = "15")
    private String settingValue;

    @Schema(description = "最后修改时间，每次写入自动刷新",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-12-01T08:20:00")
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
