package com.jobtrack.application.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.jobtrack.application.mapper.RequestRecordMapper;
import com.jobtrack.application.pojo.po.RequestRecord;
import com.jobtrack.common.context.TenantContext;
import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.stream.Collectors;

/**
 * 统一写操作请求幂等守卫。
 *
 * <p>所有写操作先从请求头取得 requestId，再检查 request_record 中是否已经
 * 存在成功记录：不存在则正常放行，存在说明同一请求此前已经成功执行，
 * 返回 409 拒绝重复执行。业务修改成功后再向 request_record 写入记录
 * （request_type 区分业务类型，target_id 关联业务记录 ID），
 * 与业务写入处于同一事务，失败时一起回滚。</p>
 *
 * <p>requestId 为空时不启用幂等校验，保持对旧客户端与内部调用的兼容。</p>
 */
@Component
@RequiredArgsConstructor
public class RequestRecordGuard {

    private static final int TARGET_ID_MAX_LENGTH = 500;

    private final RequestRecordMapper requestMapper;

    /** 读取并校验请求头中的 requestId；空值返回 null 表示本次不做幂等校验。 */
    public String normalizeOptional(String value) {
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

    /** 读取并校验请求头中的 requestId；空值直接拒绝。 */
    public String normalizeRequired(String value) {
        String requestId = normalizeOptional(value);
        if (requestId == null) {
            throw BusinessException.badRequest(ErrorCodes.REQUEST_ID_REQUIRED,
                    "缺少唯一请求标识");
        }
        return requestId;
    }

    /** 查询当前租户下是否已有该请求的成功记录；存在则拒绝重复提交。 */
    public void checkUnused(String requestId) {
        if (requestId == null) {
            return;
        }
        Long existing = requestMapper.selectCount(
                Wrappers.<RequestRecord>lambdaQuery()
                        .eq(RequestRecord::getRequestId, requestId));
        if (existing != null && existing > 0) {
            throw duplicate();
        }
    }

    /** 业务修改成功后写入成功请求记录；并发命中唯一索引时抛出冲突并回滚事务。 */
    public void record(String requestId, String requestType, String targetId, String action) {
        if (requestId == null) {
            return;
        }
        RequestRecord record = new RequestRecord();
        record.setTenantId(TenantContext.require());
        record.setRequestId(requestId);
        record.setRequestType(requestType);
        record.setTargetId(truncateTargetId(targetId));
        record.setAction(action);
        try {
            requestMapper.insert(record);
        } catch (DuplicateKeyException exception) {
            throw duplicate();
        }
    }

    /** 批量操作把多个关联 ID 以逗号拼接写入 target_id 列。 */
    public String joinTargetIds(Collection<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return null;
        }
        return ids.stream().filter(id -> id != null && !id.isBlank())
                .collect(Collectors.joining(","));
    }

    private String truncateTargetId(String targetId) {
        if (targetId == null || targetId.length() <= TARGET_ID_MAX_LENGTH) {
            return targetId;
        }
        return targetId.substring(0, TARGET_ID_MAX_LENGTH);
    }

    private BusinessException duplicate() {
        return BusinessException.conflict(ErrorCodes.DUPLICATE_REQUEST,
                "该请求已处理成功，请勿重复提交");
    }
}
