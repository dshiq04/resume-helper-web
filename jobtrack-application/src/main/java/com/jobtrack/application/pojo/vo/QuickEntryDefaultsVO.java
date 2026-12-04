package com.jobtrack.application.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "快速投递默认值：浏览器扩展打开收录弹窗时调用 GET /api/system/quick-entry/defaults，"
        + "由服务端按当前时间推断默认招聘季，避免依赖客户端时间")
public class QuickEntryDefaultsVO {

    @Schema(description = "按服务器月份推断的默认投递类型：8-11 月 autumn 秋招 / 2-5 月 spring 春招 / "
            + "其余月份 internship 实习",
            allowableValues = {"spring", "autumn", "internship"},
            accessMode = Schema.AccessMode.READ_ONLY, example = "autumn")
    private String defaultCategory;

    @Schema(description = "服务器当前时间，ISO-8601 字符串（服务器时区），供扩展校准本地时间",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-12-04T14:30:00")
    private String serverTime;
}
