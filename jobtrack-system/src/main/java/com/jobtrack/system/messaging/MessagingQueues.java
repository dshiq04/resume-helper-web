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

    private MessagingQueues() {
    }
}
