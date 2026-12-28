package com.jobtrack.application.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

/**
 * 加入私人投递请求：从公开招聘会中选择企业后，复制生成仅本人可见的私人招聘会与链接。
 */
@Data
@Schema(description = "加入私人投递：POST /api/job-fairs/private-deliveries 的请求体。"
        + "传入公开招聘会链接的 shareUuid 与选中的企业 ID，服务端重新生成招聘会、企业、岗位与仅本人可见的链接")
public class PrivateJobFairCreateDTO {

    @Schema(description = "公开链接 UUID", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "5d7e9f1a-2b3c-4d5e-8f90-1a2b3c4d5e6f")
    @NotBlank(message = "请提供招聘会公开链接")
    private String shareUuid;

    @Schema(description = "访问密码，仅未公开的公开链接需要；公开链接可不传")
    private String password;

    @Schema(description = "选择要加入私人投递的企业 ID 列表", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "请至少选择一家企业")
    private List<@NotBlank(message = "企业编号不能为空") String> companyIds;
}
