package com.jobtrack.system.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "授权码使用日志分页结果：字段与 com.jobtrack.common.api.PageResult 同名同义，"
        + "只是把泛型固化为 AccessTokenLogVO 以生成独立 schema；页内按记录时间倒序（最新在前）")
public class AccessTokenLogPageVO {

    @Schema(description = "当前页的日志列表，按记录时间倒序", accessMode = Schema.AccessMode.READ_ONLY)
    private List<AccessTokenLogVO> items;

    @Schema(description = "满足筛选条件的日志总数，前端据此计算总页数", example = "128",
            requiredMode = Schema.RequiredMode.REQUIRED, accessMode = Schema.AccessMode.READ_ONLY)
    private long total;

    @Schema(description = "当前页码，从 1 开始；传入小于 1 时服务端按 1 处理", example = "1",
            requiredMode = Schema.RequiredMode.REQUIRED, accessMode = Schema.AccessMode.READ_ONLY)
    private int page;

    @Schema(description = "每页条数，服务端把范围限制在 1-100，接口默认 10", example = "10",
            requiredMode = Schema.RequiredMode.REQUIRED, accessMode = Schema.AccessMode.READ_ONLY)
    private int pageSize;
}
