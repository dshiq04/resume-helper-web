package com.jobtrack.system.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 结构化个人简历展示模型。
 */
@Data
@Schema(description = "结构化个人简历：content 为完整表单 JSON；visible 控制是否展示在公开个人主页")
public class UserResumeVO {

    @Schema(description = "简历 ID", accessMode = Schema.AccessMode.READ_ONLY)
    private String id;

    @Schema(description = "简历名称", accessMode = Schema.AccessMode.READ_ONLY)
    private String name;

    @Schema(description = "所属用户 ID", accessMode = Schema.AccessMode.READ_ONLY)
    private String userId;

    @Schema(description = "是否展示在公开个人主页上", accessMode = Schema.AccessMode.READ_ONLY)
    private Boolean visible;

    @Schema(description = "结构化简历 JSON", accessMode = Schema.AccessMode.READ_ONLY)
    private Object content;

    @Schema(description = "创建时间", accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime createdAt;

    @Schema(description = "资料最后修改时间", accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime updatedAt;
}
