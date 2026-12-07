package com.jobtrack.system.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 管理端用户详情：账号信息 + 账户设置中的个人资料。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "管理端用户详情：把账号基础信息与个人资料两块拼在一起返回，"
        + "对应 GET /api/admin/users/{id}，管理端详情页与编辑弹窗都用它")
public class AdminUserDetailVO {

    @Schema(description = "账号主体信息：基础资料、权限、在线状态与封禁详情",
            accessMode = Schema.AccessMode.READ_ONLY)
    private AdminUserVO user;

    @Schema(description = "该成员在「账户设置 → 个人资料」里填写的档案；"
            + "从未填过时服务端只返回 userId，其余字段为空", accessMode = Schema.AccessMode.READ_ONLY)
    private UserProfileVO profile;
}
