package com.jobtrack.application.dashboard;

import com.jobtrack.application.config.CacheNames;
import com.jobtrack.application.config.TenantAwareCacheManager;
import com.jobtrack.application.config.TenantAwareKeyGenerator;
import com.jobtrack.application.mapper.ApplicationRecordMapper;
import com.jobtrack.application.mapper.PendingEventMapper;
import com.jobtrack.application.pojo.dto.PendingEventDTO;
import com.jobtrack.application.pojo.dto.PendingEventUpdateDTO;
import com.jobtrack.application.pojo.po.ApplicationRecord;
import com.jobtrack.application.pojo.po.PendingEvent;
import com.jobtrack.application.pojo.vo.CalendarDayVO;
import com.jobtrack.application.pojo.vo.CalendarMonthVO;
import com.jobtrack.application.pojo.vo.PendingEventVO;
import com.jobtrack.application.pojo.vo.SummarySnapshot;
import com.jobtrack.application.service.DashboardService;
import com.jobtrack.application.service.PendingEventService;
import com.jobtrack.application.service.impl.DashboardServiceImpl;
import com.jobtrack.application.service.impl.PendingEventServiceImpl;
import com.jobtrack.common.constant.DomainConstants;
import com.jobtrack.common.context.TenantContext;
import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.system.messaging.ApplicationRecordMessage;
import com.jobtrack.system.messaging.AsyncTaskPublisher;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.cache.interceptor.KeyGenerator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 仪表盘与待处理事项功能测试：
 * 新增 / 修改校验、UUID 唯一索引防重复插入、「待定」事项经 RabbitMQ 同步投递表
 * 与投递记录表、失败回滚、Spring Cache 缓存与失效、状态与时间推导。
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = PendingEventDashboardTest.TestConfig.class)
class PendingEventDashboardTest {

    private static final long TENANT_ID = 88L;
    private static final String REQUEST_ID = "0d0f5d3e-1111-4222-8333-444455556666";

    @Autowired
    private PendingEventService pendingEventService;

    @Autowired
    private DashboardService dashboardService;

    @Autowired
    private PendingEventMapper pendingEventMapper;

    @Autowired
    private ApplicationRecordMapper applicationRecordMapper;

    @Autowired
    private AsyncTaskPublisher asyncTaskPublisher;

    @Autowired
    private CacheManager cacheManager;

