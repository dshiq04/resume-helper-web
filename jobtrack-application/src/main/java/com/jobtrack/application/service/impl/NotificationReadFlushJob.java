package com.jobtrack.application.service.impl;

import com.jobtrack.application.service.NotificationReadStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 通知已读记录月度落库任务：每月 1 日 03:00 将 Redis 集合中的已读用户 ID
 * 写入 MySQL notification_read，落库成功后删除 Redis 集合。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationReadFlushJob {

    private final NotificationReadStore readStore;

    /** cron 可通过 app.notification.read-flush-cron 覆盖；默认每月 1 日 03:00。 */
    @Scheduled(cron = "${app.notification.read-flush-cron:0 0 3 1 * ?}")
    public void flush() {
        readStore.flushToDatabase();
    }
}
