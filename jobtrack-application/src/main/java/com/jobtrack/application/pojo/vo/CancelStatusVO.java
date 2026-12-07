package com.jobtrack.application.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 用户注销条件检查结果。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "注销条件检查结果：账号注销前检查数据是否已清理完毕，"
        + "任一项不满足都会被确认接口拒绝；最终确认时会再校验一次")
public class CancelStatusVO {

    /** 投递台账中剩余的记录数，0 表示已清除。 */
    @Schema(description = "当前工作区投递台账剩余条数，必须为 0 才能注销（删除后会先进回收站）",
            example = "0", accessMode = Schema.AccessMode.READ_ONLY)
    private long applications;

    /** 回收站中剩余的记录数。 */
    @Schema(description = "回收站剩余条数（已删除但尚未彻底清理的投递），必须为 0 才能注销",
            example = "0", accessMode = Schema.AccessMode.READ_ONLY)
    private long trash;

    /** 简历库中剩余的简历数，0 表示已删除。 */
    @Schema(description = "简历库剩余简历数，必须为 0 才能注销",
            example = "0", accessMode = Schema.AccessMode.READ_ONLY)
    private long resumes;

    /** 未删除的授权码数量（MyBatis-Plus 逻辑删除后自动排除），0 表示已删完。 */
    @Schema(description = "当前账号未删除的授权码数量（逻辑删除的记录自动排除），必须为 0 才能注销",
            example = "0", accessMode = Schema.AccessMode.READ_ONLY)
    private long tokens;

    /** 是否拥有普通用户以外的权限（如管理员），需要先放弃权限。 */
    @Schema(description = "是否拥有普通用户以外的权限（如管理员）；为 true 时需先放弃权限再注销",
            example = "false", accessMode = Schema.AccessMode.READ_ONLY)
    private boolean elevatedPermission;
}
