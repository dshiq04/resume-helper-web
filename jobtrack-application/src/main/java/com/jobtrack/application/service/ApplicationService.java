package com.jobtrack.application.service;

import com.jobtrack.application.pojo.vo.ApplicationChangeVO;
import com.jobtrack.application.pojo.vo.ApplicationSuggestVO;
import com.jobtrack.application.pojo.vo.DuplicateGroupVO;
import com.jobtrack.application.pojo.po.ApplicationRecord;
import com.jobtrack.application.pojo.dto.ApplicationDTO;
import com.jobtrack.application.pojo.dto.ApplicationUpdateDTO;
import com.jobtrack.application.pojo.vo.HistoryVO;
import com.jobtrack.application.pojo.vo.YearListVO;
import com.jobtrack.common.api.PageResult;
import java.util.List;

/**
 * 投递记录的增删改查与批量操作。
 */
public interface ApplicationService {

    PageResult<ApplicationRecord> list(String search, String category, String status,
                                       String channel, String priority, Integer year,
                                       String from, String to, int page, int pageSize);

    YearListVO years();

    /** 新增投递；requestId 来自请求头 X-Request-Id，用于幂等去重（可空）。 */
    ApplicationRecord create(ApplicationDTO request, String requestId);

    /** 内部调用（Excel 导入等）不携带幂等标识。 */
    default ApplicationRecord create(ApplicationDTO request) {
        return create(request, null);
    }

    ApplicationRecord get(String id);

    /** 修改投递；requestId 来自请求头 X-Request-Id，用于幂等去重（可空）。 */
    ApplicationRecord update(String id, ApplicationUpdateDTO request, String requestId);

    /** 内部调用不携带幂等标识。 */
    default ApplicationRecord update(String id, ApplicationUpdateDTO request) {
        return update(id, request, null);
    }

    /** 删除投递；requestId 来自请求头 X-Request-Id，用于幂等去重（可空）。 */
    void delete(String id, String requestId);

    /** 内部调用不携带幂等标识。 */
    default void delete(String id) {
        delete(id, null);
    }

    int batchDelete(List<String> ids);

    int batchStatus(List<String> ids, String status);

    int batchCategory(List<String> ids, String category);

    List<String> companySuggestions(String search);

    /**
     * 事项表单公司搜索联想：按企业名称模糊匹配当前用户的投递记录，
     * 只返回下拉展示所需字段，按年度降序分页返回（下拉滚动到底加载下一页）。
     */
    PageResult<ApplicationSuggestVO> suggest(String search, int page, int pageSize);

    /**
     * 同公司同岗位重复投递检测：按「企业名称 + 岗位」（忽略大小写、岗位可空）
     * 分组，只返回出现次数大于 1 的分组，用于台账顶部的合并提示。
     */
    List<DuplicateGroupVO> duplicates();

    /**
     * 待处理事项关联投递时同步状态（新增事项场景）：仅当事项状态优先级
     * 高于投递表（applications）当前状态时提升状态，并把变更同步到
     * 投递记录表（application_changes）；低于或相同时不操作，防止误回退。
     * 返回投递状态是否被实际修改。
     */
    boolean syncEventStatus(String applicationId, String status);

    /**
     * 待处理事项关联投递时同步状态（修改事项场景）：事项状态优先级高于
     * 投递当前状态时提升并记录；低于时先确认 pending_events 中该投递
     * 只被当前这一个事项关联（否则可能有其他事项支撑更高状态，不操作，
     * 防止误回退），确认后才把状态调整到事项对应的状态。
     * 返回投递状态是否被实际修改。
     */
    boolean syncEventStatusOnUpdate(String applicationId, String status);

    /**
     * 同 {@link #syncEventStatusOnUpdate(String, String)}，额外携带修改前的事项类型：
     * 类型变化时清理旧类型不再被剩余事项支撑的 event 来源时间线记录；
     * 仅当本次修改确实把事项类型从较高阶段调低、且当前投递状态仍停留在
     * 原事项阶段时才允许回退，避免仅修改时间 / 备注时把人工推进的投递状态拖回。
     */
    boolean syncEventStatusOnUpdate(String applicationId, String status, String previousEventType);

    /**
     * 新增事项同步状态并返回对应投递记录（application_changes 行）编号：
     * 仅当事项状态优先级高于投递当前状态时提升状态，并创建 / 复用 event 来源记录。
     */
    ApplicationEventSyncResult syncEventStatusWithResult(String applicationId, String status);

    /**
     * 修改事项同步状态并返回对应投递记录编号：
     * 事项类型变化时优先原地修改已有的记录；目标状态记录冲突时删除本事项旧记录。
     */
    ApplicationEventSyncResult syncEventStatusOnUpdateWithResult(String applicationId,
                                                                 String status,
                                                                 String previousEventType,
                                                                 String existingChangeId);

    /**
     * 事项删除且不再有其他事项关联该投递时回退：按 applicationChangeId
     * 删除对应的投递记录（application_changes 行），并在当前投递状态优先级
     * 不高于该状态时，把投递状态调整为剩余事项 / 手动记录中仍存在的最高状态。
     */
    void detachEventStatus(String applicationId, String status, String applicationChangeId);

    /**
     * 事项删除且不再有其他事项关联该投递时回退：删除投递记录表中该事项类型
     * 对应的状态记录，并在当前投递状态优先级不高于该状态时，把投递状态调整为
     * application_changes 中仍存在的上一级状态（待定 → 初筛 → 笔试 → 面试 → offer/淘汰）。
     */
    void detachEventStatus(String applicationId, String status);

    HistoryVO history(String id);

    List<ApplicationChangeVO> appendHistory(String id, String status, String changedAt);

    /** 删除指定时间线记录；若删的是当前状态节点则按剩余节点回退投递状态。 */
    HistoryVO deleteHistory(String id, String changeId);
}
