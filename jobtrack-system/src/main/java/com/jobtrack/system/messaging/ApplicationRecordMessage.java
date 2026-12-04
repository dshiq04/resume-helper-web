package com.jobtrack.system.messaging;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 待定事项转正式投递的消息。
 *
 * <p>仪表盘新增「待定」事项成功后，通过 RabbitMQ 同步向投递表（applications）
 * 与投递记录表（application_changes）同时插入一条记录；消费者返回受影响条数，
 * 发布方校验结果并决定是否回滚事务。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ApplicationRecordMessage {

    /** 前端生成的唯一请求标识，消费端可据此幂等判断。 */
    private String requestId;

    /** 事项所属租户，消费端线程没有登录上下文，需要显式携带。 */
    private String tenantId;

    private String category;

    private String companyName;

    private String link;

    private String position;

    private String status;

    private Integer year;

    /** ISO-8601 字符串，消费端解析为 LocalDateTime。 */
    private String appliedAt;

    private String nextActionAt;

    private String notes;
}
