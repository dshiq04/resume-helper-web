package com.jobtrack.system.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 登录后补签用户协议。语言为签署时界面语言，地点与时区用于导出存档。
 */
@Data
@Schema(description = "协议补签：登录用户补记用户协议签署信息，对应 POST /api/auth/agreement；"
        + "字段全部选填，服务端只补全历史缺失项并保留首次签署时间，来源 IP 由请求头解析无需提交")
public class AgreementAcceptDTO {

    @Schema(description = "签署时的界面语言，选填，空串视为未传；非法值改由 locale 推断，最终兜底 zh-CN",
            allowableValues = {"zh-CN", "zh-TW", "en", "ja", "ko", "ru"}, example = "zh-CN")
    @Pattern(regexp = "^$|zh-CN|zh-TW|en|ja|ko|ru", message = "不支持的签署语言")
    private String language;

    @Schema(description = "签署地点，选填，最长 255 字符；留空时依次回落到个人资料的城市、再回落时区",
            example = "上海")
    @Size(max = 255)
    private String location;

    @Schema(description = "浏览器 IANA 时区标识，选填，最长 64 字符；用于协议存档，也可兜底作为签署地点",
            example = "Asia/Shanghai")
    @Size(max = 64)
    private String timezone;

    @Schema(description = "操作系统区域设置，选填，最长 35 字符；仅在 language 缺失或非法时用于推断签署语言",
            example = "zh_CN")
    @Size(max = 35)
    private String locale;
}
