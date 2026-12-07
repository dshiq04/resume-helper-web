package com.jobtrack.system.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "昵称修改：更新当前登录账号显示名称的请求体，对应 PUT /api/auth/me；"
        + "只改昵称，完整档案、联系方式与头像走账户设置的其他接口，返回最新的账号信息")
public class ProfileDTO {

    @Schema(description = "界面显示昵称，必填，最长 64 字符；服务端去首尾空格后写入 sys_user.display_name",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "李伟")
    @NotBlank(message = "请输入昵称")
    @Size(max = 64, message = "昵称不能超过 64 个字符")
    private String displayName;
}
