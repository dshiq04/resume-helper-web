package com.jobtrack.system.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "管理端用户分页结果：字段与 com.jobtrack.common.api.PageResult 同名同义，"
        + "泛型固化为 AdminUserVO；按用户 ID 倒序排列（雪花 ID 即注册时间从新到旧），"
        + "授权页复用同一结构且默认每页 200 条")
public class AdminUserPageVO {

    @Schema(description = "当前页的用户列表，按用户 ID 倒序（新注册的排在最前）",
            accessMode = Schema.AccessMode.READ_ONLY)
    private List<AdminUserVO> items;

    @Schema(description = "满足搜索与状态筛选的用户总数，前端据此计算总页数", example = "42",
            requiredMode = Schema.RequiredMode.REQUIRED, accessMode = Schema.AccessMode.READ_ONLY)
    private long total;

    @Schema(description = "当前页码，从 1 开始；传入小于 1 时服务端按 1 处理", example = "1",
            requiredMode = Schema.RequiredMode.REQUIRED, accessMode = Schema.AccessMode.READ_ONLY)
    private int page;

    @Schema(description = "每页条数，服务端把范围限制在 1-200，用户列表默认 20", example = "20",
            requiredMode = Schema.RequiredMode.REQUIRED, accessMode = Schema.AccessMode.READ_ONLY)
    private int pageSize;
}
