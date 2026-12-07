package com.jobtrack.application.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.jobtrack.application.mapper.JobFairRequestMapper;
import com.jobtrack.application.pojo.po.JobFairRequest;
import com.jobtrack.common.context.TenantContext;
import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

/**
 * 招聘会写操作幂等守卫。
 *
 * <p>所有新增 / 修改 / 删除操作先从请求头取得 requestId，再检查
 * job_fair_request 中是否已经存在。已存在说明同一请求此前已经成功执行，
 * 直接返回 409 拒绝重复执行。首次请求在当前事务内写入占位记录，
 * 后续业务失败时随事务一起回滚。</p>
 */
@Component
@RequiredArgsConstructor
public class JobFairRequestGuard {

    private final JobFairRequestMapper requestMapper;

    /** 读取并校验请求头中的 requestId，空值直接拒绝。 */
    public String normalize(String value) {
        String requestId = value == null ? "" : value.trim();
        if (requestId.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.REQUEST_ID_REQUIRED,
                    "缺少唯一请求标识");
        }
        if (requestId.length() > 64) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_PARAMS,
                    "请求标识长度不能超过 64 个字符");
        }
        return requestId;
    }

    /**
     * 占位一个请求标识；若当前租户下已存在相同标识，说明请求已经成功执行过。
     */
    public void reserve(String requestId, String action) {
        Long existing = requestMapper.selectCount(
                Wrappers.<JobFairRequest>lambdaQuery()
                        .eq(JobFairRequest::getRequestId, requestId));
        if (existing != null && existing > 0) {
            throw duplicate();
        }
        JobFairRequest record = new JobFairRequest();
        record.setTenantId(TenantContext.require());
        record.setRequestId(requestId);
        record.setAction(action);
        try {
            requestMapper.insert(record);
        } catch (DuplicateKeyException exception) {
            // 并发请求同时通过上面的查询时，由唯一索引兜底。
            throw duplicate();
        }
    }

    private BusinessException duplicate() {
        return BusinessException.conflict(ErrorCodes.DUPLICATE_REQUEST,
                "该请求已处理成功，请勿重复提交");
    }
}
