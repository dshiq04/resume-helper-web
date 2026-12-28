package com.jobtrack.system.service.impl;

import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
import com.jobtrack.system.config.RedisSettings;
import com.jobtrack.system.pojo.vo.MaintenanceStatusVO;
import com.jobtrack.system.service.MaintenanceService;
import com.jobtrack.system.service.PermissionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 维护状态存储。
 *
 * <p>使用 Redis Hash {@code {prefix}maintenance:state} 保存计划开始时间、结束时间、
 * 原因与操作人；Hash 的 TTL 设为结束时间，因此维护会在结束时间自动失效。
 * 开始时间未到时状态为“已排期”，到达开始时间后由调用方执行强制失效动作。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MaintenanceServiceImpl implements MaintenanceService {

    private static final String STATE_KEY = "maintenance:state";
    private static final DateTimeFormatter DISPLAY_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    /** 维护状态检查非常频繁（每次登录 / 令牌校验），短缓存减少 Redis 往返。 */
    private static final long STATUS_CACHE_MS = 1000;

    private final RedisSettings redisSettings;
    private final StringRedisTemplate redisTemplate;

    private volatile Map<String, String> localState = Map.of();
    private volatile MaintenanceStatusVO cachedStatus = MaintenanceStatusVO.inactive();
    private volatile long cachedAt;
    private volatile long lastRedisWarnAt;
    /** 维护状态只写入本机（Redis 关闭或写入失败），Redis 恢复后需要补写。 */
    private volatile boolean localOnly;

    public MaintenanceStatusVO status() {
        long nowMs = System.currentTimeMillis();
        MaintenanceStatusVO snapshot = cachedStatus;
        if (nowMs - cachedAt < STATUS_CACHE_MS && stillValid(snapshot)) {
            return snapshot;
        }
        MaintenanceStatusVO fresh = readStatus();
        cachedStatus = fresh;
        cachedAt = nowMs;
        return fresh;
    }

    public boolean isActive() {
        return status().isActive();
    }

    public String currentToken() {
        Map<String, String> state = readRedisState();
        if (state == null) {
            state = localState;
        }
        if (state == null || state.isEmpty()) {
            return null;
        }
        String token = state.get("token");
        return token == null || token.isBlank() ? null : token;
    }

    public String message() {
        MaintenanceStatusVO state = status();
        if (!state.isActive()) {
            return "";
        }
        String endAt = state.getEndAt() == null ? "-" : state.getEndAt().format(DISPLAY_FORMAT);
        String reason = state.getReason() == null || state.getReason().isBlank()
                ? "未填写" : state.getReason();
        return "系统维护中，预计 " + endAt + " 恢复。原因：" + reason;
    }

    public MaintenanceStatusVO start(String reason, LocalDateTime startAt, LocalDateTime endAt,
                                     String operatorId, String operatorName, String token) {
        LocalDateTime now = LocalDateTime.now();
        if (startAt == null || startAt.isBefore(now)) {
            startAt = now;
        }
        if (endAt == null || !endAt.isAfter(startAt) || !endAt.isAfter(now)) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_TIME,
                    "维护结束时间必须晚于开始时间");
        }
        boolean active = !startAt.isAfter(now);
        Map<String, String> state = new LinkedHashMap<>();
        state.put("active", active ? "1" : "0");
        state.put("startAt", startAt.toString());
        state.put("endAt", endAt.toString());
        state.put("actualStartAt", active ? now.toString() : "");
        state.put("reason", reason == null ? "" : reason.trim());
        state.put("operatorId", operatorId == null ? "" : operatorId);
        state.put("operatorName", operatorName == null ? "" : operatorName);
        state.put("token", token == null ? "" : token);
        localState = Map.copyOf(state);
        MaintenanceStatusVO view = toStatus(state, now);
        cachedStatus = view;
        cachedAt = System.currentTimeMillis();

        if (useRedis()) {
            String key = redisKey();
            try {
                redisTemplate.opsForHash().putAll(key, state);
                Duration ttl = Duration.between(now, endAt);
                Boolean expired = redisTemplate.expire(key, ttl.isNegative() || ttl.isZero()
                        ? Duration.ofSeconds(1) : ttl);
                if (!Boolean.TRUE.equals(expired)) {
                    throw new IllegalStateException("维护状态 TTL 设置失败");
                }
                localOnly = false;
            } catch (Exception exception) {
                // 避免写入成功但没有 TTL 的 Hash 永久残留，导致维护无法自动结束。
                try {
                    redisTemplate.delete(key);
                } catch (Exception ignored) {
                    // Redis 已不可用，清理失败时由本机状态兜底。
                }
                localOnly = true;
                log.warn("维护状态写入 Redis 失败，本次使用进程内状态: {}", exception.getMessage());
            }
        } else {
            localOnly = true;
        }
        return view;
    }

    public MaintenanceStatusVO restore(String reason, LocalDateTime startAt, LocalDateTime endAt,
                                       LocalDateTime actualStartAt, String operatorId,
                                       String operatorName, String token) {
        LocalDateTime now = LocalDateTime.now();
        if (endAt == null || !endAt.isAfter(now)) {
            clearLocal();
            if (useRedis()) {
                try {
                    redisTemplate.delete(redisKey());
                } catch (Exception exception) {
                    log.warn("清理已到期维护状态失败: {}", exception.getMessage());
                }
            }
            return MaintenanceStatusVO.inactive();
        }
        if (startAt == null || !startAt.isBefore(endAt)) {
            startAt = now;
        }
        boolean active = !startAt.isAfter(now);
        LocalDateTime actual = active
                ? (actualStartAt == null || actualStartAt.isAfter(now) ? now : actualStartAt)
                : null;
        Map<String, String> state = new LinkedHashMap<>();
        state.put("active", active ? "1" : "0");
        state.put("startAt", startAt.toString());
        state.put("endAt", endAt.toString());
        state.put("actualStartAt", actual == null ? "" : actual.toString());
        state.put("reason", reason == null ? "" : reason.trim());
        state.put("operatorId", operatorId == null ? "" : operatorId);
        state.put("operatorName", operatorName == null ? "" : operatorName);
        state.put("token", token == null ? "" : token);
        localState = Map.copyOf(state);
        MaintenanceStatusVO view = toStatus(state, now);
        cachedStatus = view;
        cachedAt = System.currentTimeMillis();

        if (useRedis()) {
            String key = redisKey();
            try {
                redisTemplate.opsForHash().putAll(key, state);
                Duration ttl = Duration.between(now, endAt);
                Boolean expired = redisTemplate.expire(key, ttl.isNegative() || ttl.isZero()
                        ? Duration.ofSeconds(1) : ttl);
                if (!Boolean.TRUE.equals(expired)) {
                    throw new IllegalStateException("维护状态 TTL 设置失败");
                }
                localOnly = false;
            } catch (Exception exception) {
                try {
                    redisTemplate.delete(key);
                } catch (Exception ignored) {
                    // Redis 不可用时由进程内状态与定时恢复兜底。
                }
                localOnly = true;
                log.warn("恢复维护状态到 Redis 失败，本次使用进程内状态: {}", exception.getMessage());
            }
        } else {
            localOnly = true;
        }
        return view;
    }

    public MaintenanceStatusVO update(String reason, LocalDateTime startAt, LocalDateTime endAt) {
        LocalDateTime now = LocalDateTime.now();
        if (startAt == null) {
            startAt = now;
        }
        if (endAt == null || !endAt.isAfter(startAt) || !endAt.isAfter(now)) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_TIME,
                    "维护结束时间必须晚于开始时间");
        }
        Map<String, String> state = readRedisState();
        if (state == null) {
            state = localState;
        } else if (state.isEmpty() && localOnly && localStillValid()) {
            state = localState;
        } else if (state.isEmpty()) {
            throw BusinessException.notFound(ErrorCodes.MAINTENANCE_NOT_FOUND, "当前没有维护计划");
        }
        if (state == null || state.isEmpty()) {
            throw BusinessException.notFound(ErrorCodes.MAINTENANCE_NOT_FOUND, "当前没有维护计划");
        }

        Map<String, String> updated = new LinkedHashMap<>(state);
        boolean active = !startAt.isAfter(now);
        updated.put("active", active ? "1" : "0");
        updated.put("startAt", startAt.toString());
        updated.put("endAt", endAt.toString());
        updated.put("reason", reason == null ? "" : reason.trim());
        if (active) {
            String actualStartAt = updated.get("actualStartAt");
            if (actualStartAt == null || actualStartAt.isBlank()) {
                updated.put("actualStartAt", now.toString());
            }
        } else {
            updated.put("actualStartAt", "");
        }
        localState = Map.copyOf(updated);
        MaintenanceStatusVO view = toStatus(updated, now);
        cachedStatus = view;
        cachedAt = System.currentTimeMillis();

        if (useRedis()) {
            String key = redisKey();
            try {
                redisTemplate.opsForHash().putAll(key, updated);
                Duration ttl = Duration.between(now, endAt);
                Boolean expired = redisTemplate.expire(key, ttl.isNegative() || ttl.isZero()
                        ? Duration.ofSeconds(1) : ttl);
                if (!Boolean.TRUE.equals(expired)) {
                    throw new IllegalStateException("维护状态 TTL 设置失败");
                }
                localOnly = false;
            } catch (Exception exception) {
                // 避免保留旧 TTL 或没有 TTL 的 Hash 导致维护提前/无法结束。
                try {
                    redisTemplate.delete(key);
                } catch (Exception ignored) {
                    // Redis 已不可用，清理失败时由本机状态兜底。
                }
                localOnly = true;
                log.warn("修改 Redis 维护状态失败，本次使用进程内状态: {}", exception.getMessage());
            }
        } else {
            localOnly = true;
        }
        return view;
    }

    public MaintenanceStatusVO stop() {
        localState = Map.of();
        localOnly = false;
        cachedStatus = MaintenanceStatusVO.inactive();
        cachedAt = System.currentTimeMillis();
        if (useRedis()) {
            try {
                redisTemplate.delete(redisKey());
            } catch (Exception exception) {
                log.warn("删除 Redis 维护状态失败: {}", exception.getMessage());
            }
        }
        return MaintenanceStatusVO.inactive();
    }

    public boolean activateIfCurrent(String token) {
        LocalDateTime now = LocalDateTime.now();
        Map<String, String> state = readRedisState();
        if (state == null) {
            state = localState;
        }
        if (state == null || state.isEmpty()) {
            clearLocal();
            return false;
        }
        String current = state.get("token");
        if (current != null && !current.isBlank() && token != null
                && !current.equals(token)) {
            return false;
        }
        LocalDateTime startAt = parse(state.get("startAt"));
        if (startAt != null && startAt.isAfter(now)) {
            return false;
        }
        Map<String, String> updated = new LinkedHashMap<>(state);
        updated.put("active", "1");
        if (updated.get("actualStartAt") == null || updated.get("actualStartAt").isBlank()) {
            updated.put("actualStartAt", now.toString());
        }
        localState = Map.copyOf(updated);
        cachedStatus = toStatus(updated, now);
        cachedAt = System.currentTimeMillis();
        if (useRedis()) {
            try {
                String key = redisKey();
                redisTemplate.opsForHash().putAll(key, updated);
                LocalDateTime endAt = parse(updated.get("endAt"));
                if (endAt != null && endAt.isAfter(now)) {
                    redisTemplate.expire(key, Duration.between(now, endAt));
                }
                localOnly = false;
            } catch (Exception exception) {
                localOnly = true;
                log.warn("更新 Redis 维护开始状态失败，本次使用进程内状态: {}",
                        exception.getMessage());
            }
        } else {
            localOnly = true;
        }
        return true;
    }

    public boolean finishIfCurrent(String token) {
        LocalDateTime now = LocalDateTime.now();
        Map<String, String> state = readRedisState();
        if (state == null) {
            // Redis 不可用时以本机状态为准；本机没有状态则认为维护已结束。
            state = localState;
        }
        if (state == null || state.isEmpty()) {
            clearLocal();
            return true;
        }
        String current = state.get("token");
        if (current != null && !current.isBlank() && token != null
                && !current.equals(token)) {
            // 旧的延迟消息不能结束新的维护。
            return false;
        }
        LocalDateTime endAt = parse(state.get("endAt"));
        if (endAt != null && endAt.isAfter(now)) {
            // 结束消息提前到达，等待真正的结束时间或由定时任务兜底。
            return false;
        }
        if (useRedis()) {
            try {
                redisTemplate.delete(redisKey());
            } catch (Exception exception) {
                log.warn("删除 Redis 维护状态失败: {}", exception.getMessage());
                return false;
            }
        }
        clearLocal();
        log.info("系统维护已到期结束");
        return true;
    }

    public boolean isExempt(List<String> permissions) {
        return PermissionService.maintenanceExempt(permissions);
    }

    public void requireAvailable() {
        if (isActive()) {
            throw BusinessException.unavailable(ErrorCodes.MAINTENANCE, message());
        }
    }

    private boolean stillValid(MaintenanceStatusVO snapshot) {
        LocalDateTime now = LocalDateTime.now();
        if (snapshot == null) {
            return false;
        }
        if (snapshot.getEndAt() != null && !snapshot.getEndAt().isAfter(now)) {
            return false;
        }
        if (snapshot.isScheduled() && snapshot.getStartAt() != null
                && !snapshot.getStartAt().isAfter(now)) {
            return false;
        }
        return true;
    }

    private MaintenanceStatusVO readStatus() {
        Map<String, String> state = readRedisState();
        if (state == null) {
            state = localState;
        } else if (state.isEmpty() && localOnly && localStillValid()) {
            // 维护状态写入 Redis 失败，恢复后把本机状态补写回 Redis。
            rewriteLocalState();
            state = localState;
        } else {
            localState = state;
            if (!state.isEmpty()) {
                localOnly = false;
            }
        }
        if (state == null || state.isEmpty()) {
            return MaintenanceStatusVO.inactive();
        }
        return toStatus(state, LocalDateTime.now());
    }

    private boolean localStillValid() {
        MaintenanceStatusVO local = toStatus(localState, LocalDateTime.now());
        return local.isActive() || local.isScheduled();
    }

    private void rewriteLocalState() {
        if (!useRedis() || localState.isEmpty()) {
            return;
        }
        LocalDateTime endAt = parse(localState.get("endAt"));
        if (endAt == null || !endAt.isAfter(LocalDateTime.now())) {
            return;
        }
        try {
            String key = redisKey();
            redisTemplate.opsForHash().putAll(key, localState);
            redisTemplate.expire(key, Duration.between(LocalDateTime.now(), endAt));
            localOnly = false;
            log.info("维护状态已补写回 Redis");
        } catch (Exception exception) {
            log.warn("补写维护状态到 Redis 失败: {}", exception.getMessage());
        }
    }

    private MaintenanceStatusVO toStatus(Map<String, String> state, LocalDateTime now) {
        if (state == null || state.isEmpty()) {
            return MaintenanceStatusVO.inactive();
        }
        LocalDateTime startAt = parse(state.get("startAt"));
        LocalDateTime endAt = parse(state.get("endAt"));
        if (endAt == null || !endAt.isAfter(now)) {
            return MaintenanceStatusVO.inactive();
        }
        boolean scheduled = startAt != null && startAt.isAfter(now);
        MaintenanceStatusVO view = new MaintenanceStatusVO();
        view.setActive(!scheduled);
        view.setScheduled(scheduled);
        view.setStartAt(startAt);
        view.setEndAt(endAt);
        view.setReason(state.get("reason"));
        view.setOperatorId(emptyToNull(state.get("operatorId")));
        view.setOperatorName(emptyToNull(state.get("operatorName")));
        view.setRemainingSeconds(scheduled ? 0 : Math.max(0,
                Duration.between(now, endAt).getSeconds()));
        view.setSecondsUntilStart(scheduled
                ? Math.max(0, Duration.between(now, startAt).getSeconds()) : 0);
        return view;
    }

    /**
     * 读取 Redis Hash；Redis 未启用或访问异常时返回 null（调用方回退本机状态），
     * 正常读取但 Key 不存在时返回空 Map。
     */
    private Map<String, String> readRedisState() {
        if (!useRedis()) {
            return null;
        }
        try {
            Map<Object, Object> raw = redisTemplate.opsForHash().entries(redisKey());
            if (raw == null || raw.isEmpty()) {
                return Map.of();
            }
            Map<String, String> state = new LinkedHashMap<>();
            raw.forEach((key, value) -> state.put(String.valueOf(key), String.valueOf(value)));
            return state;
        } catch (Exception exception) {
            long now = System.currentTimeMillis();
            if (now - lastRedisWarnAt > 30_000) {
                lastRedisWarnAt = now;
                log.warn("读取 Redis 维护状态失败，使用进程内状态兜底: {}", exception.getMessage());
            }
            return null;
        }
    }

    private void clearLocal() {
        localState = Map.of();
        localOnly = false;
        cachedStatus = MaintenanceStatusVO.inactive();
        cachedAt = System.currentTimeMillis();
    }

    private boolean useRedis() {
        return redisSettings.isEnabled() && redisTemplate != null;
    }

    private String redisKey() {
        return redisSettings.getKeyPrefix() + STATE_KEY;
    }

    private LocalDateTime parse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDateTime.parse(value);
        } catch (Exception exception) {
            log.warn("维护状态时间格式不正确: {}", value);
            return null;
        }
    }

    private String emptyToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
