package com.jobtrack.system.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 管理员重置用户密码：无需验证原密码。
 */
@Data
@Schema(description = "管理员重置密码：管理员直接为指定用户设置新密码，无需验证原密码。"
        + "对应 POST /api/admin/users/{id}/password 解密后的明文结构，不是接口请求体模型；重置后该用户全部登录令牌失效")
public class AdminPasswordDTO {

    @Schema(description = "新密码明文，必填，长度 6-64 字符；服务端用 BCrypt 加盐哈希后入库，不校验是否与旧密码相同",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "ResumeTrail@2026")
    @NotBlank(message = "请输入新密码")
    @Size(min = 6, max = 64, message = "新密码长度需为 6-64 个字符")
    private String newPassword;
}
