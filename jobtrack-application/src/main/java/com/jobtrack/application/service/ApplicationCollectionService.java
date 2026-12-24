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
 * 投递集本体保存在 share_link 表（share_type = collection）。
 */
public interface ApplicationCollectionService {

    /** 生成投递集（在 share_link 表写入投递集记录）；requestId 来自请求头 X-Request-Id。 */
    ApplicationCollectionVO create(ApplicationCollectionCreateDTO request, String requestId);

    /** 当前租户的全部投递集。 */
    List<ApplicationCollectionVO> list();

    /** 投递集详情（含分享链接信息）。 */
    ApplicationCollectionVO get(String id);

    /** 修改投递集基本信息；链接已开启时禁止修改。requestId 来自请求头 X-Request-Id。 */
    ApplicationCollectionVO update(String id, ApplicationCollectionUpdateDTO request, String requestId);

    /** 管理员代管修改投递集：忽略“链接已开启禁止修改”限制。 */
    ApplicationCollectionVO updateAsAdmin(String id, ApplicationCollectionUpdateDTO request, String requestId);

    /** 投递集子项分页：支持关键字搜索与投递类型筛选。 */
    PageResult<ApplicationCollectionItemVO> items(String id, String search, String category,
                                                  int page, int pageSize);

    /** 向投递集新增投递：逐条校验投递存在、投递集存在且未重复。 */
    int addItems(String id, ApplicationCollectionItemAddDTO request, String requestId);

    /** 删除投递集子项：校验记录存在且属于当前投递集。 */
    void removeItem(String id, String itemId, String requestId);

    /** 管理员代管删除投递集子项：忽略“链接已开启禁止删除”限制。 */
    void removeItemAsAdmin(String id, String itemId, String requestId);
}
