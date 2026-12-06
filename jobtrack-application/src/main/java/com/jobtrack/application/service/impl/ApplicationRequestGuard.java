package com.jobtrack.application.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.jobtrack.application.mapper.ApplicationRequestMapper;
import com.jobtrack.application.pojo.po.ApplicationRequest;
import com.jobtrack.common.context.TenantContext;
import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

/**
 * 投递写操作幂等守卫。
 *
 * <p>新增 / 修改 / 删除操作先从请求头取得 requestId，再检查
 * application_request 中是否已经存在。已存在说明同一请求此前已经成功执行，
 * 直接返回 409 拒绝重复执行。首次请求在当前事务内写入占位记录，
 * 后续业务失败时随事务一起回滚。</p>
 *
 * <p>requestId 为空时不启用幂等校验，保持对旧客户端与内部批量导入的兼容。</p>
 */
@Component
@RequiredArgsConstructor
public class ApplicationRequestGuard {

    private final ApplicationRequestMapper requestMapper;

    /** 读取并校验请求头中的 requestId；空值返回 null 表示本次不做幂等校验。 */
    public String normalize(String value) {
        String requestId = value == null ? "" : value.trim();
        if (requestId.isEmpty()) {
            return null;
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
        if (requestId == null) {
            return;
        }
        Long existing = requestMapper.selectCount(
                Wrappers.<ApplicationRequest>lambdaQuery()
                        .eq(ApplicationRequest::getRequestId, requestId));
        if (existing != null && existing > 0) {
            throw duplicate();
        }
        ApplicationRequest record = new ApplicationRequest();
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
                "请勿重复提交，请关闭后重新打开");
    }
}
