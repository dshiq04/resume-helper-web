package com.jobtrack.system.messaging;

/** 队列名称常量，发布端直接发到默认交换机。 */
public final class MessagingQueues {

    public static final String FILE_CLEANUP = "jobtrack.file.cleanup";
    public static final String TOKEN_LOG = "jobtrack.token.log";
    public static final String TOKEN_INVALIDATE = "jobtrack.token.invalidate";
    public static final String USER_BAN = "jobtrack.user.ban";
    public static final String USER_OPERATION = "jobtrack.user.operation";
    /** 待定事项转正式投递：同时写入投递表与投递记录表。 */
    public static final String APPLICATION_RECORD = "jobtrack.application.record";
    /** 维护开始延迟队列：消息 TTL 到期后经死信交换机转入 MAINTENANCE_START。 */
    public static final String MAINTENANCE_START_SCHEDULE = "jobtrack.maintenance.start.schedule";
    /** 维护开始死信队列。 */
    public static final String MAINTENANCE_START = "jobtrack.maintenance.start";
    /** 维护结束延迟队列：消息 TTL 到期后经死信交换机转入 MAINTENANCE_END。 */
    public static final String MAINTENANCE_SCHEDULE = "jobtrack.maintenance.schedule";
    /** 维护结束死信队列。 */
    public static final String MAINTENANCE_END = "jobtrack.maintenance.end";
    /** 维护死信交换机。 */
    public static final String MAINTENANCE_DLX = "jobtrack.maintenance.dlx";
    /** 开始死信路由键。 */
    public static final String MAINTENANCE_START_ROUTING_KEY = "maintenance.start";
    /** 结束死信路由键。 */
    public static final String MAINTENANCE_END_ROUTING_KEY = "maintenance.end";
    /** 通知定时发布延迟队列：消息 TTL 到期后经死信交换机转入 NOTIFICATION_PUBLISH。 */
    public static final String NOTIFICATION_PUBLISH_DELAY = "jobtrack.notification.publish.schedule";
    /** 通知定时发布消费队列。 */
    public static final String NOTIFICATION_PUBLISH = "jobtrack.notification.publish";
    /** 通知死信交换机。 */
    public static final String NOTIFICATION_DLX = "jobtrack.notification.dlx";
    /** 通知发布死信路由键。 */
    public static final String NOTIFICATION_PUBLISH_ROUTING_KEY = "notification.publish";
    /** 通知实时投递队列：消费者通过 SSE 推送给在线接收人浏览器。 */
    public static final String NOTIFICATION_DELIVER = "jobtrack.notification.deliver";

    private MessagingQueues() {
    }
}
