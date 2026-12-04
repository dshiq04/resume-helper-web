package com.jobtrack.system.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "授权码校验：浏览器扩展与第三方工具提交授权码换取用户与数据范围，"
        + "对应无需登录的 POST /api/tokens/validate；每次调用都写使用日志，单 IP 每分钟最多 60 次")
public class TokenValidationDTO {

    @Schema(description = "授权码明文，必填，即创建授权码时只返回一次的完整字符串（rt_ 前缀加 32 位十六进制）；"
            + "服务端去空格后查缓存与库，日志只保留前 10 位",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "rt_9f3c1b2a4d5e4f6a8b7c0d1e2f3a4b5c")
    @NotBlank(message = "授权码不能为空")
    private String code;
}
