package com.jobtrack.system.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

/**
 * 授权码校验结果。valid=false 时 reason 说明原因：
 * invalid（不存在）/ expired（已过期）/ disabled（账号已停用）/ banned（账号已封禁）/
 * maintenance（系统维护中，管理员与测试员除外）。
 */
@Data
@Schema(description = "授权码校验结果：POST /api/tokens/validate 的返回体，供浏览器扩展判断能否继续同步；"
        + "校验失败时同时决定 HTTP 状态码（expired 410 / disabled、banned 403 / 其余 401）")
public class TokenValidationVO {

    @Schema(description = "授权码是否通过全部校验：存在且未删除、未过期、已启用，"
            + "并且归属账号未停用、未注销、未被封禁", example = "true",
            requiredMode = Schema.RequiredMode.REQUIRED, accessMode = Schema.AccessMode.READ_ONLY)
    private boolean valid;

    @Schema(description = "校验失败原因：invalid 授权码不存在或已被删除 / expired 已过有效期 "
            + "/ disabled 授权码被停用或账号已停用、已注销 / banned 账号已被封禁 "
            + "/ maintenance 系统维护中（管理员与测试员除外）；校验通过时为空",
            allowableValues = {"invalid", "expired", "disabled", "banned", "maintenance"},
            example = "expired", accessMode = Schema.AccessMode.READ_ONLY)
    private String reason;

    /** 供调用方直接展示的中文提示。 */
    @Schema(description = "供调用方直接展示的中文提示，仅在停用、封禁等需要带具体文案（如解封时间）时返回；"
            + "其余情况为空，由调用方按 reason 自行提示", example = "该账号已被暂时封禁，解封时间：2026-12-20 18:00",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String message;

    @Schema(description = "授权码统一返回 readwrite（读写不再区分，权限由数据范围控制）；校验失败时为空",
            allowableValues = {"readwrite"}, example = "readwrite",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String scope;

    @Schema(description = "允许访问的数据范围，服务端已过滤非法值、空值回退为全部范围；校验失败时为空",
            allowableValues = {"dashboard", "applications", "resumes", "job_fairs", "shares",
                    "statistics", "trash"},
            accessMode = Schema.AccessMode.READ_ONLY)
    private List<String> resources;

    @Schema(description = "授权码到期日（自然日），到期日当天仍可继续使用；长期有效时为空",
            example = "2027-03-31", accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDate expiresOn;

    @Schema(description = "授权码归属用户的 ID，校验通过时返回，供调用方回填工作区上下文",
            example = "1853216789901234567", accessMode = Schema.AccessMode.READ_ONLY)
    private String userId;

    @Schema(description = "归属用户所在工作区（租户）ID，与 userId 一起决定后续接口的数据隔离范围",
            example = "1853216700000000001", accessMode = Schema.AccessMode.READ_ONLY)
    private String tenantId;

    @Schema(description = "归属用户的登录名，取自 sys_user.username", example = "li_wei",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String username;

    @Schema(description = "归属用户的显示昵称，供扩展界面展示当前登录的是哪个账号", example = "李伟",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String displayName;

    @Schema(description = "归属用户的头像图片地址，供扩展界面展示；未设置头像时为空。"
            + "可能是对象存储完整 URL，也可能是 /api/avatar/{userId} 相对路径",
            example = "/api/avatar/1853216789901234567", accessMode = Schema.AccessMode.READ_ONLY)
    private String avatarUrl;

    public static TokenValidationVO invalid(String reason) {
        return invalid(reason, null);
    }

    public static TokenValidationVO invalid(String reason, String message) {
        TokenValidationVO response = new TokenValidationVO();
        response.setValid(false);
        response.setReason(reason);
        response.setMessage(message);
        return response;
    }
}
