package com.jobtrack.system.pojo.po;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 浏览器扩展 / 第三方调用使用的授权码。
 *
 * <p>scope 兼容保留：新建与校验统一为 readwrite，权限主要由 resources 数据范围控制。
 * expiresOn 为空表示长期有效。</p>
 */
@Data
@TableName("access_token")
@Schema(description = "授权码：浏览器扩展等外部调用方使用的长期访问凭证，对应 access_token 表。"
        + "scope 控制读写、resources 限定可访问的数据范围；本表不参与租户拦截，便于匿名校验")
public class AccessToken {

    @Schema(description = "授权码 ID（雪花算法字符串），停用与删除接口使用它", example = "1853216789901234578")
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @Schema(description = "所属租户（工作区）ID，创建时由服务层显式写入；授权码列表与详情接口不返回它",
            accessMode = Schema.AccessMode.READ_ONLY, example = "1853216789901234500")
    private String tenantId;

    @Schema(description = "授权码归属的用户 ID，关联 sys_user.id；账号被停用、注销或封禁后授权码立即失效",
            example = "1853216789901234501")
    private String userId;

    @Schema(description = "授权码备注名，必填，最长 64 字符，用于区分不同设备或扩展", example = "Chrome 扩展")
    private String name;

    @Schema(description = "授权码明文（rt_ 前缀加 32 位十六进制），全局唯一：仅在创建成功时返回一次，"
            + "之后列表与详情只返回脱敏值，永不明文回显",
            example = "rt_6f1c1b2e5a4d4c9f9a772d0e8f3c4b51", accessMode = Schema.AccessMode.READ_ONLY)
    private String code;

    @Schema(description = "兼容保留字段：新建授权码统一为 readwrite，权限由 resources 数据范围控制",
            allowableValues = {"readwrite"}, example = "readwrite")
    private String scope;

    /** 数据范围，逗号分隔：dashboard,applications,resumes,job_fairs,shares,statistics,trash */
    @Schema(description = "授权的数据范围，逗号分隔，由 dashboard / applications / resumes "
            + "/ job_fairs / shares / statistics / trash 组合而成，默认全部七项；"
            + "每一项换算成 RES_ 前缀的权限项参与接口鉴权，网页登录态则默认拥有全部范围",
            example = "dashboard,applications,resumes,job_fairs,shares,statistics,trash")
    private String resources;

    @Schema(description = "是否启用：置为 false 后校验结果记为 disabled，携带该码的请求被拒绝",
            example = "true")
    private Boolean enabled;

    @Schema(description = "逻辑删除标记：0 未删除 / 1 已删除，由 MyBatis-Plus 自动维护，"
            + "查询与校验会自动排除已删除记录，不出现在接口响应中", allowableValues = {"0", "1"},
            accessMode = Schema.AccessMode.READ_ONLY, example = "0")
    @TableLogic
    private Integer deleted;

    @Schema(description = "到期日期，格式 yyyy-MM-dd，不能早于创建当天；为空表示长期有效",
            example = "2027-12-31")
    private LocalDate expiresOn;

    @Schema(description = "最近一次使用时间：每次携带授权码校验或访问都会刷新（含过期、停用的失败校验）",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-12-04T11:05:00")
    private LocalDateTime lastUsedAt;

    @Schema(description = "创建时间，由 MyBatis-Plus 在插入时自动填充",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-12-01T09:30:00")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
