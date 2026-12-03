package com.jobtrack.application.pojo.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 未公开分享链接的访问校验请求：访问密码 + 一次性图形验证码。
 */
@Data
public class ShareAccessVerifyDTO {

    /** 访问密码：最多 6 位，区分大小写。 */
    @Size(max = 6, message = "密码最多 6 位")
    private String password;

    /** 图形验证码序号；验证码功能关闭时可为空。 */
    private String captchaId;

    /** 用户输入的图形验证码。 */
    private String captchaCode;
}
