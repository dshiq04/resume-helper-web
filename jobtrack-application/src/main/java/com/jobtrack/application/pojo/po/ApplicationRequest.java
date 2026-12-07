package com.jobtrack.application.pojo.po;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 投递写操作幂等记录。
 *
 * <p>前端每次新增 / 修改 / 删除都会生成一个 requestId（请求头 X-Request-Id），
 * 服务端在处理前先写入本表；同一租户下重复出现相同 requestId，说明该请求
 * 已经成功执行过，直接返回冲突并拒绝再次执行。</p>
 */
@Data
@TableName("application_request")
public class ApplicationRequest {

    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @JsonIgnore
    private String tenantId;

    @TableField("request_id")
    private String requestId;

    @TableField("action")
    private String action;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
