package com.jobtrack.application.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "回收站列表：GET /api/trash 响应（结果写回收站缓存），"
        + "按删除时间倒序返回全部待恢复的投递快照，恢复/清空接口会即时失效该缓存")
public class TrashListVO {

    @Schema(description = "回收站条目，按移入时间倒序；记录彻底删除或恢复后即不在列表中",
            accessMode = Schema.AccessMode.READ_ONLY)
    private List<TrashItemVO> items;

    @Schema(description = "回收站内条目总数，等于 items 长度（本接口不分页）",
            accessMode = Schema.AccessMode.READ_ONLY, example = "4")
    private long total;
}
