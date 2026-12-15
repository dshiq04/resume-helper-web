package com.jobtrack.application.service;

import com.jobtrack.application.pojo.dto.PendingEventDTO;
import com.jobtrack.application.pojo.dto.PendingEventUpdateDTO;
import com.jobtrack.application.pojo.po.PendingEvent;
import com.jobtrack.application.pojo.vo.PendingEventVO;
import com.jobtrack.common.api.PageResult;

/**
 * 仪表盘待处理事项（待定 / 笔试 / 面试）的新增、修改与详情。
 */
public interface PendingEventService {

    /**
     * 新增事项。requestId 来自请求头 X-Request-Id，命中成功记录即拒绝并回滚；
     * 类型为「待定」且插入成功时，通过 RabbitMQ 同步向投递表与投递记录表同时插入。
     */
    PendingEventVO create(PendingEventDTO request, String requestId);

    /** 修改事项；requestId 来自请求头 X-Request-Id。 */
    PendingEventVO update(String id, PendingEventUpdateDTO request, String requestId);

    /** 当前租户待处理事项分页：支持关键字与类型筛选。 */
    PageResult<PendingEventVO> list(String search, String eventType, int page, int pageSize);

    /** 事项详情。 */
    PendingEventVO get(String id);

    /** 删除事项（清理测试数据或取消日程）；requestId 来自请求头 X-Request-Id。 */
    void delete(String id, String requestId);

    /** 加载原始记录（含租户校验），供内部使用。 */
    PendingEvent load(String id);
}
