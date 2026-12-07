package com.jobtrack.application.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 未公开分享链接的访问校验请求：访问密码 + 一次性图形验证码。
 */
@Data
@Schema(description = "分享页访问校验：POST /api/share/{uuid}/verify 的请求体，未公开链接首次进入时提交；"
        + "服务端先校验一次性图形验证码再比对访问密码，避免绕过验证码猜密码")
public class ShareAccessVerifyDTO {

    /** 访问密码：最多 6 位，区分大小写。 */
    @Schema(description = "访问密码，最多 6 位，明文提交、区分大小写比对；公开链接可留空（服务端不校验密码），"
            + "未公开链接缺失返回 401、不匹配返回 403", example = "8231")
    @Size(max = 6, message = "密码最多 6 位")
    private String password;

    /** 图形验证码序号；验证码功能关闭时可为空。 */
    @Schema(description = "图形验证码编号，与 captchaCode 配套；服务端未开启验证码功能时可为空",
            example = "c9f1c1c2e6f34a0f9f2b7c1d0e3a5b6c")
    private String captchaId;

    /** 用户输入的图形验证码。 */
    @Schema(description = "用户输入的一次性图形验证码，与 captchaId 配套；校验通过即失效，需要重新获取",
            example = "7k4d")
    private String captchaCode;
}
