package com.jobtrack.application.messaging;

import com.jobtrack.application.mapper.ApplicationChangeMapper;
import com.jobtrack.application.mapper.ApplicationRecordMapper;
import com.jobtrack.application.config.CacheNames;
import com.jobtrack.application.pojo.po.ApplicationChange;
import com.jobtrack.application.pojo.po.ApplicationRecord;
import com.jobtrack.common.constant.DomainConstants;
import com.jobtrack.common.context.TenantContext;
import com.jobtrack.common.util.JsonUtils;
import com.jobtrack.system.messaging.ApplicationRecordMessage;
import com.jobtrack.system.messaging.MessagingQueues;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 消费「待定事项转正式投递」消息：同时向投递表（applications）
 * 与投递记录表（application_changes）插入，并把受影响条数作为 RPC 回复返回。
 *
 * <p>消费端线程没有登录上下文，租户由消息显式携带并绑定到 TenantContext。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ApplicationRecordListener {

    private final ApplicationRecordMapper applicationMapper;
    private final ApplicationChangeMapper changeMapper;
    private final PlatformTransactionManager transactionManager;
    private final CacheManager cacheManager;

    @RabbitListener(queues = MessagingQueues.APPLICATION_RECORD)
    public String handle(String payload) {
        ApplicationRecordMessage message = JsonUtils.fromJson(payload, ApplicationRecordMessage.class);
        if (message == null || message.getTenantId() == null || message.getCompanyName() == null) {
            log.warn("投递同步消息不完整，忽略");
            return "0";
        }
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        Integer affected = template.execute(status -> {
            TenantContext.set(message.getTenantId());
            try {
                LocalDateTime appliedAt = parseTime(message.getAppliedAt());
                ApplicationRecord record = new ApplicationRecord();
                record.setCategory(DomainConstants.defaultCategoryForTime(appliedAt));
                record.setCompanyName(message.getCompanyName());
                record.setLink(message.getLink());
                record.setStatus(DomainConstants.STATUS_PENDING);
                record.setApplyYear(appliedAt.getYear());
                record.setNextActionAt(parseTime(message.getNextActionAt()));
                record.setNotes(message.getNotes());
                record.setAppliedAt(appliedAt);
                record.setPinned(false);
                int inserted = applicationMapper.insert(record);

                // 投递记录表：时间线从「待定」开始。
                ApplicationChange change = new ApplicationChange();
                change.setApplicationId(record.getId());
                change.setStatus(DomainConstants.STATUS_PENDING);
                change.setChangedAt(appliedAt);
                int changeInserted = changeMapper.insert(change);

                evictDashboardCaches();
                return inserted + changeInserted;
            } catch (Exception exception) {
                log.warn("投递同步消息消费失败: {}", exception.getMessage());
                status.setRollbackOnly();
                return 0;
            } finally {
                TenantContext.clear();
            }
        });
        return String.valueOf(affected == null ? 0 : affected);
    }

    /**
     * 投递数据变化后手动清理相关缓存（消费端无请求上下文，不能依赖 @CacheEvict）。
     */
    private void evictDashboardCaches() {
        for (String name : List.of(CacheNames.APPLICATIONS, CacheNames.APPLICATION_YEARS,
                CacheNames.STATS, CacheNames.DAILY_STATS, CacheNames.FUNNEL,
                CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY)) {
            Cache cache = cacheManager.getCache(name);
            if (cache != null) {
                cache.clear();
            }
        }
    }

    private LocalDateTime parseTime(String value) {
        if (value == null || value.isBlank()) {
            return LocalDateTime.now();
        }
        try {
            return LocalDateTime.parse(value);
        } catch (Exception exception) {
            return LocalDateTime.now();
        }
    }
}
