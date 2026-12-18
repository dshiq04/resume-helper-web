package com.jobtrack.system.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 简历库列表项：只包含名称、展示开关与时间，不携带大字段内容。
 */
@Data
@Schema(description = "结构化简历库摘要")
public class UserResumeSummaryVO {

    @Schema(description = "简历 ID", accessMode = Schema.AccessMode.READ_ONLY)
    private String id;

    @Schema(description = "简历名称", accessMode = Schema.AccessMode.READ_ONLY)
    private String name;

    @Schema(description = "是否展示在公开个人主页上", accessMode = Schema.AccessMode.READ_ONLY)
    private Boolean visible;

    @Schema(description = "创建时间", accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime createdAt;

    @Schema(description = "最后修改时间", accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime updatedAt;
}
