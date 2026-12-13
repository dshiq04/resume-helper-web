package com.jobtrack.system.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 普通用户查询结果：用于控制台「查询他人」弹窗，只暴露主页展示所需的公开信息。
 */
@Data
@Schema(description = "普通用户查询结果：仅包含个人主页公开可见的账号与基础资料，不返回联系方式")
public class UserSearchVO {

    @Schema(description = "用户 ID", accessMode = Schema.AccessMode.READ_ONLY)
    private String userId;

    @Schema(description = "登录用户名", accessMode = Schema.AccessMode.READ_ONLY)
    private String username;

    @Schema(description = "显示昵称", accessMode = Schema.AccessMode.READ_ONLY)
    private String displayName;

    @Schema(description = "头像地址", accessMode = Schema.AccessMode.READ_ONLY)
    private String avatarUrl;

    @Schema(description = "性别：male / female / other", accessMode = Schema.AccessMode.READ_ONLY)
    private String gender;

    @Schema(description = "求职状态：looking / employed / student", accessMode = Schema.AccessMode.READ_ONLY)
    private String jobStatus;

    @Schema(description = "毕业院校", accessMode = Schema.AccessMode.READ_ONLY)
    private String school;

    @Schema(description = "当前公司（职场人）", accessMode = Schema.AccessMode.READ_ONLY)
    private String company;

    @Schema(description = "目标岗位", accessMode = Schema.AccessMode.READ_ONLY)
    private String targetPosition;
}
