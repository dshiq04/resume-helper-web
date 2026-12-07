package com.jobtrack.application.pojo.po;

import com.jobtrack.application.pojo.po.ApplicationChange;
import com.jobtrack.application.pojo.po.ApplicationRecord;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 回收站快照结构。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "回收站快照：deleted_applications.payload_json 列对应的 JSON 结构，"
        + "整体保存被删除的投递记录与其状态时间线，恢复投递时据此重建两张表的数据")
public class TrashPayload {

    @Schema(description = "被删除的投递记录完整字段，等价于删除瞬间的 ApplicationRecord；"
            + "恢复时会重新生成投递 ID 与租户编号", example = "{\"companyName\":\"字节跳动\",\"status\":\"rejected\"}")
    private ApplicationRecord application;

    @Schema(description = "该投递的状态时间线快照，按进入状态的时间升序；恢复时一并写回 application_changes 表",
            example = "[]")
    private List<ApplicationChange> history;
}
