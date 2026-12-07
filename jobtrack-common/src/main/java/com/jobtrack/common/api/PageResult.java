package com.jobtrack.common.api;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 统一分页返回结构，字段与前端保持一致。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "统一分页结果：列表类接口（投递记录、待处理事项、日志等）的返回载体")
public class PageResult<T> {

    @Schema(description = "当前页数据列表，页内按接口语义排序（多数按投递/创建时间倒序）")
    private List<T> items;

    @Schema(description = "满足筛选条件的总记录数，前端据此计算页数", example = "128")
    private long total;

    @Schema(description = "当前页码，从 1 开始", example = "1")
    private int page;

    @Schema(description = "每页条数", example = "10")
    private int pageSize;

    public static <T> PageResult<T> of(List<T> items, long total, int page, int pageSize) {
        return new PageResult<>(items, total, page, pageSize);
    }
}