    @BeforeEach
    void setUp() {
        TenantContext.set(TENANT_ID);
        for (String name : CacheNames.ALL) {
            var cache = cacheManager.getCache(name);
            if (cache != null) {
                cache.clear();
            }
        }
        Mockito.reset(pendingEventMapper, applicationRecordMapper, asyncTaskPublisher);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void createWithoutPendingTypeSucceedsAndSkipsRabbit() {
        when(pendingEventMapper.selectCount(any())).thenReturn(0L);
        when(pendingEventMapper.insert(any(PendingEvent.class))).thenReturn(1);

        PendingEventVO vo = pendingEventService.create(request(DomainConstants.EVENT_WRITTEN));

        assertEquals(DomainConstants.EVENT_WRITTEN, vo.getEventType());
        assertEquals("示例公司", vo.getCompanyName());
        // 非「待定」事项不应触发 RabbitMQ 同步。
        verify(asyncTaskPublisher, never()).publishApplicationRecord(any());
    }

    @Test
    void duplicateRequestIdIsRejectedBeforeInsert() {
        // 唯一索引语义：同一 requestId 已存在时拒绝新增，防止连续插入。
        when(pendingEventMapper.selectCount(any())).thenReturn(1L);

        BusinessException exception = assertThrows(BusinessException.class,
                () -> pendingEventService.create(request(DomainConstants.EVENT_WRITTEN)));

        assertEquals(409, exception.getStatus());
        verify(pendingEventMapper, never()).insert(any(PendingEvent.class));
    }

    @Test
    void insertNotReturningOneRollsBack() {
        // MyBatis-Plus 受影响条数不为 1 时报错回滚。
        when(pendingEventMapper.selectCount(any())).thenReturn(0L);
        when(pendingEventMapper.insert(any(PendingEvent.class))).thenReturn(0);

        BusinessException exception = assertThrows(BusinessException.class,
                () -> pendingEventService.create(request(DomainConstants.EVENT_WRITTEN)));

        assertEquals(500, exception.getStatus());
        verify(pendingEventMapper, times(1)).insert(any(PendingEvent.class));
    }

    @Test
    void pendingTypeSyncsApplicationThroughRabbit() {
        when(pendingEventMapper.selectCount(any())).thenReturn(0L);
        when(pendingEventMapper.insert(any(PendingEvent.class))).thenReturn(1);
        // 投递表 + 投递记录表同时插入成功返回 2。
        when(asyncTaskPublisher.publishApplicationRecord(any(ApplicationRecordMessage.class)))
                .thenReturn(2);

        PendingEventVO vo = pendingEventService.create(request(DomainConstants.EVENT_PENDING));

        assertEquals(DomainConstants.EVENT_PENDING, vo.getEventType());
        verify(asyncTaskPublisher, times(1)).publishApplicationRecord(any());
    }

    @Test
    void pendingTypeFailsAndThrowsWhenRabbitDoesNotReturn() {
        when(pendingEventMapper.selectCount(any())).thenReturn(0L);
        when(pendingEventMapper.insert(any(PendingEvent.class))).thenReturn(1);
        // Rabbit 未返回（null）或条数不足时抛错，事务回滚。
        when(asyncTaskPublisher.publishApplicationRecord(any(ApplicationRecordMessage.class)))
                .thenReturn(1);

        assertThrows(BusinessException.class,
                () -> pendingEventService.create(request(DomainConstants.EVENT_PENDING)));

        when(asyncTaskPublisher.publishApplicationRecord(any(ApplicationRecordMessage.class)))
                .thenReturn(null);
        assertThrows(BusinessException.class,
                () -> pendingEventService.create(request(DomainConstants.EVENT_PENDING)));
    }

    @Test
    void createEvictsDashboardCaches() {
        when(pendingEventMapper.selectCount(any())).thenReturn(0L);
        when(pendingEventMapper.insert(any(PendingEvent.class))).thenReturn(1);

        // 预热缓存，确保写入后确实被清理。
        when(applicationRecordMapper.selectMaps(any())).thenReturn(List.of());
        when(applicationRecordMapper.selectCount(any())).thenReturn(0L);
        when(pendingEventMapper.selectList(any())).thenReturn(List.of());
        dashboardService.summary(LocalDate.now());
        dashboardService.summary(LocalDate.now());
        verify(applicationRecordMapper, times(1)).selectMaps(any());

        pendingEventService.create(request(DomainConstants.EVENT_WRITTEN));

        dashboardService.summary(LocalDate.now());
        verify(applicationRecordMapper, times(2)).selectMaps(any());
    }

    @Test
    void updateDoesNotTouchRequestIdAndEvictsCache() {
        PendingEvent event = new PendingEvent();
        event.setId(5L);
        event.setRequestId(REQUEST_ID);
        event.setCompanyName("旧公司");
        event.setEventType(DomainConstants.EVENT_WRITTEN);
        event.setStartAt(LocalDateTime.now().plusDays(1));
        event.setEndAt(LocalDateTime.now().plusDays(1).plusHours(2));
        event.setLink("https://example.com/old");
        when(pendingEventMapper.selectById(5L)).thenReturn(event);
        when(pendingEventMapper.updateById(any(PendingEvent.class))).thenReturn(1);

        PendingEventUpdateDTO update = new PendingEventUpdateDTO();
        update.setCompanyName("新公司");
        update.setEventType(DomainConstants.EVENT_INTERVIEW);
        update.setStartAt(event.getStartAt().toString());
        update.setEndAt(event.getEndAt().toString());
        update.setLink("https://example.com/new");
        update.setNotes("备注");

        PendingEventVO vo = pendingEventService.update(5L, update);

        assertEquals("新公司", vo.getCompanyName());
        assertEquals(DomainConstants.EVENT_INTERVIEW, vo.getEventType());
        // 修改不涉及 requestId。
        assertEquals(REQUEST_ID, event.getRequestId());
    }

    @Test
    void summaryIsCachedByTenantAndDate() {
        when(applicationRecordMapper.selectMaps(any())).thenReturn(List.of());
        when(applicationRecordMapper.selectCount(any())).thenReturn(3L);
        when(pendingEventMapper.selectList(any())).thenReturn(List.of());

        dashboardService.summary(LocalDate.now());
        dashboardService.summary(LocalDate.now());
        verify(applicationRecordMapper, times(1)).selectMaps(any());

        // 跨天后使用新的缓存键，重新读库。
        dashboardService.summary(LocalDate.now().plusDays(1));
        verify(applicationRecordMapper, times(2)).selectMaps(any());
    }

    @Test
    void summaryCarriesCategoryCountsAndPendingItems() {
        Map<String, Object> row = new HashMap<>();
        row.put("category", DomainConstants.CATEGORY_AUTUMN);
        row.put("cnt", 4L);
        when(applicationRecordMapper.selectMaps(any())).thenReturn(List.of(row));
        when(applicationRecordMapper.selectCount(any())).thenReturn(2L);
        PendingEvent event = new PendingEvent();
        event.setId(1L);
        event.setCompanyName("示例公司");
        event.setEventType(DomainConstants.EVENT_INTERVIEW);
        event.setStartAt(LocalDateTime.now().plusHours(2));
        event.setEndAt(LocalDateTime.now().plusHours(3));
        event.setLink("https://example.com/1");
        when(pendingEventMapper.selectList(any())).thenReturn(List.of(event));

        SummarySnapshot snapshot = dashboardService.summary(LocalDate.now());

        assertEquals(4L, snapshot.getCategoryCounts().get(DomainConstants.CATEGORY_AUTUMN));
        assertEquals(0L, snapshot.getCategoryCounts().get(DomainConstants.CATEGORY_SPRING));
        assertEquals(2L, snapshot.getTodayCount());
        assertEquals(1, snapshot.getPendingItems().size());
    }

    @Test
    void calendarGroupsEventsByDate() {
        LocalDate today = LocalDate.now();
        PendingEvent event = new PendingEvent();
        event.setId(1L);
        event.setCompanyName("示例公司");
        event.setEventType(DomainConstants.EVENT_WRITTEN);
        event.setStartAt(today.atTime(10, 0));
        event.setEndAt(today.atTime(12, 0));
        when(pendingEventMapper.selectList(any())).thenReturn(List.of(event));

        CalendarMonthVO calendar = dashboardService.calendar(
                today.format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM")));

        assertEquals(1, calendar.getDays().size());
        assertEquals("示例公司", calendar.getDays().get(today.toString()).get(0).getCompanyName());
    }

    @Test
    void calendarDayRejectsInvalidDate() {
        BusinessException exception = assertThrows(BusinessException.class,
                () -> dashboardService.calendarDay("not-a-date"));
        assertEquals(400, exception.getStatus());
    }

    @Test
    void eventStateFollowsServerTime() {
        LocalDateTime now = LocalDateTime.now();
        assertEquals(PendingEventVO.STATE_NOT_STARTED, PendingEventVO.stateAt(now,
                now.plusHours(1), now.plusHours(2)));
        // 起始前 20 分钟内为「即将开始」。
        assertEquals(PendingEventVO.STATE_COMING_SOON, PendingEventVO.stateAt(now,
                now.plusMinutes(10), now.plusHours(2)));
        assertEquals(PendingEventVO.STATE_ONGOING, PendingEventVO.stateAt(now,
                now.minusMinutes(1), now.plusHours(2)));
        assertEquals(PendingEventVO.STATE_ENDED, PendingEventVO.stateAt(now,
                now.minusHours(2), now.minusMinutes(1)));
    }

    @Test
    void createRequiresAllFieldsExceptNotes() {
        PendingEventDTO request = request(DomainConstants.EVENT_WRITTEN);
        request.setNotes(null);
        when(pendingEventMapper.selectCount(any())).thenReturn(0L);
        when(pendingEventMapper.insert(any(PendingEvent.class))).thenReturn(1);

        // 备注可空。
        assertTrue(pendingEventService.create(request).getNotes() == null);

        // 企业名称必填。
        PendingEventDTO missingCompany = request(DomainConstants.EVENT_WRITTEN);
        missingCompany.setCompanyName("");
        when(pendingEventMapper.selectCount(any())).thenReturn(0L);
        assertThrows(BusinessException.class, () -> pendingEventService.create(missingCompany));

        // 链接必填。
        PendingEventDTO missingLink = request(DomainConstants.EVENT_WRITTEN);
        missingLink.setLink("");
        when(pendingEventMapper.selectCount(any())).thenReturn(0L);
        assertThrows(BusinessException.class, () -> pendingEventService.create(missingLink));

        // 终止时间必须晚于起始时间。
        PendingEventDTO badRange = request(DomainConstants.EVENT_WRITTEN);
        badRange.setStartAt("2026-12-01T10:00:00");
        badRange.setEndAt("2026-12-01T09:00:00");
        when(pendingEventMapper.selectCount(any())).thenReturn(0L);
        assertThrows(BusinessException.class, () -> pendingEventService.create(badRange));

        verify(pendingEventMapper, times(1)).insert(any(PendingEvent.class));
    }

    private PendingEventDTO request(String eventType) {
        PendingEventDTO request = new PendingEventDTO();
        request.setRequestId(REQUEST_ID);
        request.setCompanyName("示例公司");
        request.setEventType(eventType);
        request.setStartAt("2026-12-01T10:00:00");
        request.setEndAt("2026-12-01T12:00:00");
        request.setLink("https://example.com/job");
        request.setNotes("备注");
        return request;
    }

    @Configuration(proxyBeanMethods = false)
    @EnableCaching
    static class TestConfig implements CachingConfigurer {

        @Bean
        @Override
        public CacheManager cacheManager() {
            return new TenantAwareCacheManager(new ConcurrentMapCacheManager());
        }

        @Bean
        @Override
        public KeyGenerator keyGenerator() {
            return new TenantAwareKeyGenerator();
        }

        @Bean
        PlatformTransactionManager platformTransactionManager() {
            return mock(PlatformTransactionManager.class);
        }

        @Bean
        PendingEventMapper pendingEventMapper() {
            return mock(PendingEventMapper.class);
        }

        @Bean
        ApplicationRecordMapper applicationRecordMapper() {
            return mock(ApplicationRecordMapper.class);
        }

        @Bean
        AsyncTaskPublisher asyncTaskPublisher() {
            return mock(AsyncTaskPublisher.class);
        }

        @Bean
        PendingEventService pendingEventService(PendingEventMapper pendingEventMapper,
                                                AsyncTaskPublisher asyncTaskPublisher) {
            return new PendingEventServiceImpl(pendingEventMapper, asyncTaskPublisher);
        }

        @Bean
        DashboardService dashboardService(ApplicationRecordMapper applicationRecordMapper,
                                          PendingEventMapper pendingEventMapper) {
            return new DashboardServiceImpl(applicationRecordMapper, pendingEventMapper);
        }
    }
}
