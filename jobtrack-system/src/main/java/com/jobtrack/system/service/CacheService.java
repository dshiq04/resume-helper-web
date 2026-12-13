package com.jobtrack.system.service;

import java.time.Duration;
import java.util.function.Supplier;

/**
 * 共享配置缓存。
 */
public interface CacheService {

    String getString(String key);

    void putString(String key, String value, Duration ttl);

    /**
     * 仅当键不存在（或已过期）时写入，返回是否写入成功。
     * 用于一次性凭证（如已使用的 TOTP 时间步）的原子消费，防止并发重复使用。
     */
    boolean putIfAbsent(String key, String value, Duration ttl);

    void evict(String key);

    <T> T get(String key, Class<T> type, Duration ttl, Supplier<T> loader);

    String mode();

    long epoch();

    void bumpEpoch();
}
