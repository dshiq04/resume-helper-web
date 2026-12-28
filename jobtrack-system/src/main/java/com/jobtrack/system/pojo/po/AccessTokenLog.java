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
 * 授权码使用日志。每次调用 /api/tokens/validate 都会写入一条，
 * 包括校验失败（不存在 / 过期 / 账号停用）的情况。
 */
@Data
@TableName("access_token_log")
@Schema(description = "授权码使用日志：每次调用校验接口追加一条流水，对应 access_token_log 表。"
        + "成功与失败（不存在 / 过期 / 停用 / 封禁）都会记录，供管理员在控制台分页排查；只写不改")
public class AccessTokenLog {

    @Schema(description = "日志 ID（雪花算法字符串）", example = "1853216789901234579")
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @Schema(description = "命中的租户（工作区）ID：授权码不存在时为空",
            accessMode = Schema.AccessMode.READ_ONLY, example = "1853216789901234500")
    private String tenantId;

    @Schema(description = "授权码归属的用户 ID：授权码不存在时为空",
            accessMode = Schema.AccessMode.READ_ONLY, example = "1853216789901234501")
    private String userId;

    @Schema(description = "命中的授权码 ID，关联 access_token.id：授权码不存在时为空",
            accessMode = Schema.AccessMode.READ_ONLY, example = "1853216789901234578")
    private String tokenId;

    @Schema(description = "冗余保存的授权码备注名，便于授权码删除后仍能看懂日志",
            accessMode = Schema.AccessMode.READ_ONLY, example = "Chrome 扩展")
    private String tokenName;

    /** 授权码前 10 位，避免把完整密钥写入日志。 */
    @Schema(description = "授权码前 10 位前缀：避免把完整密钥写进日志表，用于人工比对是哪一枚码",
            accessMode = Schema.AccessMode.READ_ONLY, example = "rt_6f1c1b2e5")
    private String codePrefix;

    @Schema(description = "授权码的读写范围快照：read 只读 / write 只写 / readwrite 读写",
            allowableValues = {"read", "write", "readwrite"}, accessMode = Schema.AccessMode.READ_ONLY,
            example = "read")
    private String scope;

    /** 数据范围，逗号分隔：dashboard,applications,resumes,job_fairs,shares,statistics,trash */
    @Schema(description = "授权码的数据范围快照，逗号分隔，取值来自 dashboard / applications / "
            + "resumes / job_fairs / shares / statistics / trash", accessMode = Schema.AccessMode.READ_ONLY,
            example = "dashboard,applications,resumes,job_fairs,shares,statistics,trash")
    private String resources;

    /** valid / invalid / expired / disabled */
    @Schema(description = "校验结果：valid 有效 / invalid 码不存在或为空 / expired 已过期 "
            + "/ disabled 码被停用或账号停用注销 / banned 账号被封禁",
            allowableValues = {"valid", "invalid", "expired", "disabled", "banned"},
            accessMode = Schema.AccessMode.READ_ONLY, example = "valid")
    private String result;

    @Schema(description = "调用方 IP：优先取 X-Forwarded-For，其次 X-Real-IP，最长 64 字符",
            accessMode = Schema.AccessMode.READ_ONLY, example = "203.0.113.24")
    private String ip;

    @Schema(description = "调用方 User-Agent，最长 255 字符（扩展会带上自身版本号）",
            accessMode = Schema.AccessMode.READ_ONLY,
            example = "Mozilla/5.0 (Windows NT 10.0) ResumeTrailExtension/1.0")
    private String userAgent;

    @Schema(description = "日志写入时间，由 MyBatis-Plus 在插入时自动填充",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-12-04T11:05:00")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
