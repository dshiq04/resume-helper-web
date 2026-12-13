package com.jobtrack.system.pojo.po;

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
 * 登录账号。用户名全局唯一，tenant_id 指向该账号独占的工作区。
 *
 * <p>sys_user 被租户拦截器忽略，否则登录时无法在未知租户的情况下查询用户。</p>
 */
@Data
@TableName("sys_user")
@Schema(description = "登录账号：对应 sys_user 表，一个账号独占一个工作区。"
        + "本表被租户拦截器忽略，否则登录时无法在未知租户的情况下查用户；密码列不参与序列化")
public class SysUser {

    @Schema(description = "用户 ID（雪花算法字符串），登录、授权与操作记录都靠它关联账号",
            example = "1853216789901234501")
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @Schema(description = "所属租户（工作区）ID，关联 sys_tenant.id，注册时与服务层创建的租户一并写入",
            accessMode = Schema.AccessMode.READ_ONLY, example = "1853216789901234500")
    private String tenantId;

    @Schema(description = "登录用户名，必填，3-32 位字母、数字、下划线、点和短横线，列长 64 字符；"
            + "唯一性由服务层判断，已注销账号占用的用户名可被重新注册", example = "li_wei")
    private String username;

    @JsonIgnore
    private String passwordHash;

    @Schema(description = "界面显示昵称，选填，列长 128 字符、请求限制 64 字符；"
            + "为空时服务端回退为用户名", example = "李伟")
    private String displayName;

    @Schema(description = "角色：USER 普通用户 / ADMIN 管理员，默认 USER。"
            + "实际权限已改由 sys_user_permission 判定，本列仅作兼容保留",
            allowableValues = {"USER", "ADMIN"}, example = "USER")
    private String role;

    /** 账号状态：NORMAL 正常 / CANCELLED 已注销；封禁状态由 sys_user_ban 记录判断。 */
    @Schema(description = "账号状态：NORMAL 正常 / CANCELLED 已注销，默认 NORMAL。"
            + "封禁不落在此列，由 sys_user_ban 的有效记录推导；历史数据可能残留 BANNED",
            allowableValues = {"NORMAL", "CANCELLED"}, example = "NORMAL")
    private String status;

    @Schema(description = "是否启用，默认启用；置为 false 后登录被拒绝、授权码校验按 disabled 失效",
            example = "true")
    private Boolean enabled;

    /** TOTP 密钥：AES-GCM 加密后保存，禁止序列化到任何接口响应。 */
    @JsonIgnore
    private String totpSecret;

    @Schema(description = "是否已开启二次验证（TOTP），开启后登录需要额外验证动态验证码",
            example = "false")
    private Boolean totpEnabled;

    @Schema(description = "二次验证开启时间，未开启时为 null", example = "2026-12-07T10:00:00")
    private LocalDateTime totpEnabledAt;

    @Schema(description = "注册时间，由 MyBatis-Plus 在插入时自动填充",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-03-18T21:05:00")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @Schema(description = "最后修改时间，每次更新自动刷新",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-12-01T08:20:00")
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
