package com.jobtrack.system.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 维护记录分页结果。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "维护记录分页结果")
public class MaintenanceRecordPageVO {

    private List<MaintenanceRecordVO> items;

    private long total;

    private int page;

    private int pageSize;
}
