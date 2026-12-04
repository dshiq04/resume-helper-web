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
 * 封禁记录。每次封禁新增一条记录，解除封禁时写入 unbannedAt，
 * 历史记录保留以便审计。封禁状态、时间与原因都从这里读取。
 */
@Data
@TableName("sys_user_ban")
@Schema(description = "封禁记录：一次封禁对应一行，对应 sys_user_ban 表。"
        + "解封只写 unbanned_at 而不删记录以便审计；登录与授权码校验依据未失效的记录判断封禁状态与提示语")
public class SysUserBan {

    @Schema(description = "封禁记录 ID（雪花算法字符串）", example = "1853216789901234581")
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @Schema(description = "被封禁账号所属租户（工作区）ID，由服务层写入；本表查询统一绕过租户拦截器，"
            + "按 user_id 检索", accessMode = Schema.AccessMode.READ_ONLY,
            example = "1853216789901234500")
    private String tenantId;

    @Schema(description = "被封禁的用户 ID，关联 sys_user.id；同一用户同一时刻只保留一条有效记录，"
            + "新增封禁会自动把旧记录标记为已解除", example = "1853216789901234501")
    private String userId;

    /** PERMANENT 永久 / TEMPORARY 暂时。 */
    @Schema(description = "封禁类型：PERMANENT 永久 / TEMPORARY 暂时；"
            + "暂时封禁必须给出未来的解封时间，为空时按 PERMANENT 处理",
            allowableValues = {"PERMANENT", "TEMPORARY"}, example = "TEMPORARY")
    private String banType;

    /** 封禁原因，展示给被封禁用户。 */
    @Schema(description = "封禁原因，选填，最长 255 字符；会原样展示给被封禁用户的提示中",
            example = "批量注册垃圾账号")
    private String reason;

    @Schema(description = "封禁生效时间，服务器时区的 ISO-8601，由服务层取当前时间写入",
            example = "2026-12-01T09:30:00")
    private LocalDateTime bannedAt;

    /** 暂时封禁的到期时间；永久封禁为空。 */
    @Schema(description = "暂时封禁的解封时间，服务器时区的 ISO-8601；永久封禁为空",
            example = "2027-01-15T00:00:00")
    private LocalDateTime banUntil;

    /** 手动解除封禁的时间；为空表示尚未手动解除。 */
    @Schema(description = "解除封禁的时间，为空表示该条尚未手动解除；到期自动失效不会回填它，"
            + "只是查询时不再命中", accessMode = Schema.AccessMode.READ_ONLY,
            example = "2026-12-20T18:00:00")
    private LocalDateTime unbannedAt;

    /** 执行封禁的管理员 ID。 */
    @Schema(description = "执行封禁的管理员用户 ID，系统自动封禁时为空",
            example = "1853216789901234502")
    private String operatorId;

    @Schema(description = "创建时间，由 MyBatis-Plus 在插入时自动填充",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-12-01T09:30:00")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
