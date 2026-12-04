package com.jobtrack.system.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

@Data
@Schema(description = "授权码创建：为浏览器扩展等外部调用方签发访问令牌，对应 POST /api/account/tokens "
        + "与管理员代签接口；权限范围必填，完整授权码只在创建成功时返回一次")
public class AccessTokenCreateDTO {

    @Schema(description = "授权码备注名，选填，最长 64 字符；留空时服务端按「快速录入插件」保存，超长部分截断",
            example = "Chrome 快速录入插件")
    @Size(max = 64)
    private String name;

    /** read / write / readwrite */
    @Schema(description = "读写权限范围，必填：read 只读 / write 只写 / readwrite 读写；"
            + "服务端转小写后比对白名单，非法值报「权限范围仅支持 read / write / readwrite」",
            requiredMode = Schema.RequiredMode.REQUIRED,
            allowableValues = {"read", "write", "readwrite"}, example = "readwrite")
    @NotBlank(message = "请选择权限范围")
    private String scope;

    /** 可查询的数据范围：applications / resumes / statistics / profile，为空表示全部 */
    @Schema(description = "可访问的数据范围列表，选填：applications 投递 / resumes 简历 "
            + "/ statistics 统计 / profile 资料；留空或全为非法值时按全部范围保存，非法项过滤、重复项去重",
            allowableValues = {"applications", "resumes", "statistics", "profile"})
    private List<String> resources;

    /** 为空表示长期有效 */
    @Schema(description = "有效期截止日，选填，格式 yyyy-MM-dd；留空表示长期有效，"
            + "不能早于今天，到期日当天仍可正常使用", example = "2027-06-30")
    private LocalDate expiresOn;
}
