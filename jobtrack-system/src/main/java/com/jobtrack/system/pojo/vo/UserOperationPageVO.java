package com.jobtrack.system.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** 操作记录分页结果。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "用户操作记录分页结果：字段与 com.jobtrack.common.api.PageResult 同名同义，"
        + "泛型固化为 UserOperationVO；页内按操作时间倒序、同一时间再按记录 ID 倒序")
public class UserOperationPageVO {

    @Schema(description = "当前页的操作记录列表，按操作时间倒序（最新在前）",
            accessMode = Schema.AccessMode.READ_ONLY)
    private List<UserOperationVO> items;

    @Schema(description = "满足用户、类型、时间范围与关键词筛选的记录总数，前端据此计算总页数",
            example = "358", requiredMode = Schema.RequiredMode.REQUIRED,
            accessMode = Schema.AccessMode.READ_ONLY)
    private long total;

    @Schema(description = "当前页码，从 1 开始；传入小于 1 时服务端按 1 处理", example = "1",
            requiredMode = Schema.RequiredMode.REQUIRED, accessMode = Schema.AccessMode.READ_ONLY)
    private long page;

    @Schema(description = "每页条数，服务端把范围限制在 1-100，管理端列表默认 20", example = "20",
            requiredMode = Schema.RequiredMode.REQUIRED, accessMode = Schema.AccessMode.READ_ONLY)
    private long pageSize;
}
