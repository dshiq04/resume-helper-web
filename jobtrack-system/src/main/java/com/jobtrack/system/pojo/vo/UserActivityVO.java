package com.jobtrack.system.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/** 用户最后一次操作与最后一次登录时间，用于用户列表与详情。 */
@Data
@Schema(description = "用户活跃度：服务端从 user_operation_log 聚合出的最后操作与最后登录时间，"
        + "用于管理端用户列表与详情页，本身不单独作为接口返回值")
public class UserActivityVO {

    @Schema(description = "统计口径对应的用户 ID，服务端按它把聚合结果映射回用户列表",
            example = "1853216789901234567", accessMode = Schema.AccessMode.READ_ONLY)
    private String userId;

    @Schema(description = "最后一次写操作时间（POST/PUT/PATCH/DELETE 请求落库的时间），"
            + "服务器时区的 ISO-8601；该用户从未产生操作记录时为空", example = "2026-12-03T20:15:00",
            accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime lastOperationAt;

    @Schema(description = "最后一次登录时间，即 LOGIN 类型操作记录中的最新一条，"
            + "服务器时区的 ISO-8601；从未登录过（如刚初始化的管理员账号）时为空",
            example = "2026-12-03T09:02:00", accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime lastLoginAt;
}
