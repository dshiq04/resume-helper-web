package com.jobtrack.system.service;

import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
import com.jobtrack.system.config.MonitorProperties;
import com.jobtrack.system.config.RedisSettings;
import com.jobtrack.system.security.SessionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.io.File;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryUsage;
import java.lang.management.OperatingSystemMXBean;
import java.lang.management.RuntimeMXBean;
import java.lang.management.ThreadMXBean;
import java.nio.file.FileStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 监控看板数据聚合与独立登录令牌。
 *
 * <p>不使用 Spring Boot Admin Server（需要额外进程），而是复用 Actuator 的健康端点，
 * 并在应用内提供轻量看板：JVM、系统、数据库连接池、Redis、在线会话。
 * 所有接口仅在 {@code monitor.enabled=true} 时可用，账号密码来自配置文件。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "monitor", name = "enabled", havingValue = "true")
public class MonitorService {

    private static final String TOKEN_PREFIX = "monitor:";

    private final MonitorProperties monitorProperties;
    private final DataSource dataSource;
    private final SessionService sessionService;
    private final RedisSettings redisSettings;
    private final ObjectProvider<RedissonClient> redissonProvider;

    /** 监控登录令牌；只保存在本实例，重启后自动失效。 */
    private final Map<String, Instant> tokens = new ConcurrentHashMap<>();

    public String login(String username, String password) {
        if (username == null || password == null
                || !username.trim().equals(monitorProperties.getUsername())
                || !password.equals(monitorProperties.getPassword())) {
            throw BusinessException.unauthorized(ErrorCodes.UNAUTHORIZED, "监控账号或密码错误");
        }
        prune();
        String token = TOKEN_PREFIX + UUID.randomUUID().toString().replace("-", "");
        tokens.put(token, Instant.now().plus(monitorProperties.getTokenTtl()));
        return token;
    }

    public void logout(String token) {
        if (token != null) {
            tokens.remove(token);
        }
    }

    public void requireToken(String token) {
        prune();
        Instant expiresAt = token == null ? null : tokens.get(token);
        if (expiresAt == null || expiresAt.isBefore(Instant.now())) {
            throw BusinessException.unauthorized(ErrorCodes.UNAUTHORIZED,
                    "监控登录已失效，请重新登录");
        }
    }

