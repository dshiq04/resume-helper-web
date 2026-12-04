package com.jobtrack.system.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 加密表单请求体。
 *
 * <p>前端用 RSA 公钥把表单 JSON 按块加密后放入 chunks，每块都是独立的
 * RSA/PKCS#1 v1.5 密文（Base64）。后端按顺序解密并拼回完整 JSON，
 * 再映射成对应 DTO 执行 Jakarta Validation。</p>
 */
@Data
@Schema(description = "加密表单：登录、注册、改密、找回密码、注销、管理员重置密码接口的统一请求体。"
        + "前端先用 GET /api/auth/public-key 取 RSA 公钥与分块大小，把表单 JSON 按块加密成 Base64 密文放入 chunks；"
        + "服务端按序解密拼回 JSON，再映射成 LoginDTO 等明文模型执行校验")
public class EncryptedFormDTO {

    @Schema(description = "RSA 密文块列表，必填且不能为空，最多 64 块，每块都不能是空字符串；"
            + "每块是「明文 JSON 字节的 Base64」再经 RSA/PKCS#1 v1.5 加密后的 Base64 密文，"
            + "分块大小取 public-key 接口返回的 chunkSize，顺序即原文顺序",
            requiredMode = Schema.RequiredMode.REQUIRED,
            example = "IGe1ZQ0kP1mYTBtTKp9xQVZ2cN8mLr4wS0bHdFq7jK==")
    @NotEmpty(message = "请求数据不能为空")
    @Size(max = 64, message = "请求数据块过多")
    private List<@NotBlank(message = "请求数据块不能为空") String> chunks;
}
