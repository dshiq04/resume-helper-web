package com.jobtrack.system.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "二次验证状态：是否已开启、开启时间与是否已有待确认的密钥")
public class TwoFactorStatusVO {

    @Schema(description = "是否已开启二次验证", example = "true")
    private boolean enabled;

    @Schema(description = "开启时间，未开启时为 null", example = "2026-12-07T10:00:00")
    private LocalDateTime enabledAt;

    @Schema(description = "是否已经生成过待确认密钥（用户在设置页点了开始设置，但还没输入验证码确认）",
            example = "false")
    private boolean pending;
}
