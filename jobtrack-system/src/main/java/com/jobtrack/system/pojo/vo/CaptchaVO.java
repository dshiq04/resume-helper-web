package com.jobtrack.system.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "图形验证码：一次性的登录/注册人机校验凭证，由 GET /api/auth/captcha 返回，"
        + "答案只存在服务端 Redisson 中，校验一次即删除")
public class CaptchaVO {

    @Schema(description = "验证码标识（UUID 去掉横线），服务端以 captcha:{captchaId} 存储答案；"
            + "登录或注册时需随表单原样回传", example = "8f3f2a1b9c0d4e5f6a7b8c9d0e1f2a3b",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String captchaId;

    /** data:image/png;base64,... */
    @Schema(description = "PNG 图片的 base64 data URI，可直接作为 img 标签的 src；"
            + "只包含渲染出来的图片，不含答案", accessMode = Schema.AccessMode.READ_ONLY)
    private String image;

    @Schema(description = "有效秒数，服务端取配置的 ttl-seconds 与 60 中的较大值；"
            + "超时后再提交会返回「验证码已过期」", example = "120",
            requiredMode = Schema.RequiredMode.REQUIRED, accessMode = Schema.AccessMode.READ_ONLY)
    private int expiresIn;
}
