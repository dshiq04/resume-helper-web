package com.jobtrack.system.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 简历库：更新简历请求，未传字段表示保持原值。
 */
@Data
@Schema(description = "更新结构化简历：可单独修改名称、展示开关或完整表单内容")
public class UserResumeUpdateDTO {

    @Size(max = 100, message = "简历名称不能超过 100 个字符")
    @Schema(description = "简历名称；不传表示不修改", example = "前端开发简历")
    private String name;

    @Schema(description = "是否展示在公开个人主页上；同一用户可以同时展示多份简历",
            example = "true")
    private Boolean visible;

    @Schema(description = "完整简历内容 JSON；不传表示不修改内容")
    private Object content;
}
