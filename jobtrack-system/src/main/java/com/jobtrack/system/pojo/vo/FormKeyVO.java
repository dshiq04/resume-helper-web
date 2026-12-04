package com.jobtrack.system.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 登录表单加密公钥。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "表单加密公钥：登录页初始化时由 GET /api/auth/public-key 返回，"
        + "前端用它对登录、注册、改密表单做分块 RSA 加密")
public class FormKeyVO {

    /** 加密算法说明，便于前端排查。 */
    @Schema(description = "加密算法与密钥长度说明，形如 RSA-2048/PKCS#1 v1.5，"
            + "便于前端核对 JSEncrypt 的填充方式", example = "RSA-2048/PKCS#1 v1.5",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String algorithm;

    /** X.509（SPKI）格式的 RSA 公钥 PEM。 */
    @Schema(description = "X.509（SPKI）格式的 RSA 公钥 PEM 文本，可公开分发；"
            + "私钥只保存在服务端，用于解密表单密文", example = "-----BEGIN PUBLIC KEY-----",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String publicKey;

    /** 单块最大原始明文字节数（前端据此切分 JSON 字节）。 */
    @Schema(description = "单块可加密的最大原始明文字节数，由密钥长度扣除 PKCS#1 填充后算出；"
            + "前端据此切分表单 JSON 的字节再逐块加密", example = "245",
            requiredMode = Schema.RequiredMode.REQUIRED, accessMode = Schema.AccessMode.READ_ONLY)
    private int chunkSize;
}
