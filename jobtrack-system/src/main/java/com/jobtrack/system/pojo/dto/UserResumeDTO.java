package com.jobtrack.system.pojo.dto;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 结构化个人简历保存请求。
 */
@Data
@Schema(description = "结构化个人简历保存：content 为完整表单 JSON，visible 控制是否展示在公开个人主页")
public class UserResumeDTO {

    @Schema(description = "是否展示在公开个人主页上", example = "true")
    private Boolean visible;

    @NotNull
    @Schema(description = "结构化简历 JSON：基础信息、求职意向、教育/工作/项目等列表")
    private Object content;
}
