package com.jobtrack.application.service;

import com.jobtrack.application.pojo.dto.JobFairCompanyCreateDTO;
import com.jobtrack.application.pojo.dto.JobFairCompanyUpdateDTO;
import com.jobtrack.application.pojo.dto.JobFairCreateDTO;
import com.jobtrack.application.pojo.dto.JobFairUpdateDTO;
import com.jobtrack.application.pojo.vo.JobFairCompanyVO;
import com.jobtrack.application.pojo.vo.JobFairVO;
import com.jobtrack.common.api.PageResult;

import java.util.List;

/**
 * 招聘会与意向企业管理。
 *
 * <p>所有新增、修改、删除操作都会先检查 requestId 是否已存在：存在即视为同一请求
 * 已经成功执行，返回 409 拒绝重复执行。受影响行数不符合预期时抛出异常，
 * 由 {@code @Transactional} 回滚；招聘会开始后不允许新增或修改意向企业。</p>
 */
public interface JobFairService {

    /**
     * 分页查询招聘会，search 模糊匹配名称、地点与备注，province/city/district 精确筛选。
     * type 为空或 all 返回全部类型，normal 只返回普通招聘会，private 只返回私人投递。
     */
    PageResult<JobFairVO> list(String search, String province, String city, String district,
                               String type, int page, int pageSize);

    /** 查看详情：招聘会基本信息 + 意向企业列表，组合封装后返回。 */
    JobFairVO detail(String id);

    /** 新增招聘会；requestId 来自请求头 X-Request-Id。 */
    JobFairVO create(JobFairCreateDTO request, String requestId);

    /** 修改招聘会基本信息；requestId 来自请求头 X-Request-Id。 */
    JobFairVO update(String id, JobFairUpdateDTO request, String requestId);

    /**
     * 管理员代用户修改招聘会基本信息，忽略公开链接启用限制。
     *
     * <p>除公开链接外，其余校验与本人端完全一致（仍要求未开始状态）。</p>
     */
    JobFairVO updateAsAdmin(String id, JobFairUpdateDTO request, String requestId);

    /** 删除招聘会并清理其下的意向企业；requestId 来自请求头 X-Request-Id。 */
    void delete(String id, String requestId);

    /** 管理员代用户删除招聘会，忽略公开链接启用限制。 */
    void deleteAsAdmin(String id, String requestId);

    /** 批量删除招聘会，返回实际删除条数；requestId 来自请求头 X-Request-Id。 */
    int batchDelete(List<String> ids, String requestId);

    /** 管理员代用户批量删除招聘会，忽略公开链接启用限制。 */
    int batchDeleteAsAdmin(List<String> ids, String requestId);

    /** 查询某场招聘会的意向企业，search 模糊匹配企业名称、展位、行业、岗位等。 */
    List<JobFairCompanyVO> companies(String id, String search);

    /** 新增意向企业：校验请求 ID、招聘会存在且尚未开始；requestId 来自请求头 X-Request-Id。 */
    JobFairCompanyVO addCompany(String id, JobFairCompanyCreateDTO request, String requestId);

    /** 管理员代用户新增意向企业，忽略公开链接启用限制，仍要求招聘会尚未开始。 */
    JobFairCompanyVO addCompanyAsAdmin(String id, JobFairCompanyCreateDTO request, String requestId);

    /** 修改意向企业：校验请求 ID、招聘会存在且尚未开始、记录存在且属于该招聘会。 */
    JobFairCompanyVO updateCompany(String id, String companyId,
                                   JobFairCompanyUpdateDTO request, String requestId);

    /** 管理员代用户修改意向企业，忽略公开链接启用限制，仍要求招聘会尚未开始。 */
    JobFairCompanyVO updateCompanyAsAdmin(String id, String companyId,
                                          JobFairCompanyUpdateDTO request, String requestId);

    /** 删除意向企业：校验请求 ID、招聘会存在、记录存在且属于该招聘会。 */
    void deleteCompany(String id, String companyId, String requestId);

    /** 管理员代用户删除意向企业，忽略公开链接启用限制。 */
    void deleteCompanyAsAdmin(String id, String companyId, String requestId);

    /** 私人投递：将企业及其全部岗位标记为投递完毕 / 未投递。 */
    JobFairCompanyVO setCompanyFaired(String id, String companyId, boolean faired, String requestId);

    /** 私人投递：标记单个岗位是否投递完毕，并同步企业的整体投递状态。 */
    JobFairCompanyVO setPositionFaired(String id, String companyId, String positionId,
                                       boolean faired, String requestId);
}
