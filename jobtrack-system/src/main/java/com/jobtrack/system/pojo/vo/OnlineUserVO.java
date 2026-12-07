package com.jobtrack.system.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 管理端在线用户：按账号聚合在线会话。
 */
@Data
@Schema(description = "管理端在线用户：把一个账号的多个在线会话聚合成一条记录，"
        + "由 GET /api/admin/online 返回，列表按用户名不区分大小写升序排列")
public class OnlineUserVO {

    @Schema(description = "在线用户 ID，也是 POST /api/admin/online/{userId}/kick 踢出会话的目标",
            example = "1853216789901234567", accessMode = Schema.AccessMode.READ_ONLY)
    private String userId;

    @Schema(description = "该用户所属工作区（租户）ID，管理端跨租户展示时用于区分来源",
            example = "1853216700000000001", accessMode = Schema.AccessMode.READ_ONLY)
    private String tenantId;

    @Schema(description = "登录名；数据库记录缺失时服务端回退为 Redis 会话快照中的用户名，"
            + "避免列表显示为空", example = "li_wei", accessMode = Schema.AccessMode.READ_ONLY)
    private String username;

    @Schema(description = "显示昵称，取自 sys_user.display_name", example = "李伟",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String displayName;

    @Schema(description = "所属工作区名称，取自 sys_tenant.name，查不到租户时为空字符串",
            example = "李伟 的工作区", accessMode = Schema.AccessMode.READ_ONLY)
    private String tenantName;

    @Schema(description = "头像访问地址，由服务端把存储 key 换算成可访问 URL；未设置头像时为 null",
            example = "/api/avatar/1853216789901234567", accessMode = Schema.AccessMode.READ_ONLY)
    private String avatarUrl;

    @Schema(description = "该账号当前有效会话数（按浏览器/设备计），只有大于 0 的用户才会出现在在线列表中",
            example = "2", requiredMode = Schema.RequiredMode.REQUIRED,
            accessMode = Schema.AccessMode.READ_ONLY)
    private int sessions;

    /** 各会话剩余有效秒数，按从长到短排列。 */
    @Schema(description = "各会话剩余有效秒数，服务端读自 Redis TTL，按从长到短排列，"
            + "元素个数与 sessions 一致", accessMode = Schema.AccessMode.READ_ONLY)
    private List<Long> remainingSeconds;
}
