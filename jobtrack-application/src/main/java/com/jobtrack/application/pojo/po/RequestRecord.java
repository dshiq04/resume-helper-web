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
 * 写操作成功请求记录。
 *
 * <p>所有需要防重复提交的写操作（新增 / 修改 / 删除）统一在请求头
 * {@code X-Request-Id} 中携带 requestId：处理前查询本表，已存在说明同一请求
 * 此前已经成功执行，直接拒绝；业务修改成功后再写入本表记录。
 * requestType 区分业务类型，targetId 关联被创建或修改的业务记录 ID。</p>
 */
@Data
@TableName("request_record")
public class RequestRecord {

    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @JsonIgnore
    private String tenantId;

    @TableField("request_id")
    private String requestId;

    @TableField("request_type")
    private String requestType;

    @TableField("target_id")
    private String targetId;

    @TableField("action")
    private String action;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
