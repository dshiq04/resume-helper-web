package com.jobtrack.application.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "年度选项列表：GET /api/applications/years 响应（结果写年度缓存），"
        + "供投递列表与统计页的年度筛选下拉框使用")
public class YearListVO {

    @Schema(description = "当前工作区投递记录去重后的年度（apply_year），倒序排列，未填年度的记录不出现",
            accessMode = Schema.AccessMode.READ_ONLY, example = "[2027, 2026]")
    private List<Integer> items;
}
