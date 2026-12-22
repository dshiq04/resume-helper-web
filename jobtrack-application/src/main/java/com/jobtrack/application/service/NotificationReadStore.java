package com.jobtrack.application.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.jobtrack.application.mapper.NotificationReadMapper;
import com.jobtrack.application.pojo.po.NotificationRead;
import com.jobtrack.system.config.RedisSettings;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RSet;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 通知已读记录存储：日常已读用户 ID 只写入 Redis 集合，不落库；
 * 每月 1 日由定时任务把 Redis 集合中的用户 ID 落库到 notification_read 并删除 Redis 集合。
 *
 * <p>读取时返回 Redis 集合与 MySQL 记录的并集；Redis 集合不存在时 Redis 已读数为 0。
 * Redis 不可用时已读写入退化为直接落库，保证不丢数据。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationReadStore {

    private static final String READ_SET_PREFIX = "notification:read:set:";
    private static final String PENDING_INDEX_KEY = "notification:read:index";
    private static final String FLUSH_LOCK_KEY = "notification:read:flush:lock";
    private static final String NOTIFICATION_LOCK_PREFIX = "notification:read:lock:";

    private final NotificationReadMapper readMapper;
    private final RedisSettings redisSettings;
    private final ObjectProvider<RedissonClient> redissonProvider;

    /** 单条通知的已读记录：MySQL + Redis 并集，Redis 中独有的记录 readAt 为空。 */
    public List<NotificationRead> listByNotification(String notificationId) {
        if (notificationId == null) {
            return List.of();
        }
        return listByNotifications(List.of(notificationId))
                .getOrDefault(notificationId, List.of());
    }

    /** 批量查询通知已读记录：MySQL + Redis 并集。 */
    public Map<String, List<NotificationRead>> listByNotifications(List<String> notificationIds) {
        if (notificationIds == null || notificationIds.isEmpty()) {
            return Map.of();
        }
        Map<String, Map<String, NotificationRead>> merged = new LinkedHashMap<>();
        List<NotificationRead> dbRows = readMapper.selectList(
                Wrappers.<NotificationRead>lambdaQuery()
                        .in(NotificationRead::getNotificationId, notificationIds));
        for (NotificationRead row : dbRows) {
            merged.computeIfAbsent(row.getNotificationId(), key -> new LinkedHashMap<>())
                    .putIfAbsent(row.getUserId(), row);
        }
        RedissonClient client = redisClient();
        if (client != null) {
            for (String notificationId : notificationIds) {
                Set<String> redisUserIds = redisMembers(client, notificationId);
                if (redisUserIds.isEmpty()) {
                    continue;
                }
                Map<String, NotificationRead> map = merged.computeIfAbsent(
                        notificationId, key -> new LinkedHashMap<>());
                for (String userId : redisUserIds) {
                    if (userId != null && !map.containsKey(userId)) {
                        NotificationRead synthetic = new NotificationRead();
                        synthetic.setNotificationId(notificationId);
                        synthetic.setUserId(userId);
                        synthetic.setReadAt(null);
                        map.put(userId, synthetic);
                    }
                }
            }
        }
        Map<String, List<NotificationRead>> result = new LinkedHashMap<>();
        merged.forEach((notificationId, map) ->
                result.put(notificationId, new ArrayList<>(map.values())));
        return result;
    }

    /** 查询某用户已读的通知 ID 集合：MySQL + Redis 并集。 */
    public Set<String> readNotificationIds(String userId, List<String> candidateIds) {
        Set<String> result = new HashSet<>();
        if (userId == null || userId.isBlank() || candidateIds == null || candidateIds.isEmpty()) {
            return result;
        }
        List<NotificationRead> rows = readMapper.selectList(
                Wrappers.<NotificationRead>lambdaQuery()
                        .eq(NotificationRead::getUserId, userId)
                        .in(NotificationRead::getNotificationId, candidateIds));
        for (NotificationRead row : rows) {
            if (row.getNotificationId() != null) {
                result.add(row.getNotificationId());
            }
        }
        RedissonClient client = redisClient();
        if (client != null) {
            for (String notificationId : candidateIds) {
                if (result.contains(notificationId)) {
                    continue;
                }
                try {
                    if (redisSet(client, readSetKey(notificationId)).contains(userId)) {
                        result.add(notificationId);
                    }
                } catch (Exception exception) {
                    log.warn("读取 Redis 通知已读集合失败: notificationId={}, {}",
                            notificationId, exception.getMessage());
                }
            }
        }
        return result;
    }

    /** 查询单个用户对某通知的已读记录：MySQL + Redis 并集。 */
    public NotificationRead findRead(String notificationId, String userId) {
        if (notificationId == null || userId == null) {
            return null;
        }
        NotificationRead row = readMapper.selectOne(Wrappers.<NotificationRead>lambdaQuery()
                .eq(NotificationRead::getNotificationId, notificationId)
                .eq(NotificationRead::getUserId, userId)
                .last("LIMIT 1"));
        if (row != null) {
            return row;
        }
        RedissonClient client = redisClient();
        if (client == null) {
            return null;
        }
        try {
            if (redisSet(client, readSetKey(notificationId)).contains(userId)) {
                NotificationRead synthetic = new NotificationRead();
                synthetic.setNotificationId(notificationId);
                synthetic.setUserId(userId);
                return synthetic;
            }
        } catch (Exception exception) {
            log.warn("读取 Redis 通知已读集合失败: notificationId={}, {}",
                    notificationId, exception.getMessage());
        }
        return null;
    }

    /**
     * 记录已读：优先写入 Redis 集合，不落 MySQL；仅 Redis 不可用时退化为直接落库。
     */
    public NotificationRead markRead(String notificationId, String userId) {
        NotificationRead existing = findRead(notificationId, userId);
        if (existing != null) {
            return existing;
        }
        LocalDateTime now = LocalDateTime.now();
        RedissonClient client = redisClient();
        if (client != null && addToRedis(client, notificationId, userId)) {
            NotificationRead synthetic = new NotificationRead();
            synthetic.setNotificationId(notificationId);
            synthetic.setUserId(userId);
            synthetic.setReadAt(now);
            return synthetic;
        }
        NotificationRead created = new NotificationRead();
        created.setNotificationId(notificationId);
        created.setUserId(userId);
        created.setReadAt(now);
        try {
            readMapper.insert(created);
        } catch (DuplicateKeyException exception) {
            NotificationRead another = readMapper.selectOne(Wrappers.<NotificationRead>lambdaQuery()
                    .eq(NotificationRead::getNotificationId, notificationId)
                    .eq(NotificationRead::getUserId, userId)
                    .last("LIMIT 1"));
            if (another != null) {
                created = another;
            }
        }
        return created;
    }

    /** 清空某通知的全部已读记录（MySQL 与 Redis 集合），通知修改或删除时调用。 */
    public void clear(String notificationId) {
        if (notificationId == null) {
            return;
        }
        readMapper.delete(Wrappers.<NotificationRead>lambdaQuery()
                .eq(NotificationRead::getNotificationId, notificationId));
        RedissonClient client = redisClient();
        if (client != null) {
            try {
                redisSet(client, readSetKey(notificationId)).delete();
                redisSet(client, pendingIndexKey()).remove(notificationId);
            } catch (Exception exception) {
                log.warn("清理 Redis 通知已读集合失败: notificationId={}, {}",
                        notificationId, exception.getMessage());
            }
        }
    }

    /**
     * 每月 1 日定时任务：把 Redis 中所有待落库的已读用户 ID 写入 MySQL，
     * 落库成功后删除对应 Redis 集合与待处理索引。
     */
    public void flushToDatabase() {
        RedissonClient client = redisClient();
        if (client == null) {
            log.info("通知已读月度落库跳过：Redis 未启用或不可用");
            return;
        }
        RLock flushLock = client.getLock(lockKey(FLUSH_LOCK_KEY));
        boolean locked = false;
        try {
            locked = flushLock.tryLock();
            if (!locked) {
                log.info("通知已读月度落库已被其他实例执行，本实例跳过");
                return;
            }
            RSet<String> index = redisSet(client, pendingIndexKey());
            Set<String> notificationIds = new HashSet<>(index.readAll());
            int flushed = 0;
            for (String notificationId : notificationIds) {
                if (notificationId == null || notificationId.isBlank()) {
                    index.remove(notificationId);
                    continue;
                }
                flushed += flushOne(client, notificationId);
            }
            log.info("通知已读月度落库完成: notifications={}, records={}",
                    notificationIds.size(), flushed);
        } catch (Exception exception) {
            log.warn("通知已读月度落库失败: {}", exception.getMessage());
        } finally {
            if (locked && flushLock.isHeldByCurrentThread()) {
                try {
                    flushLock.unlock();
                } catch (Exception exception) {
                    log.warn("释放通知已读月度落库锁失败: {}", exception.getMessage());
                }
            }
        }
    }

    private int flushOne(RedissonClient client, String notificationId) {
        RLock lock = client.getLock(lockKey(NOTIFICATION_LOCK_PREFIX + notificationId));
        boolean locked = false;
        try {
            locked = lock.tryLock(5, TimeUnit.SECONDS);
            if (!locked) {
                log.warn("通知已读落库跳过（正在写入）: notificationId={}", notificationId);
                return 0;
            }
            RSet<String> set = redisSet(client, readSetKey(notificationId));
            Set<String> userIds = new HashSet<>(set.readAll());
            RSet<String> index = redisSet(client, pendingIndexKey());
            if (userIds.isEmpty()) {
                index.remove(notificationId);
                return 0;
            }
            Set<String> existingUsers = readMapper.selectList(
                    Wrappers.<NotificationRead>lambdaQuery()
                            .eq(NotificationRead::getNotificationId, notificationId))
                    .stream().map(NotificationRead::getUserId)
                    .filter(id -> id != null).collect(Collectors.toSet());
            LocalDateTime flushTime = LocalDateTime.now();
            int inserted = 0;
            for (String userId : userIds) {
                if (userId == null || userId.isBlank() || existingUsers.contains(userId)) {
                    continue;
                }
                NotificationRead row = new NotificationRead();
                row.setNotificationId(notificationId);
                row.setUserId(userId);
                row.setReadAt(flushTime);
                try {
                    readMapper.insert(row);
                    inserted++;
                    existingUsers.add(userId);
                } catch (DuplicateKeyException exception) {
                    existingUsers.add(userId);
                }
            }
            // 全部用户 ID 处理完成后删除 Redis 集合与待处理索引。
            set.delete();
            index.remove(notificationId);
            return inserted;
        } catch (Exception exception) {
            log.warn("通知已读落库失败，保留 Redis 集合等待下次重试: notificationId={}, {}",
                    notificationId, exception.getMessage());
            return 0;
        } finally {
            if (locked && lock.isHeldByCurrentThread()) {
                try {
                    lock.unlock();
                } catch (Exception exception) {
                    log.warn("释放通知已读落库锁失败: notificationId={}, {}",
                            notificationId, exception.getMessage());
                }
            }
        }
    }

    private boolean addToRedis(RedissonClient client, String notificationId, String userId) {
        RLock lock = client.getLock(lockKey(NOTIFICATION_LOCK_PREFIX + notificationId));
        boolean locked = false;
        try {
            locked = lock.tryLock(3, TimeUnit.SECONDS);
            if (!locked) {
                log.warn("通知已读写入跳过：未获取到锁，回退 MySQL: notificationId={}",
                        notificationId);
                return false;
            }
            redisSet(client, readSetKey(notificationId)).add(userId);
            redisSet(client, pendingIndexKey()).add(notificationId);
            return true;
        } catch (Exception exception) {
            log.warn("写入 Redis 通知已读集合失败，回退 MySQL: notificationId={}, {}",
                    notificationId, exception.getMessage());
            return false;
        } finally {
            if (locked && lock.isHeldByCurrentThread()) {
                try {
                    lock.unlock();
                } catch (Exception exception) {
                    log.warn("释放通知已读锁失败: notificationId={}, {}", notificationId,
                            exception.getMessage());
                }
            }
        }
    }

    private Set<String> redisMembers(RedissonClient client, String notificationId) {
        try {
            RSet<String> set = redisSet(client, readSetKey(notificationId));
            return new HashSet<>(set.readAll());
        } catch (Exception exception) {
            log.warn("读取 Redis 通知已读集合失败: notificationId={}, {}",
                    notificationId, exception.getMessage());
            return Set.of();
        }
    }

    private RSet<String> redisSet(RedissonClient client, String key) {
        return client.getSet(key, StringCodec.INSTANCE);
    }

    private RedissonClient redisClient() {
        if (!redisSettings.isEnabled()) {
            return null;
        }
        try {
            return redissonProvider.getIfAvailable();
        } catch (Exception exception) {
            log.warn("Redisson 不可用: {}", exception.getMessage());
            return null;
        }
    }

    private String readSetKey(String notificationId) {
        return keyPrefix() + READ_SET_PREFIX + notificationId;
    }

    private String pendingIndexKey() {
        return keyPrefix() + PENDING_INDEX_KEY;
    }

    private String lockKey(String key) {
        return keyPrefix() + key;
    }

    private String keyPrefix() {
        String prefix = redisSettings.getKeyPrefix();
        return prefix == null || prefix.isBlank() ? "" : prefix;
    }
}
