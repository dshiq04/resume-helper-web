package com.jobtrack.application.service;

import com.jobtrack.common.util.JsonUtils;
import com.jobtrack.system.messaging.NotificationDeliverMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 通知 SSE 连接中心：按登录用户维护浏览器 SSE 连接。
 *
 * <p>通知发布后经 RabbitMQ 投递到消费者，消费者调用 {@link #deliver(NotificationDeliverMessage)}
 * 把事件推送到在线接收人的浏览器；普通用户浏览器收到后展示网页通知与浏览器级系统通知。
 * 定时发送心跳，避免代理断开空闲连接。</p>
 */
@Slf4j
@Service
public class NotificationSseService {

    private static final String RECIPIENT_SPECIFIC = "SPECIFIC";

    private final Map<String, CopyOnWriteArrayList<SseEmitter>> connections = new ConcurrentHashMap<>();

    public SseEmitter subscribe(String userId) {
        SseEmitter emitter = new SseEmitter(0L);
        connections.computeIfAbsent(userId, key -> new CopyOnWriteArrayList<>()).add(emitter);
        Runnable cleanup = () -> remove(userId, emitter);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(() -> {
            cleanup.run();
            try {
                emitter.complete();
            } catch (Exception ignored) {
                // 连接已结束，忽略。
            }
        });
        emitter.onError(exception -> cleanup.run());
        try {
            emitter.send(SseEmitter.event().name("connected")
                    .data(Map.of("userId", userId)));
        } catch (IOException exception) {
            cleanup.run();
            emitter.completeWithError(exception);
        }
        return emitter;
    }

    /** 消费 RabbitMQ 投递消息，把通知推送给对应的在线用户连接。 */
    public void deliver(NotificationDeliverMessage message) {
        if (message == null || message.getNotificationId() == null) {
            return;
        }
        String payload = JsonUtils.toJson(message);
        if (RECIPIENT_SPECIFIC.equalsIgnoreCase(message.getRecipientType())) {
            List<String> recipientIds = message.getRecipientIds();
            if (recipientIds == null || recipientIds.isEmpty()) {
                return;
            }
            recipientIds.stream().filter(id -> id != null && !id.isBlank()).distinct()
                    .forEach(userId -> sendToUser(userId, payload));
            return;
        }
        for (String userId : Set.copyOf(connections.keySet())) {
            sendToUser(userId, payload);
        }
    }

    private void sendToUser(String userId, String payload) {
        CopyOnWriteArrayList<SseEmitter> list = connections.get(userId);
        if (list == null || list.isEmpty()) {
            return;
        }
        for (SseEmitter emitter : list) {
            try {
                emitter.send(SseEmitter.event().name("notification").data(payload));
            } catch (Exception exception) {
                remove(userId, emitter);
                try {
                    emitter.complete();
                } catch (Exception ignored) {
                    // 连接已断开，忽略。
                }
            }
        }
    }

    /** 定时发送心跳事件，保持 SSE 长连接不被中间代理断开。 */
    @Scheduled(fixedDelay = 25_000L, initialDelay = 25_000L)
    public void heartbeat() {
        for (String userId : Set.copyOf(connections.keySet())) {
            CopyOnWriteArrayList<SseEmitter> list = connections.get(userId);
            if (list == null) {
                continue;
            }
            for (SseEmitter emitter : list) {
                try {
                    emitter.send(SseEmitter.event().name("ping")
                            .data(String.valueOf(System.currentTimeMillis())));
                } catch (Exception exception) {
                    remove(userId, emitter);
                }
            }
        }
    }

    private void remove(String userId, SseEmitter emitter) {
        CopyOnWriteArrayList<SseEmitter> list = connections.get(userId);
        if (list == null) {
            return;
        }
        list.remove(emitter);
        if (list.isEmpty()) {
            connections.remove(userId, list);
        }
    }
}
