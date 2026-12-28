package com.jobtrack.system.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
import com.jobtrack.common.util.JsonUtils;
import com.jobtrack.system.config.AppProperties;
import com.jobtrack.system.mapper.MaintenanceRecordMapper;
import com.jobtrack.system.messaging.MaintenanceEndMessage;
import com.jobtrack.system.messaging.MaintenanceStartMessage;
import com.jobtrack.system.messaging.MessagingQueues;
import com.jobtrack.system.pojo.dto.MaintenanceStartDTO;
import com.jobtrack.system.pojo.po.MaintenanceRecord;
import com.jobtrack.system.pojo.vo.MaintenanceRecordPageVO;
import com.jobtrack.system.pojo.vo.MaintenanceRecordVO;
import com.jobtrack.system.pojo.vo.MaintenanceStatusVO;
import com.jobtrack.system.security.AuthPrincipal;
import com.jobtrack.system.security.SessionService;
import com.jobtrack.system.service.AccessTokenService;
import com.jobtrack.system.service.CacheService;
import com.jobtrack.system.service.MaintenanceAdminService;
import com.jobtrack.system.service.MaintenanceService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.BeanUtils;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 维护模式管理实现。
 *
 * <p>维护支持预约开始与自动结束：</p>
 * <ol>
 *   <li>创建维护计划时把开始时间、结束时间、原因与操作人写入 Redis Hash，
 *       Hash TTL 设为结束时间；</li>
 *   <li>预约维护时分别向开始/结束延迟队列投递消息，消息 TTL 到期后经死信交换机
 *       进入对应消费队列；</li>
 *   <li>到达开始时间时强制删除 Redis 中全部登录会话与授权码缓存，使现有 token 立即失效；</li>
 *   <li>到达结束时间时清理维护状态并重新预热授权码缓存。</li>
 * </ol>
 *
 * <p>管理员与 TESTER 测试员在维护期间仍可登录，重新登录后可以正常使用系统。
 * 维护状态本身以 Redis TTL 与开始/结束时间判定；延迟队列 + 死信交换机负责触发会话清理、
 * 授权码缓存预热与维护记录状态更新。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MaintenanceAdminServiceImpl implements MaintenanceAdminService {

    /** 维护开始时授权码缓存已被清空，结束后需要重新预热。 */
    private static final String WARM_MARKER_KEY = "maintenance:cache-purged";
    private static final Duration WARM_MARKER_TTL = Duration.ofDays(31);

    private static final String STATUS_SCHEDULED = "SCHEDULED";
    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_ENDED = "ENDED";
    private static final String STATUS_CANCELLED = "CANCELLED";

    private final MaintenanceService maintenanceService;
    private final MaintenanceRecordMapper recordMapper;
    private final SessionService sessionService;
    private final AccessTokenService accessTokenService;
    private final CacheService cacheService;
    private final RabbitTemplate rabbitTemplate;
    private final RabbitAdmin rabbitAdmin;
    private final AppProperties appProperties;

    public MaintenanceStatusVO status() {
        return maintenanceService.status();
    }

    @Override
    public void recover() {
        LocalDateTime now = LocalDateTime.now();
        MaintenanceRecord open = latestOpenRecord();
        if (open == null) {
            MaintenanceStatusVO state = maintenanceService.status();
            if (state.isActive() || state.isScheduled()) {
                maintenanceService.stop();
                log.info("启动恢复：数据库中没有未结束的维护记录，已清理残留维护状态");
            }
            warmAfterMaintenance();
            return;
        }
        String token = open.getToken();
        LocalDateTime endAt = open.getEndAt();
        if (endAt == null || !endAt.isAfter(now)) {
            String current = maintenanceService.currentToken();
            if (current == null || current.equals(token)) {
                if (!maintenanceService.finishIfCurrent(token)) {
                    // 状态中结束时间与数据库记录不一致时，以数据库已到期记录为准强制清理。
                    maintenanceService.stop();
                }
                markEnded(open, "AUTO");
                warmAfterMaintenance();
                log.info("维护记录已到期结束（启动恢复），结束时间={}", endAt);
            } else {
                // Redis 中是另一条更新的维护状态，只关闭已过期的旧记录，不能误清当前维护。
                markEnded(open, "AUTO");
            }
            return;
        }

        LocalDateTime startAt = open.getStartAt() != null ? open.getStartAt()
                : (open.getCreatedAt() != null ? open.getCreatedAt() : now);
        LocalDateTime currentNow = LocalDateTime.now();
        String current = maintenanceService.currentToken();
        boolean stateMatches = token != null && token.equals(current);
        boolean recordActive = STATUS_ACTIVE.equals(open.getStatus());

        if (startAt.isAfter(currentNow)) {
            // 仍在预约阶段：Redis 状态丢失时按数据库记录补写，并重投开始 / 结束消息。
            if (!stateMatches) {
                maintenanceService.restore(open.getReason(), startAt, endAt,
                        null, open.getOperatorId(), open.getOperatorName(), token);
                log.info("维护计划状态已从数据库恢复，开始时间={}，结束时间={}", startAt, endAt);
            }
            scheduleStart(token, startAt, endAt);
            scheduleEnd(token, endAt);
            return;
        }

        // 已到开始时间：未激活则补执行强制下线；Redis 状态丢失则按记录恢复。
        if (!recordActive) {
            LocalDateTime actualStartAt = open.getActualStartAt() != null
                    ? open.getActualStartAt() : currentNow;
            maintenanceService.restore(open.getReason(), startAt, endAt,
                    actualStartAt, open.getOperatorId(), open.getOperatorName(), token);
            invalidateAllTokens(token);
            updateRecordState(open, STATUS_ACTIVE, actualStartAt, null, null);
            scheduleEnd(token, endAt);
            log.info("系统维护已自动开始（启动恢复），开始时间={}", actualStartAt);
            return;
        }

        if (!stateMatches) {
            LocalDateTime actualStartAt = open.getActualStartAt() != null
                    ? open.getActualStartAt() : currentNow;
            maintenanceService.restore(open.getReason(), startAt, endAt,
                    actualStartAt, open.getOperatorId(), open.getOperatorName(), token);
            log.info("维护状态已从数据库恢复，结束时间={}", endAt);
        }
        // 重新投递结束消息，避免应用或 Broker 重启导致自动结束消息丢失。
        scheduleEnd(token, endAt);
    }

    public MaintenanceStatusVO start(AuthPrincipal operator, MaintenanceStartDTO request) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime startAt = request.getStartAt();
        if (startAt != null) {
            startAt = startAt.withSecond(0).withNano(0);
        }
        if (startAt == null || startAt.isBefore(now)) {
            startAt = now;
        }
        LocalDateTime endAt = request.getEndAt();
        if (endAt != null) {
            endAt = endAt.withSecond(0).withNano(0);
        }
        if (endAt == null || !endAt.isAfter(startAt) || !endAt.isAfter(now)) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_TIME,
                    "维护结束时间必须晚于开始时间");
        }

        MaintenanceRecord open = latestOpenRecord();
        if (open != null) {
            if (open.getEndAt() != null && !open.getEndAt().isAfter(now)) {
                markEnded(open, "AUTO");
            } else {
                throw BusinessException.conflict(ErrorCodes.MAINTENANCE_EXISTS,
                        "已有维护计划或维护进行中，请先结束当前维护");
            }
        }
        MaintenanceStatusVO running = maintenanceService.status();
        if (running.isActive() || running.isScheduled()) {
            throw BusinessException.conflict(ErrorCodes.MAINTENANCE_EXISTS,
                    "已有维护计划或维护进行中，请先结束当前维护");
        }
        // 清理上一次维护残留的延迟消息，避免旧 token 影响新计划。
        clearDelayQueues();

        String reason = request.getReason() == null ? "" : request.getReason().trim();
        String token = UUID.randomUUID().toString().replace("-", "");
        String operatorName = operator == null ? null
                : (operator.displayName() == null || operator.displayName().isBlank()
                ? operator.username() : operator.displayName());
        String operatorId = operator == null ? null : operator.id();
        boolean immediate = !startAt.isAfter(now);

        MaintenanceRecord record = new MaintenanceRecord();
        record.setToken(token);
        record.setReason(reason);
        record.setStartAt(startAt);
        record.setEndAt(endAt);
        record.setActualStartAt(immediate ? now : null);
        record.setStatus(immediate ? STATUS_ACTIVE : STATUS_SCHEDULED);
        record.setOperatorId(operatorId);
        record.setOperatorName(operatorName);
        recordMapper.insert(record);

        MaintenanceStatusVO view = maintenanceService.start(reason, startAt, endAt,
                operatorId, operatorName, token);

        if (immediate) {
            invalidateAllTokens(token);
            scheduleEnd(token, endAt);
        } else {
            scheduleStart(token, startAt, endAt);
            scheduleEnd(token, endAt);
        }
        log.info("维护计划已创建，操作人={}，开始时间={}，结束时间={}，原因={}",
                operatorName, startAt, endAt, reason);
        return view;
    }

    public MaintenanceStatusVO update(AuthPrincipal operator, MaintenanceStartDTO request) {
        MaintenanceRecord record = latestOpenRecord();
        if (record == null) {
            throw BusinessException.notFound(ErrorCodes.MAINTENANCE_NOT_FOUND, "当前没有维护计划");
        }
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime requestedStart = request.getStartAt();
        if (requestedStart != null) {
            requestedStart = requestedStart.withSecond(0).withNano(0);
        }
        boolean recordActive = STATUS_ACTIVE.equals(record.getStatus());
        LocalDateTime startAt;
        if (requestedStart == null) {
            startAt = record.getStartAt() == null ? now : record.getStartAt();
        } else if (recordActive) {
            if (requestedStart.isAfter(now)) {
                throw BusinessException.badRequest(ErrorCodes.INVALID_TIME,
                        "维护已经开始，不能把开始时间改到未来");
            }
            startAt = requestedStart;
        } else {
            startAt = requestedStart.isAfter(now) ? requestedStart : now;
        }
        LocalDateTime endAt = request.getEndAt();
        if (endAt != null) {
            endAt = endAt.withSecond(0).withNano(0);
        }
        if (endAt == null || !endAt.isAfter(startAt) || !endAt.isAfter(now)) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_TIME,
                    "维护结束时间必须晚于开始时间");
        }
        if (!recordActive && requestedStart != null && requestedStart.isAfter(now)
                && maintenanceService.isActive()) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_TIME,
                    "维护已经开始，不能把开始时间改到未来");
        }

        boolean becomesActive = !startAt.isAfter(now);
        String reason = request.getReason() == null ? "" : request.getReason().trim();
        record.setReason(reason);
        record.setStartAt(startAt);
        record.setEndAt(endAt);
        if (becomesActive) {
            record.setStatus(STATUS_ACTIVE);
            if (record.getActualStartAt() == null) {
                record.setActualStartAt(now);
            }
        } else {
            record.setStatus(STATUS_SCHEDULED);
            record.setActualStartAt(null);
        }
        recordMapper.updateById(record);

        MaintenanceStatusVO view;
        String currentToken = maintenanceService.currentToken();
        if (currentToken == null || !currentToken.equals(record.getToken())) {
            // Redis 状态丢失或与当前记录不一致时按记录恢复。
            view = maintenanceService.start(reason, startAt, endAt,
                    record.getOperatorId(), record.getOperatorName(), record.getToken());
        } else {
            view = maintenanceService.update(reason, startAt, endAt);
        }

        clearDelayQueues();
        if (becomesActive) {
            if (!recordActive) {
                invalidateAllTokens(record.getToken());
            }
            scheduleEnd(record.getToken(), endAt);
        } else {
            scheduleStart(record.getToken(), startAt, endAt);
            scheduleEnd(record.getToken(), endAt);
        }
        String operatorName = operator == null ? "-"
                : (operator.displayName() == null || operator.displayName().isBlank()
                ? operator.username() : operator.displayName());
        log.info("维护计划已修改，操作人={}，开始时间={}，结束时间={}，原因={}",
                operatorName, startAt, endAt, reason);
        return view;
    }

    public MaintenanceStatusVO stop(AuthPrincipal operator) {
        MaintenanceRecord open = latestOpenRecord();
        MaintenanceStatusVO view = maintenanceService.stop();
        clearDelayQueues();
        if (open != null) {
            LocalDateTime now = LocalDateTime.now();
            boolean scheduled = STATUS_SCHEDULED.equals(open.getStatus())
                    && open.getStartAt() != null
                    && open.getStartAt().isAfter(now);
            updateRecordState(open, scheduled ? STATUS_CANCELLED : STATUS_ENDED,
                    null, now, scheduled ? "CANCEL" : "MANUAL");
        }
        warmAfterMaintenance();
        String operatorName = operator == null ? "-"
                : (operator.displayName() == null || operator.displayName().isBlank()
                ? operator.username() : operator.displayName());
        log.info("系统维护已手动结束，操作人={}", operatorName);
        return view;
    }

    public MaintenanceRecordPageVO records(int page, int pageSize) {
        int current = Math.max(1, page);
        int size = Math.min(100, Math.max(1, pageSize));
        Page<MaintenanceRecord> result = recordMapper.selectPage(new Page<>(current, size),
                Wrappers.<MaintenanceRecord>lambdaQuery()
                        .orderByDesc(MaintenanceRecord::getCreatedAt)
                        .orderByDesc(MaintenanceRecord::getId));
        List<MaintenanceRecordVO> items = result.getRecords().stream()
                .map(this::recordView)
                .toList();
        return new MaintenanceRecordPageVO(items, result.getTotal(), current, size);
    }

    public void activateScheduled(String token) {
        MaintenanceRecord record = findRecordByToken(token);
        if (record == null) {
            log.warn("维护开始消息找不到对应记录，已忽略: token={}", token);
            return;
        }
        if (STATUS_CANCELLED.equals(record.getStatus())
                || STATUS_ENDED.equals(record.getStatus())) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        if (record.getStartAt() != null && record.getStartAt().isAfter(now)) {
            return;
        }
        if (record.getEndAt() != null && !record.getEndAt().isAfter(now)) {
            markEnded(record, "AUTO");
            warmAfterMaintenance();
            return;
        }

        String current = maintenanceService.currentToken();
        if (current == null) {
            // Redis 状态丢失时按记录恢复，保证维护仍然生效。
            maintenanceService.start(record.getReason(), record.getStartAt(), record.getEndAt(),
                    record.getOperatorId(), record.getOperatorName(), token);
        } else if (!current.equals(token)) {
            // 旧的开始消息不能启动新的维护。
            return;
        }

        maintenanceService.activateIfCurrent(token);
        if (STATUS_ACTIVE.equals(record.getStatus()) && record.getActualStartAt() != null) {
            return;
        }
        invalidateAllTokens(token);
        LocalDateTime actualStartAt = record.getActualStartAt() == null
                ? now : record.getActualStartAt();
        record.setActualStartAt(actualStartAt);
        updateRecordState(record, STATUS_ACTIVE, actualStartAt, null, null);
        log.info("系统维护已自动开始，开始时间={}", actualStartAt);
    }

    public void finishScheduled(String token) {
        MaintenanceRecord record = findRecordByToken(token);
        if (record == null
                || STATUS_ENDED.equals(record.getStatus())
                || STATUS_CANCELLED.equals(record.getStatus())) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        if (record.getEndAt() != null && record.getEndAt().isAfter(now)) {
            return;
        }
        String current = maintenanceService.currentToken();
        if (current != null && !current.equals(token)) {
            return;
        }
        if (!maintenanceService.finishIfCurrent(token)) {
            return;
        }
        LocalDateTime actualEndAt = record.getActualEndAt() == null
                ? now : record.getActualEndAt();
        record.setActualEndAt(actualEndAt);
        updateRecordState(record, STATUS_ENDED, null, actualEndAt, "AUTO");
        warmAfterMaintenance();
        log.info("系统维护已自动结束，结束时间={}", actualEndAt);
    }

    private MaintenanceRecord latestOpenRecord() {
        return recordMapper.selectOne(Wrappers.<MaintenanceRecord>lambdaQuery()
                .in(MaintenanceRecord::getStatus, STATUS_SCHEDULED, STATUS_ACTIVE)
                .orderByDesc(MaintenanceRecord::getCreatedAt)
                .last("LIMIT 1"));
    }

    private MaintenanceRecord findRecordByToken(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        return recordMapper.selectOne(Wrappers.<MaintenanceRecord>lambdaQuery()
                .eq(MaintenanceRecord::getToken, token)
                .last("LIMIT 1"));
    }

    private void markEnded(MaintenanceRecord record, String endMode) {
        if (record == null) {
            return;
        }
        LocalDateTime actualEndAt = record.getActualEndAt() == null
                ? LocalDateTime.now() : record.getActualEndAt();
        record.setActualEndAt(actualEndAt);
        updateRecordState(record, STATUS_ENDED, null, actualEndAt, endMode);
    }

    /** 只更新状态相关字段，避免与管理员同时编辑开始/结束时间时互相覆盖。 */
    private void updateRecordState(MaintenanceRecord record, String status,
                                   LocalDateTime actualStartAt, LocalDateTime actualEndAt,
                                   String endMode) {
        if (record == null || record.getId() == null) {
            return;
        }
        recordMapper.update(null, Wrappers.<MaintenanceRecord>lambdaUpdate()
                .eq(MaintenanceRecord::getId, record.getId())
                .set(status != null, MaintenanceRecord::getStatus, status)
                .set(actualStartAt != null, MaintenanceRecord::getActualStartAt, actualStartAt)
                .set(actualEndAt != null, MaintenanceRecord::getActualEndAt, actualEndAt)
                .set(endMode != null, MaintenanceRecord::getEndMode, endMode)
                .set(MaintenanceRecord::getUpdatedAt, LocalDateTime.now()));
    }

    private void invalidateAllTokens(String token) {
        sessionService.deleteAll();
        accessTokenService.evictAllCache();
        cacheService.putString(WARM_MARKER_KEY, token, WARM_MARKER_TTL);
        log.info("维护开始，已强制清除全部 Redis 会话与授权码缓存");
    }

    private void scheduleStart(String token, LocalDateTime startAt, LocalDateTime endAt) {
        if (!appProperties.getRabbit().isEnabled()) {
            log.info("RabbitMQ 已关闭，无法预约维护开始");
            return;
        }
        try {
            rabbitAdmin.purgeQueue(MessagingQueues.MAINTENANCE_START_SCHEDULE, false);
            long delay = Math.max(1000L, Duration.between(LocalDateTime.now(), startAt).toMillis());
            String payload = JsonUtils.toJson(new MaintenanceStartMessage(token, startAt, endAt));
            rabbitTemplate.convertAndSend("", MessagingQueues.MAINTENANCE_START_SCHEDULE, payload,
                    message -> {
                        message.getMessageProperties().setExpiration(String.valueOf(delay));
                        message.getMessageProperties().setContentType(
                                MediaType.APPLICATION_JSON_VALUE);
                        message.getMessageProperties().setDeliveryMode(
                                MessageDeliveryMode.PERSISTENT);
                        return message;
                    });
            log.info("维护开始消息已投递到延迟队列，{} ms 后进入死信队列", delay);
        } catch (Exception exception) {
            log.warn("维护开始消息投递失败: {}", exception.getMessage());
        }
    }

    private void scheduleEnd(String token, LocalDateTime endAt) {
        if (!appProperties.getRabbit().isEnabled()) {
            log.info("RabbitMQ 已关闭，维护结束依赖 Redis TTL");
            return;
        }
        try {
            rabbitAdmin.purgeQueue(MessagingQueues.MAINTENANCE_SCHEDULE, false);
            long delay = Math.max(1000L, Duration.between(LocalDateTime.now(), endAt).toMillis());
            String payload = JsonUtils.toJson(new MaintenanceEndMessage(token, endAt));
            rabbitTemplate.convertAndSend("", MessagingQueues.MAINTENANCE_SCHEDULE, payload,
                    message -> {
                        message.getMessageProperties().setExpiration(String.valueOf(delay));
                        message.getMessageProperties().setContentType(
                                MediaType.APPLICATION_JSON_VALUE);
                        message.getMessageProperties().setDeliveryMode(
                                MessageDeliveryMode.PERSISTENT);
                        return message;
                    });
            log.info("维护结束消息已投递到延迟队列，{} ms 后进入死信队列", delay);
        } catch (Exception exception) {
            log.warn("维护结束消息投递失败，将依赖 Redis TTL: {}", exception.getMessage());
        }
    }

    private void clearDelayQueues() {
        if (!appProperties.getRabbit().isEnabled()) {
            return;
        }
        try {
            rabbitAdmin.purgeQueue(MessagingQueues.MAINTENANCE_START_SCHEDULE, false);
        } catch (Exception exception) {
            log.warn("清理维护开始延迟队列失败: {}", exception.getMessage());
        }
        try {
            rabbitAdmin.purgeQueue(MessagingQueues.MAINTENANCE_SCHEDULE, false);
        } catch (Exception exception) {
            log.warn("清理维护结束延迟队列失败: {}", exception.getMessage());
        }
    }

    private void warmAfterMaintenance() {
        if (maintenanceService.isActive()) {
            return;
        }
        try {
            if (cacheService.getString(WARM_MARKER_KEY) == null) {
                return;
            }
            accessTokenService.warmCache();
            cacheService.evict(WARM_MARKER_KEY);
            log.info("维护结束，授权码缓存已重新预热");
        } catch (Exception exception) {
            log.warn("维护结束后预热授权码缓存失败: {}", exception.getMessage());
        }
    }

    private MaintenanceRecordVO recordView(MaintenanceRecord record) {
        MaintenanceRecordVO view = new MaintenanceRecordVO();
        BeanUtils.copyProperties(record, view);
        return view;
    }
}
