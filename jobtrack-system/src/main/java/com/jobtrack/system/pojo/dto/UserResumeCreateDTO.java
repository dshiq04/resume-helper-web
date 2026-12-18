package com.jobtrack.system.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 简历库：新建简历请求。
 */
@Data
@Schema(description = "新建结构化简历：指定名称，可选初始内容")
public class UserResumeCreateDTO {

    @NotBlank(message = "请输入简历名称")
    @Size(max = 100, message = "简历名称不能超过 100 个字符")
    @Schema(description = "简历名称", example = "前端开发简历")
    private String name;

    @Schema(description = "初始简历内容 JSON；为空时创建空白简历")
    private Object content;
}
