package com.jobtrack.system.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户协议签署记录。signed=false 表示尚未签署，其余字段为空。
 */
@Data
@Schema(description = "用户协议签署记录：user_agreement 表的展示模型，"
        + "由本人查询/签署接口与管理端查看成员协议接口返回，每个用户只保留一条")
public class UserAgreementVO {

    @Schema(description = "是否已签署用户协议：存在签署记录且签署时间不为空。"
            + "为 false 时下面的签署详情字段均为空", example = "true",
            requiredMode = Schema.RequiredMode.REQUIRED, accessMode = Schema.AccessMode.READ_ONLY)
    private boolean signed;

    @Schema(description = "记录归属的用户 ID", example = "1853216789901234567",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String userId;

    @Schema(description = "该用户的登录名，账号已被删除时为空", example = "li_wei",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String username;

    @Schema(description = "该用户的显示昵称", example = "李伟", accessMode = Schema.AccessMode.READ_ONLY)
    private String displayName;

    @Schema(description = "该用户所属工作区名称，管理端跨租户查看时用于区分来源",
            example = "李伟 的工作区", accessMode = Schema.AccessMode.READ_ONLY)
    private String tenantName;

    @Schema(description = "首次签署时间，服务器时区的 ISO-8601；登录后补签只补全缺失信息，"
            + "不会刷新该时间", example = "2026-03-18T21:05:00", accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime acceptedAt;

    /** 签署时界面语言，用于按签署语言展示与导出协议正文。 */
    @Schema(description = "签署时的界面语言，服务端按它选择协议正文做展示与导出；"
            + "非法值回退为 zh-CN", allowableValues = {"zh-CN", "zh-TW", "en", "ja", "ko", "ru"},
            example = "zh-CN", accessMode = Schema.AccessMode.READ_ONLY)
    private String language;

    @Schema(description = "签署人姓名，服务端按「个人资料真实姓名 → 昵称 → 用户名」取第一个非空值",
            example = "李伟", accessMode = Schema.AccessMode.READ_ONLY)
    private String signerName;

    @Schema(description = "签署地点，服务端按「提交的地点 → 个人资料城市 → 浏览器时区」回退取值",
            example = "上海", accessMode = Schema.AccessMode.READ_ONLY)
    private String location;

    @Schema(description = "签署时浏览器时区，IANA 时区标识，用于把签署时间换算成用户当地时间展示",
            example = "Asia/Shanghai", accessMode = Schema.AccessMode.READ_ONLY)
    private String timezone;

    @Schema(description = "签署请求的来源 IP，服务端从 X-Forwarded-For / X-Real-IP 解析，"
            + "最长 64 字符，客户端无法自行提交", example = "203.0.113.24",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String signedIp;
}
