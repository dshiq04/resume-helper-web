package com.jobtrack.system.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 账号与安全 · 联系方式保存请求。手机号与邮箱至少保留一项。
 */
@Data
@Schema(description = "联系方式保存：更新账号的手机号与邮箱，对应 PUT /api/account/contact "
        + "与管理员的 /api/admin/users/{id}/contact；手机号与邮箱至少保留一项，且需未被其他未注销账号占用")
public class ContactUpdateDTO {

    /** 国家区号，如 +86；邮箱方式时可不传。 */
    @Schema(description = "手机号国家区号，选填，如 +86；未带 + 号时服务端自动补全，只填邮箱时可不传",
            example = "+86")
    private String countryCode;

    @Schema(description = "手机号，选填，最长 24 字符，允许包含空格和短横线；服务端与区号拼成完整号码后，"
            + "按纯数字 6-15 位复验", example = "138-0000-1234")
    @Size(max = 24)
    private String phone;

    @Schema(description = "邮箱，选填，最长 128 字符；需符合邮箱格式，且未被其他未注销账号占用",
            example = "liwei@example.com")
    @Size(max = 128)
    private String email;
}
