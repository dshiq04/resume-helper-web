package com.jobtrack.system.pojo.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户同意协议的记录，每个用户保留一条。
 *
 * <p>除签署时间外，还保留签署时的语言、签署人、地点、时区与来源 IP，
 * 用于管理员导出带有签署信息的协议存档。</p>
 */
@Data
@TableName("user_agreement")
@Schema(description = "协议签署记录：每个用户一条同意用户协议的存证，对应 user_agreement 表。"
        + "除签署时间外还保留语言、签署人、地点、时区与来源 IP，供管理员导出带签署信息的协议存档")
public class UserAgreement {

    @Schema(description = "签署记录 ID（雪花算法字符串）", example = "1853216789901234584")
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @Schema(description = "所属租户（工作区）ID，由服务层从账号信息写入；本表读写都绕过租户拦截器",
            accessMode = Schema.AccessMode.READ_ONLY, example = "1853216789901234500")
    private String tenantId;

    @Schema(description = "签署人的用户 ID，唯一索引保证每个用户只保留一条记录",
            example = "1853216789901234501")
    private String userId;

    @Schema(description = "首次同意协议的时间，服务器时区的 ISO-8601；后续补全签署信息时不会被改写",
            example = "2026-03-18T21:06:00")
    private LocalDateTime acceptedAt;

    /** 签署时界面语言：zh-CN / zh-TW / en / ja / ko / ru。 */
    @Schema(description = "签署时的界面语言，默认 zh-CN，仅接受这六种取值",
            allowableValues = {"zh-CN", "zh-TW", "en", "ja", "ko", "ru"}, example = "zh-CN")
    private String language;

    /** 签署人名称，优先取个人资料中的真实姓名，否则取昵称。 */
    @Schema(description = "签署人姓名，最长 128 字符：优先取个人资料的真实姓名，"
            + "其次账号昵称，最后用户名", example = "李伟")
    private String signerName;

    /** 签署地点，优先取个人资料中的城市，否则使用浏览器时区。 */
    @Schema(description = "签署地点，最长 255 字符：优先取请求传入的地点，"
            + "其次个人资料城市，最后退回浏览器时区", example = "上海")
    private String location;

    /** 签署时浏览器时区，例如 Asia/Shanghai。 */
    @Schema(description = "签署时浏览器时区标识，最长 64 字符", example = "Asia/Shanghai")
    private String timezone;

    /** 签署请求来源 IP。 */
    @Schema(description = "签署请求的来源 IP，最长 64 字符：优先取 X-Forwarded-For 首项，"
            + "仅管理员查看协议存证时返回", accessMode = Schema.AccessMode.READ_ONLY,
            example = "203.0.113.24")
    private String signedIp;
}
