package com.jobtrack.application.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Excel 导入结果。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Excel 导入结果：投递台账导入接口返回的成功、跳过计数与错误明细，"
        + "逐行按新增投递流程写入，单行失败不影响其他行")
public class ImportResultVO {

    @Schema(description = "成功导入的行数：每行都会按新增投递处理，状态固定为初筛，"
            + "年度留空时按投递时间（无投递时间则按当前年份）补全",
            example = "42", accessMode = Schema.AccessMode.READ_ONLY)
    private int imported;
    @Schema(description = "被跳过的行数：公司或投递地址为空、投递类型非法、时间格式错误等原因导致的失败行；"
            + "可能多于 errors 条数，因为错误明细最多只保留 20 条",
            example = "3", accessMode = Schema.AccessMode.READ_ONLY)
    private int skipped;
    @Schema(description = "解析出的数据行总数（不含表头），等于 imported 加 skipped；单次最多 5000 行",
            example = "45", accessMode = Schema.AccessMode.READ_ONLY)
    private int total;
    @Schema(description = "错误明细，按行序排列，最多保留前 20 条；"
            + "格式为「第 N 行：原因」，N 是 Excel 里的实际行号（表头算第 1 行），全部成功时为空数组",
            example = "第 5 行：投递类型不存在，请填写：春招、秋招、实习、社招",
            accessMode = Schema.AccessMode.READ_ONLY)
    private List<String> errors;
}
