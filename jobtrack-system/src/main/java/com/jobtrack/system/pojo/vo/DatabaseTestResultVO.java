package com.jobtrack.system.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "数据库连通性测试结果：GET /api/system/database/test 的返回体，"
        + "服务端用当前连接池执行一次 SELECT 1 得出，仅管理员可调用")
public class DatabaseTestResultVO {

    @Schema(description = "连接是否正常，即 SELECT 1 是否执行成功；失败时不会抛异常，只把 ok 置为 false",
            example = "true", requiredMode = Schema.RequiredMode.REQUIRED,
            accessMode = Schema.AccessMode.READ_ONLY)
    private boolean ok;

    @Schema(description = "结果说明文案：成功固定为「连接成功」，失败时返回根因异常的 message，"
            + "供设置页直接展示", example = "连接成功", accessMode = Schema.AccessMode.READ_ONLY)
    private String message;
}
