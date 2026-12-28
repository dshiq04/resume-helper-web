package com.jobtrack.system.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Schema(description = "授权码：浏览器扩展等外部调用方使用的长期访问凭证，对应 access_token 表，"
        + "由账户设置与管理端用户详情的授权码接口返回；列表按创建时间倒序")
public class AccessTokenVO {

    @Schema(description = "授权码记录 ID（雪花算法字符串），启用/停用与删除接口按它定位",
            example = "1853216789901234005", accessMode = Schema.AccessMode.READ_ONLY)
    private String id;

    @Schema(description = "授权码备注名，用于区分设备或插件；未填写时服务端默认「快速录入插件」，"
            + "超过 64 字符会被截断", example = "Chrome 快速录入", accessMode = Schema.AccessMode.READ_ONLY)
    private String name;

    /** 完整授权码仅在创建成功时返回一次；列表接口为 null。 */
    @Schema(description = "完整授权码明文（rt_ 前缀 + 32 位十六进制）。出于安全考虑只在创建成功的响应里"
            + "返回一次，列表与改状态接口固定为 null，服务端也不再提供二次查看",
            example = "rt_3f1a2b4c5d6e7f8091a2b3c4d5e6f708", accessMode = Schema.AccessMode.READ_ONLY)
    private String code;

    /** 脱敏后的授权码，可安全用于列表展示。 */
    @Schema(description = "脱敏后的授权码，保留前 7 位与后 4 位、中间用 •••• 代替，"
            + "可安全用于界面展示；授权码为空时返回「—」", example = "rt_3f1a••••f708",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String codeMasked;

    @Schema(description = "兼容保留字段：授权码统一为 readwrite，权限由数据范围 resources 控制",
            allowableValues = {"readwrite"}, example = "readwrite",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String scope;

    @Schema(description = "是否启用；停用后授权码立即无法通过校验与接口鉴权，创建时默认启用",
            example = "true", accessMode = Schema.AccessMode.READ_ONLY)
    private Boolean enabled;

    @Schema(description = "允许访问的数据范围，服务端已过滤非法值；未指定时回退为全部范围："
            + "dashboard 仪表盘 / applications 投递记录 / resumes 简历 / job_fairs 招聘会 "
            + "/ shares 投递分享 / statistics 统计 / trash 回收站",
            allowableValues = {"dashboard", "applications", "resumes", "job_fairs", "shares",
                    "statistics", "trash"},
            accessMode = Schema.AccessMode.READ_ONLY)
    private List<String> resources;

    @Schema(description = "到期日，格式 yyyy-MM-dd，到期日当天仍可继续使用；为空表示长期有效",
            example = "2027-03-31", accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDate expiresOn;

    @Schema(description = "最近一次被使用的时间，服务端在校验接口与接口鉴权成功时都会刷新，"
            + "从未使用过时为空", example = "2026-12-03T20:11:42", accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime lastUsedAt;

    @Schema(description = "创建时间，由 MyBatis-Plus 插入时自动填充", example = "2026-11-20T15:30:00",
            accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime createdAt;
}
