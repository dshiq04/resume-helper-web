package com.jobtrack.application.pojo.po;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 仪表盘待处理事项：待定 / 笔试 / 面试的一条日程。
 *
 * <p>必填字段为企业名称、类型、起始与终止时间、链接，备注可选；
 * 「状态」（暂未开始 / 即将开始 / 进行中 / 已结束）由服务器时间
 * 对照起止时间推导，不落库。</p>
 *
 * <p>{@code requestId} 由前端生成 UUID，是数据库唯一索引：
 * 同一标识重复提交会被唯一索引拒绝并回滚事务，防止连续插入。
 * 关闭新增窗口时前端会作废该标识，重新打开重新生成。</p>
 */
@Data
@TableName("pending_events")
public class PendingEvent {

    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @JsonIgnore
    private String tenantId;

    /** 前端生成的唯一请求标识（UUID），数据库唯一索引，防止连续提交重复插入。 */
    @TableField("request_id")
    private String requestId;

    private String companyName;

    /** 事项类型：pending 待定 / written 笔试 / interview 面试。 */
    private String eventType;

    @TableField(value = "start_at", updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime startAt;

    @TableField(value = "end_at", updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime endAt;

    private String link;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String notes;

    /** 关联的投递记录编号：公司搜索选中投递时写入，纯手工输入为空。 */
    @TableField("application_id")
    private String applicationId;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    /** 依据服务器时间推导的事项状态，查询后计算，不落库。 */
    @TableField(exist = false)
    private String state;
}
