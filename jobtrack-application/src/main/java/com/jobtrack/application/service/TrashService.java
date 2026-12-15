package com.jobtrack.application.service;

import com.jobtrack.application.pojo.po.ApplicationRecord;
import com.jobtrack.application.pojo.po.DeletedApplication;
import com.jobtrack.application.pojo.vo.TrashItemVO;
import com.jobtrack.common.api.PageResult;

/**
 * 回收站。
 */
public interface TrashService {

    DeletedApplication moveToTrash(ApplicationRecord record);

    PageResult<TrashItemVO> list(int page, int pageSize);

    ApplicationRecord restore(String trashId);

    int delete(String trashId);

    int empty();
}
