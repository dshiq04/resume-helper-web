package com.jobtrack.application.service;

import com.jobtrack.application.pojo.dto.ApplicationCollectionCreateDTO;
import com.jobtrack.application.pojo.dto.ApplicationCollectionItemAddDTO;
import com.jobtrack.application.pojo.dto.ApplicationCollectionUpdateDTO;
import com.jobtrack.application.pojo.vo.ApplicationCollectionItemVO;
import com.jobtrack.application.pojo.vo.ApplicationCollectionVO;
import com.jobtrack.common.api.PageResult;

import java.util.List;

/**
 * 本人端投递集管理：生成、编辑基本信息、维护子项与查询。
 */
public interface ApplicationCollectionService {

    /** 生成投递集，并同步在 share_link 表中写入对外分享记录。 */
    ApplicationCollectionVO create(ApplicationCollectionCreateDTO request);

    /** 当前租户的全部投递集。 */
    List<ApplicationCollectionVO> list();

    /** 投递集详情（含分享链接信息）。 */
    ApplicationCollectionVO get(String id);

    /** 修改投递集基本信息，并同步分享链接的有效期 / 公开方式 / 评论设置；链接已开启时禁止修改。 */
    ApplicationCollectionVO update(String id, ApplicationCollectionUpdateDTO request);

    /** 投递集子项分页：支持关键字搜索与投递类型筛选。 */
    PageResult<ApplicationCollectionItemVO> items(String id, String search, String category,
                                                  int page, int pageSize);

    /** 向投递集新增投递：逐条校验投递存在、投递集存在且未重复。 */
    int addItems(String id, ApplicationCollectionItemAddDTO request);

    /** 删除投递集子项：校验记录存在且属于当前投递集。 */
    void removeItem(String id, String itemId);
}
