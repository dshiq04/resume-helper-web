package com.jobtrack.system.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

@Data
@Schema(description = "授权码创建：为浏览器扩展等外部调用方签发访问令牌，对应 POST /api/account/tokens "
        + "与管理员代签接口；读写权限统一开放，通过数据范围控制可访问模块，完整授权码只在创建成功时返回一次")
public class AccessTokenCreateDTO {

    @Schema(description = "授权码备注名，选填，最长 64 字符；留空时服务端按「快速录入插件」保存，超长部分截断",
            example = "Chrome 快速录入插件")
    @Size(max = 64)
    private String name;

    /** 可访问的数据范围，与单点登录一致：dashboard / applications / resumes / job_fairs / shares / statistics / trash，为空表示全部 */
    @Schema(description = "可访问的数据范围列表，选填，与 OAuth 2.1 单点登录一致：dashboard 仪表盘 "
            + "/ applications 投递 / resumes 简历 / job_fairs 招聘会 / shares 投递分享 "
            + "/ statistics 统计 / trash 回收站；留空或全为非法值时按全部范围保存，非法项过滤、重复项去重",
            allowableValues = {"dashboard", "applications", "resumes", "job_fairs", "shares",
                    "statistics", "trash"})
    private List<String> resources;

    /** 为空表示长期有效 */
    @Schema(description = "有效期截止日，选填，格式 yyyy-MM-dd；留空表示长期有效，"
            + "不能早于今天，到期日当天仍可正常使用", example = "2027-06-30")
    private LocalDate expiresOn;
}