    public Map<String, Object> overview() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("generatedAt", Instant.now().toString());
        result.put("application", application());
        result.put("system", system());
        result.put("jvm", jvm());
        result.put("database", database());
        result.put("redis", redis());
        result.put("sessions", sessions());
        result.put("storage", storage());
        return result;
    }

    private Map<String, Object> application() {
        RuntimeMXBean runtime = ManagementFactory.getRuntimeMXBean();
        Map<String, Object> app = new LinkedHashMap<>();
        app.put("name", "履途 ResumeTrail");
        app.put("startTime", Instant.ofEpochMilli(runtime.getStartTime()).toString());
        app.put("uptimeSeconds", runtime.getUptime() / 1000);
        app.put("javaVersion", System.getProperty("java.version"));
        app.put("pid", runtime.getPid());
        app.put("arguments", runtime.getInputArguments());
        return app;
    }

    private Map<String, Object> system() {
        OperatingSystemMXBean os = ManagementFactory.getOperatingSystemMXBean();
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("os", os.getName());
        info.put("arch", os.getArch());
        info.put("version", os.getVersion());
        info.put("processors", os.getAvailableProcessors());
        info.put("loadAverage", round(os.getSystemLoadAverage()));
        if (os instanceof com.sun.management.OperatingSystemMXBean extended) {
            info.put("cpuUsage", round(extended.getCpuLoad() * 100));
            info.put("processCpuUsage", round(extended.getProcessCpuLoad() * 100));
            info.put("memoryTotal", extended.getTotalMemorySize());
            info.put("memoryFree", extended.getFreeMemorySize());
            info.put("memoryUsed", extended.getTotalMemorySize() - extended.getFreeMemorySize());
        }
        return info;
    }

    private Map<String, Object> jvm() {
        MemoryMXBean memory = ManagementFactory.getMemoryMXBean();
        MemoryUsage heap = memory.getHeapMemoryUsage();
        MemoryUsage nonHeap = memory.getNonHeapMemoryUsage();
        ThreadMXBean threads = ManagementFactory.getThreadMXBean();
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("heapUsed", heap.getUsed());
        info.put("heapCommitted", heap.getCommitted());
        info.put("heapMax", heap.getMax());
        info.put("nonHeapUsed", nonHeap.getUsed());
        info.put("threadCount", threads.getThreadCount());
        info.put("peakThreadCount", threads.getPeakThreadCount());
        info.put("daemonThreadCount", threads.getDaemonThreadCount());
        return info;
    }

    private Map<String, Object> database() {
        Map<String, Object> info = new LinkedHashMap<>();
        long started = System.nanoTime();
        boolean connected = false;
        String message = null;
        try (Connection connection = dataSource.getConnection()) {
            connected = connection.isValid(2);
            message = "连接成功";
        } catch (Exception exception) {
            message = exception.getMessage();
        }
        info.put("connected", connected);
        info.put("message", message);
        info.put("latencyMs", (System.nanoTime() - started) / 1_000_000);
        try {
            if (dataSource instanceof com.zaxxer.hikari.HikariDataSource hikari) {
                info.put("poolName", hikari.getPoolName());
                info.put("active", hikari.getHikariPoolMXBean() == null
                        ? null : hikari.getHikariPoolMXBean().getActiveConnections());
                info.put("idle", hikari.getHikariPoolMXBean() == null
                        ? null : hikari.getHikariPoolMXBean().getIdleConnections());
                info.put("total", hikari.getHikariPoolMXBean() == null
                        ? null : hikari.getHikariPoolMXBean().getTotalConnections());
                info.put("waiting", hikari.getHikariPoolMXBean() == null
                        ? null : hikari.getHikariPoolMXBean().getThreadsAwaitingConnection());
            }
        } catch (Exception exception) {
            log.debug("读取连接池指标失败: {}", exception.getMessage());
        }
        return info;
    }

    private Map<String, Object> redis() {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("enabled", redisSettings.isEnabled());
        info.put("mode", sessionService.mode());
        info.put("degraded", sessionService.degraded());
        info.put("host", redisSettings.getHost() + ":" + redisSettings.getPort());
        if (!redisSettings.isEnabled()) {
            info.put("connected", false);
            return info;
        }
        long started = System.nanoTime();
        try {
            RedissonClient client = redissonProvider.getIfAvailable();
            if (client == null) {
                info.put("connected", false);
                return info;
            }
            client.getBucket(redisSettings.getKeyPrefix() + "monitor:ping")
                    .set("pong", Duration.ofSeconds(10).toMillis(),
                            java.util.concurrent.TimeUnit.MILLISECONDS);
            info.put("connected", true);
        } catch (Exception exception) {
            info.put("connected", false);
            info.put("message", exception.getMessage());
        }
        info.put("latencyMs", (System.nanoTime() - started) / 1_000_000);
        return info;
    }

    private Map<String, Object> sessions() {
        Map<String, Object> info = new LinkedHashMap<>();
        try {
            info.put("online", sessionService.listSessions().size());
        } catch (Exception exception) {
            info.put("online", null);
        }
        info.put("mode", sessionService.mode());
        return info;
    }

    private Map<String, Object> storage() {
        Map<String, Object> info = new LinkedHashMap<>();
        try {
            Path path = Paths.get(".").toAbsolutePath().normalize();
            FileStore store = Files.getFileStore(path);
            long total = store.getTotalSpace();
            long free = store.getUsableSpace();
            info.put("path", path.toString());
            info.put("total", total);
            info.put("free", free);
            info.put("used", total - free);
            info.put("usablePercent", total <= 0 ? 0 : round((total - free) * 100.0 / total));
        } catch (Exception exception) {
            info.put("path", new File(".").getAbsolutePath());
        }
        return info;
    }

    private void prune() {
        Instant now = Instant.now();
        tokens.entrySet().removeIf(entry -> entry.getValue().isBefore(now));
    }

    private Double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
