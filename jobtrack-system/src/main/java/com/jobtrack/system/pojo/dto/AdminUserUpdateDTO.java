package com.jobtrack.system.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 管理员修改用户基础资料：用户名、显示名称、工作区名称。
 */
@Data
@Schema(description = "管理员改用户资料：跨租户修改指定用户的用户名、显示名称与工作区名称，"
        + "对应 PUT /api/admin/users/{id}；三项都必填，用户名需与其他未注销账号不冲突")
public class AdminUserUpdateDTO {

    @Schema(description = "登录用户名，必填，3-32 位，仅限字母、数字、下划线、点和短横线；"
            + "服务端去空格后校验格式与占用情况", example = "li_wei")
    @NotBlank(message = "请输入用户名")
    @Pattern(regexp = "^[A-Za-z0-9_.-]{3,32}$",
            message = "用户名只能包含字母、数字、下划线、点和短横线，长度 3-32 位")
    private String username;

    @Schema(description = "界面显示昵称，必填，最长 64 字符；写入 sys_user.display_name", example = "李伟")
    @NotBlank(message = "请输入显示名称")
    @Size(max = 64, message = "显示名称不能超过 64 个字符")
    private String displayName;

    @Schema(description = "所属工作区名称，必填，最长 64 字符；直接更新该用户租户 sys_tenant.name",
            example = "李伟 的工作区")
    @NotBlank(message = "请输入工作区名称")
    @Size(max = 64, message = "工作区名称不能超过 64 个字符")
    private String tenantName;
}
