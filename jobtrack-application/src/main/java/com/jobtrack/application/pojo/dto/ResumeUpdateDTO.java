package com.jobtrack.application.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "编辑简历信息：PUT /api/resume/{id}（管理员端 PUT /api/admin/users/{userId}/resumes/{resumeId}）"
        + "的请求体，只改名称、标签与置顶，不能替换简历文件")
public class ResumeUpdateDTO {

    @Schema(description = "简历名称，选填：null 表示保持原名；非 null 时会去空格，空字符串会被拒绝，最长 255 字符",
            example = "后端开发-2027 届")
    @Size(max = 255, message = "简历名称不能超过 255 个字符")
    private String name;

    @Schema(description = "简历标签，选填：null 表示保持原标签；非 null 时整体覆盖，单个标签最长 32 字符、"
            + "最多 12 个，服务端去空格去重，传空数组即清空标签",
            example = "[\"秋招\", \"后端\"]")
    private List<String> tags;

    @Schema(description = "是否置顶，选填：null 表示保持原值，置顶简历在列表中优先展示", example = "true")
    private Boolean pinned;
}
