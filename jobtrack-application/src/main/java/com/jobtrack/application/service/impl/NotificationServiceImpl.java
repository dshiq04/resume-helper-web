package com.jobtrack.application.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jobtrack.application.mapper.NotificationMapper;
import com.jobtrack.application.mapper.NotificationRecipientMapper;
import com.jobtrack.application.pojo.dto.NotificationDTO;
import com.jobtrack.application.pojo.po.Notification;
import com.jobtrack.application.pojo.po.NotificationRead;
import com.jobtrack.application.pojo.po.NotificationRecipient;
import com.jobtrack.application.pojo.vo.AdminNotificationVO;
import com.jobtrack.application.pojo.vo.NotificationReaderVO;
import com.jobtrack.application.pojo.vo.NotificationReadersVO;
import com.jobtrack.application.pojo.vo.NotificationRecipientVO;
import com.jobtrack.application.pojo.vo.NotificationSenderVO;
import com.jobtrack.application.pojo.vo.UserNotificationDetailVO;
import com.jobtrack.application.pojo.vo.UserNotificationVO;
import com.jobtrack.application.service.NotificationImageService;
import com.jobtrack.application.service.NotificationReadStore;
import com.jobtrack.application.service.NotificationService;
import com.jobtrack.application.service.NotificationSseService;
import com.jobtrack.common.api.PageResult;
import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
import com.jobtrack.common.util.JsonUtils;
import com.jobtrack.system.config.AppProperties;
import com.jobtrack.system.config.DatabaseDialect;
import com.jobtrack.system.mapper.SysUserMapper;
import com.jobtrack.system.mapper.UserProfileMapper;
import com.jobtrack.system.messaging.AsyncTaskPublisher;
import com.jobtrack.system.messaging.MessagingQueues;
import com.jobtrack.system.messaging.NotificationDeliverMessage;
import com.jobtrack.system.messaging.NotificationPublishMessage;
import com.jobtrack.system.pojo.po.SysUser;
import com.jobtrack.system.pojo.po.UserProfile;
import com.jobtrack.system.security.AuthPrincipal;
import com.jobtrack.system.service.AvatarService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 站内通知实现。
 *
 * <p>通知为全局数据，不区分工作区。普通用户接收范围为未注销、已启用且非管理员角色的账号；
 * 管理端已读 / 未读人数与用户列表都按这一范围统计。定时发送使用 RabbitMQ
 * 延迟队列 + 死信交换机：消息先进入没有消费者的延迟队列并设置 TTL，
 * 到期后经死信交换机进入消费队列，消费者把通知状态改为已发布。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements NotificationService {

    private static final String MODE_IMMEDIATE = "IMMEDIATE";
    private static final String MODE_SCHEDULED = "SCHEDULED";
    private static final String STATUS_SCHEDULED = "SCHEDULED";
    private static final String STATUS_PUBLISHED = "PUBLISHED";
    private static final String RECIPIENT_ALL = "ALL";
    private static final String RECIPIENT_SPECIFIC = "SPECIFIC";

    private final NotificationMapper notificationMapper;
    private final NotificationReadStore readStore;
    private final NotificationRecipientMapper recipientMapper;
    private final SysUserMapper userMapper;
    private final UserProfileMapper profileMapper;
    private final AvatarService avatarService;
    private final RabbitTemplate rabbitTemplate;
    private final AppProperties appProperties;
    private final DatabaseDialect databaseDialect;
    private final AsyncTaskPublisher publisher;
    private final NotificationSseService sseService;
    private final NotificationImageService imageService;

    @Override
    public PageResult<AdminNotificationVO> page(int page, int pageSize, String search) {
        int current = Math.max(1, page);
        int size = Math.min(100, Math.max(1, pageSize));
        String keyword = search == null ? "" : search.trim();
        var query = Wrappers.<Notification>lambdaQuery();
        if (!keyword.isEmpty()) {
            if (databaseDialect.useFullText(keyword)) {
                query.apply("MATCH(title) AGAINST ({0} IN NATURAL LANGUAGE MODE)", keyword);
            } else {
                query.apply("LOWER(title) LIKE {0}", "%" + keyword.toLowerCase(Locale.ROOT) + "%");
            }
        }
        query.orderByDesc(Notification::getCreatedAt).orderByDesc(Notification::getId);
        Page<Notification> result = notificationMapper.selectPage(new Page<>(current, size), query);

        Set<String> activeRecipientIds = activeRecipientIdSet();
        List<String> notificationIds = result.getRecords().stream().map(Notification::getId).toList();
        Map<String, List<NotificationRead>> readsByNotification = loadReads(notificationIds);
        Map<String, List<NotificationRecipient>> targetsByNotification =
                loadRecipients(notificationIds);
        List<AdminNotificationVO> items = result.getRecords().stream()
                .map(item -> adminView(item, activeRecipientIds,
                        targetsByNotification.getOrDefault(item.getId(), List.of()),
                        readsByNotification.getOrDefault(item.getId(), List.of())))
                .toList();
        return PageResult.of(items, result.getTotal(), current, size);
    }

    @Override
    public AdminNotificationVO get(String id) {
        Notification record = require(id);
        List<NotificationRead> reads = readStore.listByNotification(id);
        List<NotificationRecipient> targets = recipientMapper.selectList(
                Wrappers.<NotificationRecipient>lambdaQuery()
                        .eq(NotificationRecipient::getNotificationId, id));
        return adminView(record, activeRecipientIdSet(), targets, reads);
    }

    @Override
    @Transactional
    public AdminNotificationVO create(NotificationDTO request, AuthPrincipal operator) {
        Normalized normalized = normalize(request, null);
        TargetRecipients targetRecipients = resolveTarget(request.getRecipientType(),
                request.getRecipientIds(), null);
        Notification notification = new Notification();
        notification.setTitle(normalized.title());
        notification.setContent(normalized.content());
        notification.setEnabled(normalized.enabled());
        notification.setMode(normalized.mode());
        notification.setCreatedBy(operator == null ? null : operator.id());
        notification.setCreatedByName(operatorName(operator));
        Sender sender = resolveSender(request.getSenderId(), operator, null);
        notification.setSenderId(sender.id());
        notification.setSenderName(sender.name());
        if (MODE_SCHEDULED.equals(normalized.mode())) {
            notification.setStatus(STATUS_SCHEDULED);
            notification.setScheduledAt(normalized.scheduledAt());
            notification.setPublishedAt(null);
            notification.setToken(UUID.randomUUID().toString());
        } else {
            notification.setStatus(STATUS_PUBLISHED);
            notification.setScheduledAt(null);
            notification.setPublishedAt(LocalDateTime.now());
            notification.setToken(null);
        }
        notificationMapper.insert(notification);
        saveRecipients(notification.getId(), targetRecipients);
        if (MODE_SCHEDULED.equals(normalized.mode())) {
            publishDelay(notification);
        } else {
            deliverOnPublish(notification);
        }
        return get(notification.getId());
    }

    @Override
    @Transactional
    public AdminNotificationVO update(String id, NotificationDTO request, AuthPrincipal operator) {
        Notification record = require(id);
        boolean wasPublished = STATUS_PUBLISHED.equals(record.getStatus())
                && record.getPublishedAt() != null;
        String oldMode = record.getMode();
        LocalDateTime oldScheduledAt = record.getScheduledAt();
        LocalDateTime oldPublishedAt = record.getPublishedAt();
        Normalized normalized = normalize(request, record);
        TargetRecipients targetRecipients = resolveTarget(request.getRecipientType(),
                request.getRecipientIds(), record);

        record.setTitle(normalized.title());
        record.setContent(normalized.content());
        record.setEnabled(normalized.enabled());
        Sender sender = resolveSender(request.getSenderId(), operator, record);
        record.setSenderId(sender.id());
        record.setSenderName(sender.name());
        boolean publishDelayNeeded = false;
        if (MODE_IMMEDIATE.equals(normalized.mode())) {
            record.setMode(MODE_IMMEDIATE);
            record.setStatus(STATUS_PUBLISHED);
            record.setScheduledAt(null);
            record.setPublishedAt(wasPublished ? oldPublishedAt : LocalDateTime.now());
            record.setToken(null);
        } else {
            boolean unchangedPublished = wasPublished && MODE_SCHEDULED.equals(oldMode)
                    && oldScheduledAt != null && normalized.scheduledAt().equals(oldScheduledAt);
            record.setMode(MODE_SCHEDULED);
            record.setScheduledAt(normalized.scheduledAt());
            if (unchangedPublished) {
                record.setStatus(STATUS_PUBLISHED);
                record.setPublishedAt(oldPublishedAt);
                record.setToken(null);
            } else {
                record.setStatus(STATUS_SCHEDULED);
                record.setPublishedAt(null);
                record.setToken(UUID.randomUUID().toString());
                publishDelayNeeded = true;
            }
        }
        notificationMapper.updateById(record);
        saveRecipients(id, targetRecipients);
        // 通知修改后清空全部已读记录（Redis 集合 + MySQL），接收人需要重新查看并停留 5 秒才会重新记录已读。
        readStore.clear(id);
        if (publishDelayNeeded) {
            publishDelay(record);
        }
        // 已发布通知修改后再次通过 RabbitMQ -> SSE 广播最新内容。
        if (STATUS_PUBLISHED.equals(record.getStatus())) {
            deliverOnPublish(record);
        }
        return get(id);
    }

    @Override
    @Transactional
    public AdminNotificationVO setEnabled(String id, boolean enabled) {
        Notification record = require(id);
        boolean wasEnabled = Boolean.TRUE.equals(record.getEnabled());
        boolean wasPublished = STATUS_PUBLISHED.equals(record.getStatus())
                && record.getPublishedAt() != null;
        record.setEnabled(enabled);
        boolean publishDelayNeeded = false;
        boolean deliverNeeded = false;
        LocalDateTime now = LocalDateTime.now();
        if (enabled && MODE_SCHEDULED.equals(record.getMode())
                && STATUS_SCHEDULED.equals(record.getStatus()) && record.getScheduledAt() != null) {
            if (!record.getScheduledAt().isAfter(now)) {
                record.setStatus(STATUS_PUBLISHED);
                record.setPublishedAt(record.getScheduledAt());
                record.setToken(null);
                if (!wasPublished) {
                    deliverNeeded = true;
                }
            } else {
                // 重新生成 token 并投递延迟消息，确保禁用期间错过消费时也能按时发布。
                record.setToken(UUID.randomUUID().toString());
                publishDelayNeeded = true;
            }
        }
        if (enabled && !wasEnabled && STATUS_PUBLISHED.equals(record.getStatus())
                && record.getPublishedAt() != null && !record.getPublishedAt().isAfter(now)) {
            deliverNeeded = true;
        }
        notificationMapper.updateById(record);
        if (publishDelayNeeded) {
            publishDelay(record);
        }
        if (deliverNeeded) {
            deliverOnPublish(record);
        }
        return get(id);
    }

    @Override
    @Transactional
    public void delete(String id) {
        Notification record = require(id);
        // 清理 MySQL 与 Redis 中该通知的全部已读记录（含 Redis 待落库集合与索引）。
        readStore.clear(id);
        recipientMapper.delete(Wrappers.<NotificationRecipient>lambdaQuery()
                .eq(NotificationRecipient::getNotificationId, id));
        // 清理正文引用的图片记录，对象存储文件经 RabbitMQ 文件清理队列异步删除。
        imageService.deleteByContent(record.getContent());
        notificationMapper.deleteById(id);
    }

    @Override
    public NotificationReadersVO readers(String id) {
        Notification record = require(id);
        List<SysUser> active = activeRecipients();
        Map<String, SysUser> activeMap = new LinkedHashMap<>();
        for (SysUser user : active) {
            activeMap.put(user.getId(), user);
        }
        Map<String, SysUser> recipientMap = scopedRecipients(id, activeMap);
        List<NotificationRead> reads = readStore.listByNotification(id);
        Map<String, NotificationRead> readByUser = new LinkedHashMap<>();
        for (NotificationRead read : reads) {
            if (recipientMap.containsKey(read.getUserId())) {
                readByUser.putIfAbsent(read.getUserId(), read);
            }
        }
        Map<String, UserProfile> profiles = profilesOf(new ArrayList<>(recipientMap.keySet()));

        List<NotificationReaderVO> readUsers = readByUser.values().stream()
                .sorted((left, right) -> {
                    LocalDateTime l = left.getReadAt();
                    LocalDateTime r = right.getReadAt();
                    if (l == null && r == null) return 0;
                    if (l == null) return 1;
                    if (r == null) return -1;
                    return r.compareTo(l);
                })
                .map(read -> readerView(recipientMap.get(read.getUserId()), profiles,
                        read.getReadAt()))
                .toList();
        List<NotificationReaderVO> unreadUsers = recipientMap.values().stream()
                .filter(user -> !readByUser.containsKey(user.getId()))
                .sorted(Comparator.comparing(user -> user.getUsername() == null
                        ? "" : user.getUsername(), String.CASE_INSENSITIVE_ORDER))
                .map(user -> readerView(user, profiles, null))
                .toList();

        NotificationReadersVO view = new NotificationReadersVO();
        view.setNotificationId(record.getId());
        view.setTitle(record.getTitle());
        view.setReadCount(readUsers.size());
        view.setUnreadCount(unreadUsers.size());
        view.setTotalCount(recipientMap.size());
        view.setReadUsers(readUsers);
        view.setUnreadUsers(unreadUsers);
        return view;
    }

    @Override
    public List<NotificationSenderVO> senders(String search) {
        String keyword = search == null ? "" : search.trim();
        var query = Wrappers.<SysUser>lambdaQuery()
                .and(w -> w.isNull(SysUser::getEnabled).or().eq(SysUser::getEnabled, true))
                .and(w -> w.isNull(SysUser::getStatus).or().ne(SysUser::getStatus, "CANCELLED"));
        if (!keyword.isEmpty()) {
            query.and(w -> w.like(SysUser::getUsername, keyword)
                    .or().like(SysUser::getDisplayName, keyword));
        }
        query.orderByAsc(SysUser::getUsername).last("LIMIT 100");
        List<SysUser> users = userMapper.selectList(query);
        Map<String, UserProfile> profiles = profilesOf(users.stream().map(SysUser::getId).toList());
        List<NotificationSenderVO> result = new ArrayList<>(users.size());
        for (SysUser user : users) {
            NotificationSenderVO vo = new NotificationSenderVO();
            vo.setId(user.getId());
            vo.setUsername(user.getUsername());
            String displayName = user.getDisplayName();
            if (displayName == null || displayName.isBlank()) {
                displayName = user.getUsername();
            }
            vo.setDisplayName(displayName);
            UserProfile profile = profiles.get(user.getId());
            if (profile != null) {
                vo.setAvatarUrl(avatarService.url(user.getId(), profile.getAvatarUrl()));
            }
            result.add(vo);
        }
        return result;
    }

    @Override
    public List<NotificationRecipientVO> recipients(String search) {
        String keyword = search == null ? "" : search.trim();
        var query = Wrappers.<SysUser>lambdaQuery()
                .and(w -> w.isNull(SysUser::getEnabled).or().eq(SysUser::getEnabled, true))
                .and(w -> w.isNull(SysUser::getStatus).or().ne(SysUser::getStatus, "CANCELLED"))
                .and(w -> w.isNull(SysUser::getRole).or().apply("UPPER(role) <> 'ADMIN'"));
        if (!keyword.isEmpty()) {
            query.and(w -> w.like(SysUser::getUsername, keyword)
                    .or().like(SysUser::getDisplayName, keyword));
        }
        query.orderByAsc(SysUser::getUsername).last("LIMIT 100");
        List<SysUser> users = userMapper.selectList(query);
        Map<String, UserProfile> profiles = profilesOf(users.stream().map(SysUser::getId).toList());
        List<NotificationRecipientVO> result = new ArrayList<>(users.size());
        for (SysUser user : users) {
            NotificationRecipientVO vo = new NotificationRecipientVO();
            vo.setId(user.getId());
            vo.setUsername(user.getUsername());
            String displayName = user.getDisplayName();
            if (displayName == null || displayName.isBlank()) {
                displayName = user.getUsername();
            }
            vo.setDisplayName(displayName);
            UserProfile profile = profiles.get(user.getId());
            if (profile != null) {
                vo.setAvatarUrl(avatarService.url(user.getId(), profile.getAvatarUrl()));
            }
            result.add(vo);
        }
        return result;
    }

    @Override
    public List<UserNotificationVO> listForUser(AuthPrincipal principal) {
        return listForUser(principal, null);
    }

    @Override
    public PageResult<UserNotificationVO> pageForUser(
            AuthPrincipal principal, int page, int pageSize, String search, String status) {
        int current = Math.max(1, page);
        int size = Math.min(100, Math.max(1, pageSize));
        String keyword = search == null ? "" : search.trim();
        List<UserNotificationVO> rows = listForUser(principal, keyword);
        String state = status == null ? "" : status.trim().toUpperCase(Locale.ROOT);
        if ("READ".equals(state)) {
            rows = rows.stream().filter(UserNotificationVO::isRead).toList();
        } else if ("UNREAD".equals(state)) {
            rows = rows.stream().filter(item -> !item.isRead()).toList();
        }
        int total = rows.size();
        int from = Math.min((current - 1) * size, total);
        int to = Math.min(from + size, total);
        return PageResult.of(new ArrayList<>(rows.subList(from, to)), total, current, size);
    }

    @Override
    public long unreadCountForUser(AuthPrincipal principal) {
        return listForUser(principal, null).stream()
                .filter(item -> !item.isRead())
                .count();
    }

    private List<UserNotificationVO> listForUser(AuthPrincipal principal, String search) {
        LocalDateTime now = LocalDateTime.now();
        String userId = principal == null ? null : principal.id();
        var query = Wrappers.<Notification>lambdaQuery()
                .eq(Notification::getEnabled, true)
                .eq(Notification::getStatus, STATUS_PUBLISHED)
                .le(Notification::getPublishedAt, now);
        if (userId == null) {
            query.apply("NOT EXISTS (SELECT 1 FROM notification_recipient nr "
                    + "WHERE nr.notification_id = notification.id)");
        } else {
            query.apply("(NOT EXISTS (SELECT 1 FROM notification_recipient nr "
                    + "WHERE nr.notification_id = notification.id) OR EXISTS "
                    + "(SELECT 1 FROM notification_recipient nr "
                    + "WHERE nr.notification_id = notification.id AND nr.user_id = {0}))", userId);
        }
        if (search != null && !search.isBlank()) {
            String keyword = search.trim();
            if (databaseDialect.useFullText(keyword)) {
                query.apply("MATCH(title) AGAINST ({0} IN NATURAL LANGUAGE MODE)", keyword);
            } else {
                query.apply("LOWER(title) LIKE {0}", "%" + keyword.toLowerCase(Locale.ROOT) + "%");
            }
        }
        query.orderByDesc(Notification::getPublishedAt)
                .orderByDesc(Notification::getId);
        List<Notification> rows = notificationMapper.selectList(query);
        Set<String> readIds = userId != null && !rows.isEmpty()
                ? readStore.readNotificationIds(userId,
                        rows.stream().map(Notification::getId).toList())
                : new HashSet<>();
        return rows.stream().map(item -> {
            UserNotificationVO vo = new UserNotificationVO();
            vo.setId(item.getId());
            vo.setTitle(item.getTitle());
            vo.setRead(readIds.contains(item.getId()));
            vo.setPublishedAt(item.getPublishedAt());
            return vo;
        }).toList();
    }

    @Override
    public UserNotificationDetailVO detailForUser(String id, AuthPrincipal principal) {
        Notification record = requireVisible(id, principal);
        NotificationRead read = principal == null ? null : readStore.findRead(id, principal.id());
        return detailView(record, read);
    }

    @Override
    public UserNotificationDetailVO markRead(String id, AuthPrincipal principal) {
        if (principal == null) {
            throw BusinessException.unauthorized(ErrorCodes.UNAUTHORIZED, "请先登录");
        }
        Notification record = requireVisible(id, principal);
        NotificationRead read = readStore.markRead(id, principal.id());
        return detailView(record, read);
    }

    @Override
    @Transactional
    public void activateScheduled(String notificationId, String token) {
        Notification record = notificationId == null ? null : notificationMapper.selectById(notificationId);
        if (record == null) {
            log.debug("定时通知不存在，忽略延迟消息: {}", notificationId);
            return;
        }
        if (token == null || !token.equals(record.getToken())
                || !STATUS_SCHEDULED.equals(record.getStatus())) {
            log.debug("定时通知消息已失效，忽略: {}", notificationId);
            return;
        }
        if (!Boolean.TRUE.equals(record.getEnabled())) {
            log.info("定时通知已禁用，跳过本次发布: {}", notificationId);
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime scheduledAt = record.getScheduledAt();
        record.setStatus(STATUS_PUBLISHED);
        record.setPublishedAt(scheduledAt != null && !scheduledAt.isAfter(now) ? scheduledAt : now);
        record.setToken(null);
        notificationMapper.updateById(record);
        deliverOnPublish(record);
        log.info("通知已按定时发布: id={}, title={}", record.getId(), record.getTitle());
    }

    @Override
    public void recoverScheduled() {
        List<Notification> list = notificationMapper.selectList(Wrappers.<Notification>lambdaQuery()
                .eq(Notification::getStatus, STATUS_SCHEDULED)
                .orderByAsc(Notification::getScheduledAt));
        if (list.isEmpty()) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        for (Notification record : list) {
            if (!Boolean.TRUE.equals(record.getEnabled())) {
                continue;
            }
            LocalDateTime scheduledAt = record.getScheduledAt();
            if (scheduledAt == null || !scheduledAt.isAfter(now)) {
                record.setStatus(STATUS_PUBLISHED);
                record.setPublishedAt(scheduledAt == null ? now : scheduledAt);
                record.setToken(null);
                notificationMapper.updateById(record);
                deliverOnPublish(record);
                log.info("启动恢复：定时通知已到期并发布: id={}", record.getId());
            } else {
                if (record.getToken() == null || record.getToken().isBlank()) {
                    record.setToken(UUID.randomUUID().toString());
                    notificationMapper.updateById(record);
                }
                publishDelay(record);
            }
        }
    }

    private Normalized normalize(NotificationDTO request, Notification existing) {
        String title = request.getTitle() == null ? "" : request.getTitle().trim();
        if (title.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.NAME_REQUIRED, "请输入通知名称");
        }
        if (title.length() > 255) {
            throw BusinessException.badRequest(ErrorCodes.NAME_TOO_LONG, "通知名称不能超过 255 个字符");
        }
        String content = request.getContent() == null ? "" : request.getContent();
        if (content.trim().isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_REQUEST, "请输入通知内容");
        }
        String mode = request.getMode() == null ? ""
                : request.getMode().trim().toUpperCase(Locale.ROOT);
        if (!MODE_IMMEDIATE.equals(mode) && !MODE_SCHEDULED.equals(mode)) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_REQUEST,
                    "发送模式只能为立即发送或定时发送");
        }
        boolean enabled = request.getEnabled() == null
                ? (existing == null || !Boolean.FALSE.equals(existing.getEnabled()))
                : request.getEnabled();
        LocalDateTime scheduledAt = null;
        if (MODE_SCHEDULED.equals(mode)) {
            scheduledAt = request.getScheduledAt();
            if (scheduledAt == null) {
                throw BusinessException.badRequest(ErrorCodes.INVALID_TIME, "请选择定时发送时间");
            }
            scheduledAt = scheduledAt.withNano(0);
            boolean unchangedPublished = existing != null
                    && STATUS_PUBLISHED.equals(existing.getStatus())
                    && MODE_SCHEDULED.equals(existing.getMode())
                    && existing.getScheduledAt() != null
                    && scheduledAt.equals(existing.getScheduledAt());
            if (!scheduledAt.isAfter(LocalDateTime.now()) && !unchangedPublished) {
                throw BusinessException.badRequest(ErrorCodes.INVALID_TIME,
                        "定时发送时间必须晚于当前时间");
            }
        }
        return new Normalized(title, content, enabled, mode, scheduledAt);
    }

    /**
     * 通知发布后通过 RabbitMQ 投递实时事件，消费者再经 SSE 推送给在线接收人浏览器。
     * 在事务提交后触发，避免客户端收到事件时列表还查不到刚发布的通知。
     */
    private void deliverOnPublish(Notification notification) {
        if (notification == null || notification.getId() == null
                || !Boolean.TRUE.equals(notification.getEnabled())) {
            return;
        }
        Runnable action = () -> {
            try {
                List<NotificationRecipient> targetRows = recipientMapper.selectList(
                        Wrappers.<NotificationRecipient>lambdaQuery()
                                .eq(NotificationRecipient::getNotificationId, notification.getId()));
                List<String> targetIds = targetRows.stream()
                        .map(NotificationRecipient::getUserId)
                        .filter(Objects::nonNull).distinct().toList();
                boolean specific = !targetIds.isEmpty();
                LocalDateTime publishedAt = notification.getPublishedAt() == null
                        ? LocalDateTime.now() : notification.getPublishedAt();
                NotificationDeliverMessage message = new NotificationDeliverMessage(
                        notification.getId(),
                        notification.getTitle(),
                        previewOf(notification.getContent()),
                        senderNameOf(notification),
                        publishedAt,
                        specific ? RECIPIENT_SPECIFIC : RECIPIENT_ALL,
                        specific ? targetIds : List.of());
                if (!publisher.publishNotificationDeliver(message)) {
                    // RabbitMQ 不可用时降级为本地 SSE 直推，保证当前实例在线用户仍能收到。
                    sseService.deliver(message);
                }
            } catch (Exception exception) {
                log.warn("通知实时投递失败: id={}, {}", notification.getId(),
                        exception.getMessage());
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()
                && TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    private String senderNameOf(Notification record) {
        String senderName = record.getSenderName();
        if (senderName == null || senderName.isBlank()) {
            senderName = record.getCreatedByName();
        }
        return senderName;
    }

    private String previewOf(String content) {
        if (content == null) {
            return "";
        }
        String text = content
                .replaceAll("!\\[[^\\]]*\\]\\([^)]*\\)", "")
                .replaceAll("\\[([^\\]]*)\\]\\([^)]*\\)", "$1")
                .replaceAll("```[\\s\\S]*?```", " ")
                .replaceAll("[#>*_`~|]+", " ")
                .replaceAll("\\s+", " ")
                .trim();
        return text.length() > 160 ? text.substring(0, 160) + "…" : text;
    }

    private void publishDelay(Notification notification) {
        if (!appProperties.getRabbit().isEnabled()) {
            log.info("RabbitMQ 已关闭，定时通知等待下次启动时恢复: id={}", notification.getId());
            return;
        }
        LocalDateTime scheduledAt = notification.getScheduledAt();
        if (scheduledAt == null || notification.getToken() == null) {
            return;
        }
        long delay = Math.max(1000L, Duration.between(LocalDateTime.now(), scheduledAt).toMillis());
        String payload = JsonUtils.toJson(new NotificationPublishMessage(
                notification.getId(), notification.getToken(), scheduledAt));
        try {
            rabbitTemplate.convertAndSend("", MessagingQueues.NOTIFICATION_PUBLISH_DELAY, payload,
                    message -> {
                        message.getMessageProperties().setExpiration(String.valueOf(delay));
                        message.getMessageProperties().setContentType(
                                MediaType.APPLICATION_JSON_VALUE);
                        message.getMessageProperties().setDeliveryMode(
                                MessageDeliveryMode.PERSISTENT);
                        return message;
                    });
            log.info("通知定时发布消息已投递到延迟队列，{} ms 后进入死信队列: id={}",
                    delay, notification.getId());
        } catch (Exception exception) {
            log.warn("通知定时发布消息投递失败: id={}, {}",
                    notification.getId(), exception.getMessage());
        }
    }

    private Notification require(String id) {
        Notification record = id == null ? null : notificationMapper.selectById(id);
        if (record == null) {
            throw BusinessException.notFound(ErrorCodes.NOT_FOUND, "通知不存在");
        }
        return record;
    }

    private Notification requireVisible(String id, AuthPrincipal principal) {
        Notification record = id == null ? null : notificationMapper.selectById(id);
        LocalDateTime now = LocalDateTime.now();
        if (record == null || !Boolean.TRUE.equals(record.getEnabled())
                || !STATUS_PUBLISHED.equals(record.getStatus())
                || record.getPublishedAt() == null
                || record.getPublishedAt().isAfter(now)) {
            throw BusinessException.notFound(ErrorCodes.NOT_FOUND, "通知不存在或尚未发布");
        }
        Long targeted = recipientMapper.selectCount(Wrappers.<NotificationRecipient>lambdaQuery()
                .eq(NotificationRecipient::getNotificationId, id));
        if (targeted != null && targeted > 0) {
            String userId = principal == null ? null : principal.id();
            if (userId == null) {
                throw BusinessException.notFound(ErrorCodes.NOT_FOUND, "通知不存在或尚未发布");
            }
            Long mine = recipientMapper.selectCount(Wrappers.<NotificationRecipient>lambdaQuery()
                    .eq(NotificationRecipient::getNotificationId, id)
                    .eq(NotificationRecipient::getUserId, userId));
            if (mine == null || mine == 0) {
                throw BusinessException.notFound(ErrorCodes.NOT_FOUND, "通知不存在或尚未发布");
            }
        }
        return record;
    }

    private List<SysUser> activeRecipients() {
        return userMapper.selectList(Wrappers.<SysUser>lambdaQuery()
                .and(w -> w.isNull(SysUser::getEnabled).or().eq(SysUser::getEnabled, true))
                .and(w -> w.isNull(SysUser::getStatus).or().ne(SysUser::getStatus, "CANCELLED"))
                .and(w -> w.isNull(SysUser::getRole).or().apply("UPPER(role) <> 'ADMIN'"))
                .orderByAsc(SysUser::getId));
    }

    private Set<String> activeRecipientIdSet() {
        return activeRecipients().stream().map(SysUser::getId).collect(Collectors.toSet());
    }

    private Map<String, List<NotificationRecipient>> loadRecipients(List<String> notificationIds) {
        if (notificationIds == null || notificationIds.isEmpty()) {
            return Map.of();
        }
        List<NotificationRecipient> rows = recipientMapper.selectList(
                Wrappers.<NotificationRecipient>lambdaQuery()
                        .in(NotificationRecipient::getNotificationId, notificationIds));
        Map<String, List<NotificationRecipient>> grouped = new HashMap<>();
        for (NotificationRecipient row : rows) {
            grouped.computeIfAbsent(row.getNotificationId(), key -> new ArrayList<>()).add(row);
        }
        return grouped;
    }

    private Map<String, SysUser> scopedRecipients(String notificationId,
                                                  Map<String, SysUser> activeMap) {
        List<NotificationRecipient> targetRows = recipientMapper.selectList(
                Wrappers.<NotificationRecipient>lambdaQuery()
                        .eq(NotificationRecipient::getNotificationId, notificationId));
        Map<String, SysUser> result = new LinkedHashMap<>();
        if (targetRows.isEmpty()) {
            result.putAll(activeMap);
            return result;
        }
        for (NotificationRecipient row : targetRows) {
            SysUser user = activeMap.get(row.getUserId());
            if (user != null) {
                result.putIfAbsent(user.getId(), user);
            }
        }
        return result;
    }

    private TargetRecipients resolveTarget(String recipientTypeRaw, List<String> recipientIdsRaw,
                                           Notification existing) {
        String type = recipientTypeRaw == null ? ""
                : recipientTypeRaw.trim().toUpperCase(Locale.ROOT);
        List<String> existingIds = List.of();
        if (existing != null) {
            existingIds = recipientMapper.selectList(
                    Wrappers.<NotificationRecipient>lambdaQuery()
                            .eq(NotificationRecipient::getNotificationId, existing.getId()))
                    .stream().map(NotificationRecipient::getUserId)
                    .filter(Objects::nonNull).toList();
        }
        if (type.isEmpty()) {
            if (recipientIdsRaw != null) {
                type = RECIPIENT_SPECIFIC;
            } else if (existing != null) {
                type = existingIds.isEmpty() ? RECIPIENT_ALL : RECIPIENT_SPECIFIC;
            } else {
                type = RECIPIENT_ALL;
            }
        }
        if (!RECIPIENT_ALL.equals(type) && !RECIPIENT_SPECIFIC.equals(type)) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_REQUEST,
                    "发送范围只能为全部普通用户或指定接收人");
        }
        if (RECIPIENT_ALL.equals(type)) {
            return new TargetRecipients(RECIPIENT_ALL, List.of());
        }
        List<String> requested = recipientIdsRaw == null ? List.of()
                : recipientIdsRaw.stream().filter(Objects::nonNull)
                .map(String::trim).filter(id -> !id.isEmpty())
                .distinct().toList();
        if (requested.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.USER_REQUIRED, "请选择接收人");
        }
        Set<String> activeIds = activeRecipientIdSet();
        Set<String> existingSet = new HashSet<>(existingIds);
        for (String userId : requested) {
            if (!activeIds.contains(userId) && !existingSet.contains(userId)) {
                throw BusinessException.badRequest(ErrorCodes.USER_NOT_FOUND,
                        "部分接收人不存在或不可用");
            }
        }
        return new TargetRecipients(RECIPIENT_SPECIFIC, requested);
    }

    private void saveRecipients(String notificationId, TargetRecipients target) {
        recipientMapper.delete(Wrappers.<NotificationRecipient>lambdaQuery()
                .eq(NotificationRecipient::getNotificationId, notificationId));
        if (!RECIPIENT_SPECIFIC.equals(target.type())) {
            return;
        }
        for (String userId : target.ids()) {
            NotificationRecipient row = new NotificationRecipient();
            row.setNotificationId(notificationId);
            row.setUserId(userId);
            recipientMapper.insert(row);
        }
    }

    private Map<String, List<NotificationRead>> loadReads(List<String> notificationIds) {
        return readStore.listByNotifications(notificationIds);
    }

    private AdminNotificationVO adminView(Notification record, Set<String> activeRecipientIds,
                                          List<NotificationRecipient> targetRows,
                                          List<NotificationRead> reads) {
        boolean specific = targetRows != null && !targetRows.isEmpty();
        List<String> rawTargetIds = specific ? targetRows.stream()
                .map(NotificationRecipient::getUserId)
                .filter(Objects::nonNull)
                .distinct()
                .toList() : List.of();
        Set<String> scopedIds = specific
                ? rawTargetIds.stream().filter(activeRecipientIds::contains).collect(Collectors.toSet())
                : activeRecipientIds;
        Set<String> readUserIds = new HashSet<>();
        for (NotificationRead read : reads) {
            if (read.getUserId() != null && scopedIds.contains(read.getUserId())) {
                readUserIds.add(read.getUserId());
            }
        }
        long total = scopedIds.size();
        long readCount = readUserIds.size();
        AdminNotificationVO view = new AdminNotificationVO();
        view.setId(record.getId());
        view.setTitle(record.getTitle());
        view.setContent(record.getContent());
        view.setEnabled(record.getEnabled());
        view.setMode(record.getMode());
        view.setStatus(record.getStatus());
        view.setScheduledAt(record.getScheduledAt());
        view.setPublishedAt(record.getPublishedAt());
        view.setCreatedBy(record.getCreatedBy());
        view.setCreatedByName(record.getCreatedByName());
        view.setSenderId(record.getSenderId() != null && !record.getSenderId().isBlank()
                ? record.getSenderId() : record.getCreatedBy());
        view.setSenderName(record.getSenderName() != null && !record.getSenderName().isBlank()
                ? record.getSenderName() : record.getCreatedByName());
        view.setCreatedAt(record.getCreatedAt());
        view.setUpdatedAt(record.getUpdatedAt());
        view.setTotalCount(total);
        view.setReadCount(readCount);
        view.setUnreadCount(Math.max(0, total - readCount));
        view.setRecipientType(specific ? RECIPIENT_SPECIFIC : RECIPIENT_ALL);
        view.setRecipientIds(rawTargetIds);
        return view;
    }

    private UserNotificationDetailVO detailView(Notification record, NotificationRead read) {
        UserNotificationDetailVO view = new UserNotificationDetailVO();
        view.setId(record.getId());
        view.setTitle(record.getTitle());
        view.setContent(record.getContent());
        view.setPublishedAt(record.getPublishedAt());
        view.setRead(read != null);
        view.setReadAt(read == null ? null : read.getReadAt());
        view.setSenderName(senderNameOf(record));
        return view;
    }

    /**
     * 解析发送方：显式传入 senderId 时校验用户存在且可用；
     * 未传时编辑沿用原发送方、新建默认当前操作管理员。
     */
    private Sender resolveSender(String senderId, AuthPrincipal operator, Notification existing) {
        String targetId = senderId == null ? "" : senderId.trim();
        if (targetId.isEmpty() && existing != null
                && existing.getSenderId() != null && !existing.getSenderId().isBlank()) {
            targetId = existing.getSenderId();
        }
        if (targetId.isEmpty()) {
            if (existing != null && existing.getSenderId() != null) {
                return new Sender(existing.getSenderId(), existing.getSenderName());
            }
            return new Sender(operator == null ? null : operator.id(), operatorName(operator));
        }
        SysUser user = userMapper.selectById(targetId);
        if (user == null || "CANCELLED".equalsIgnoreCase(user.getStatus())
                || Boolean.FALSE.equals(user.getEnabled())) {
            // 编辑历史通知时允许保留已失效的原发送方快照。
            if (existing != null && targetId.equals(existing.getSenderId())) {
                return new Sender(existing.getSenderId(), existing.getSenderName());
            }
            throw BusinessException.badRequest(ErrorCodes.USER_NOT_FOUND, "发送方用户不存在或不可用");
        }
        String displayName = user.getDisplayName();
        if (displayName == null || displayName.isBlank()) {
            displayName = user.getUsername();
        }
        return new Sender(user.getId(), displayName);
    }

    private Map<String, UserProfile> profilesOf(List<String> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        List<UserProfile> profiles = profileMapper.selectAvatarsIgnoreTenant(userIds);
        Map<String, UserProfile> result = new HashMap<>();
        if (profiles != null) {
            for (UserProfile profile : profiles) {
                if (profile != null && profile.getUserId() != null) {
                    result.putIfAbsent(profile.getUserId(), profile);
                }
            }
        }
        return result;
    }

    private NotificationReaderVO readerView(SysUser user, Map<String, UserProfile> profiles,
                                            LocalDateTime readAt) {
        NotificationReaderVO view = new NotificationReaderVO();
        if (user == null) {
            return view;
        }
        view.setUserId(user.getId());
        view.setUsername(user.getUsername());
        String displayName = user.getDisplayName();
        if (displayName == null || displayName.isBlank()) {
            displayName = user.getUsername();
        }
        view.setDisplayName(displayName);
        UserProfile profile = profiles.get(user.getId());
        if (profile != null) {
            view.setAvatarUrl(avatarService.url(user.getId(), profile.getAvatarUrl()));
        }
        view.setReadAt(readAt);
        return view;
    }

    private String operatorName(AuthPrincipal operator) {
        if (operator == null) {
            return null;
        }
        if (operator.displayName() != null && !operator.displayName().isBlank()) {
            return operator.displayName();
        }
        return operator.username();
    }

    private record Normalized(String title, String content, boolean enabled, String mode,
                              LocalDateTime scheduledAt) {
    }

    private record Sender(String id, String name) {
    }

    private record TargetRecipients(String type, List<String> ids) {
    }
}
