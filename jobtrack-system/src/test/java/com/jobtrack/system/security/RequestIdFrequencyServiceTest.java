package com.jobtrack.system.security;

import com.jobtrack.system.config.RedisSettings;
import org.junit.jupiter.api.Test;
import org.redisson.api.RAtomicLong;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 读/删请求标识频次统计单测：
 * 使用 Redisson 原子自增，首次写入设置 10 分钟有效期，第 5 次起触发限流。
 */
class RequestIdFrequencyServiceTest {

    @Test
    @SuppressWarnings("unchecked")
    void incrementsWithRedissonAndSetsTenMinuteTtlOnce() {
        RedisSettings settings = mock(RedisSettings.class);
        when(settings.isEnabled()).thenReturn(true);
        when(settings.getKeyPrefix()).thenReturn("test:");

        RedissonClient client = mock(RedissonClient.class);
        RAtomicLong counter = mock(RAtomicLong.class);
        when(client.getAtomicLong("test:req:freq:req-1")).thenReturn(counter);
        when(counter.incrementAndGet()).thenReturn(1L, 2L, 5L);

        ObjectProvider<RedissonClient> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(client);

        RequestIdFrequencyService service = new RequestIdFrequencyService(settings, provider);

        assertThat(service.increment("req-1")).isEqualTo(1L);
        assertThat(service.increment("req-1")).isEqualTo(2L);
        assertThat(service.increment("req-1")).isEqualTo(RequestIdFrequencyService.MAX_REQUESTS);

        // 只在首次自增时设置 10 分钟过期时间。
        verify(counter, times(1)).expire(Duration.ofMinutes(10));
        assertThat(RequestIdFrequencyService.MAX_REQUESTS).isEqualTo(5L);
    }

    @Test
    @SuppressWarnings("unchecked")
    void fallsBackToLocalCounterWhenRedisDisabled() {
        RedisSettings settings = mock(RedisSettings.class);
        when(settings.isEnabled()).thenReturn(false);
        ObjectProvider<RedissonClient> provider = mock(ObjectProvider.class);

        RequestIdFrequencyService service = new RequestIdFrequencyService(settings, provider);

        assertThat(service.increment("req-local")).isEqualTo(1L);
        assertThat(service.increment("req-local")).isEqualTo(2L);
        assertThat(service.increment("req-local")).isEqualTo(3L);
        assertThat(service.increment("req-local")).isEqualTo(4L);
        assertThat(service.increment("req-local")).isEqualTo(5L);
        verify(provider, never()).getIfAvailable();
    }
}
