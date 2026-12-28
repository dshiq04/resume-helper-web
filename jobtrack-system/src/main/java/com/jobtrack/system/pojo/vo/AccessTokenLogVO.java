package com.jobtrack.system.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Schema(description = "授权码使用日志：access_token_log 表的列表项，每次调用校验接口都会记一条"
        + "（含失败），供账户设置与管理端排查扩展鉴权问题")
public class AccessTokenLogVO {

    @Schema(description = "日志记录 ID（雪花算法字符串）", example = "1853216789901234009",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String id;

    @Schema(description = "被使用的授权码 ID；授权码不存在（校验原因为 invalid）时为空",
            example = "1853216789901234005", accessMode = Schema.AccessMode.READ_ONLY)
    private String tokenId;

    @Schema(description = "授权码备注名的快照，服务端记日志时一并保存，"
            + "这样授权码删除后日志仍可读", example = "Chrome 快速录入",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String tokenName;

    @Schema(description = "提交授权码的前 10 位，服务端刻意只记前缀，避免完整密钥落进日志表",
            example = "rt_3f1a2b4", accessMode = Schema.AccessMode.READ_ONLY)
    private String codePrefix;

    @Schema(description = "当时的读写范围快照：read 只读 / write 只写 / readwrite 读写",
            allowableValues = {"read", "write", "readwrite"}, example = "readwrite",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String scope;

    @Schema(description = "当时的数据范围快照，服务端把逗号分隔的字符串拆成列表："
            + "dashboard 仪表盘 / applications 投递记录 / resumes 简历 / job_fairs 招聘会 "
            + "/ shares 投递分享 / statistics 统计 / trash 回收站",
            allowableValues = {"dashboard", "applications", "resumes", "job_fairs", "shares",
                    "statistics", "trash"},
            accessMode = Schema.AccessMode.READ_ONLY)
    private List<String> resources;

    @Schema(description = "校验结果：valid 通过 / invalid 授权码为空、不存在或已删除 "
            + "/ expired 已过有效期 / disabled 授权码被停用或账号已停用、已注销 "
            + "/ banned 账号已被封禁", allowableValues = {"valid", "invalid", "expired", "disabled",
            "banned"}, example = "valid", accessMode = Schema.AccessMode.READ_ONLY)
    private String result;

    @Schema(description = "调用方 IP，服务端从 X-Forwarded-For 或 X-Real-IP 取第一个地址，"
            + "都没有时取连接来源地址", example = "203.0.113.24", accessMode = Schema.AccessMode.READ_ONLY)
    private String ip;

    @Schema(description = "调用方 User-Agent 请求头原样保存，最长 255 字符，用于识别是哪个浏览器或脚本",
            example = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/131.0",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String userAgent;

    @Schema(description = "本次校验发生的时间，服务器时区的 ISO-8601", example = "2026-12-03T20:11:42",
            accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime createdAt;
}
