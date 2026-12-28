package com.jobtrack.system.service;

import com.jobtrack.system.pojo.dto.UserResumeCreateDTO;
import com.jobtrack.system.pojo.dto.UserResumeDTO;
import com.jobtrack.system.pojo.dto.UserResumeUpdateDTO;
import com.jobtrack.system.pojo.vo.UserResumeSummaryVO;
import com.jobtrack.system.pojo.vo.UserResumeVO;
import com.jobtrack.system.security.AuthPrincipal;

import java.util.List;

/**
 * 结构化个人简历。
 */
public interface UserResumeService {

    /** 兼容旧接口：读取当前展示的简历，若均未展示则返回最近修改的一份。 */
    UserResumeVO get(AuthPrincipal principal);

    /** 兼容旧接口：保存到当前展示的简历（不存在时创建默认简历）。 */
    UserResumeVO save(AuthPrincipal principal, UserResumeDTO request);

    /** 简历库：列出当前用户的全部简历摘要。 */
    List<UserResumeSummaryVO> list(AuthPrincipal principal);

    /** 简历库：新建一份简历（默认不展示在公开个人主页）。 */
    UserResumeVO create(AuthPrincipal principal, UserResumeCreateDTO request);

    /** 简历库：读取指定简历的完整内容。 */
    UserResumeVO detail(AuthPrincipal principal, String id);

    /** 简历库：修改名称、展示开关或完整内容；可同时将多份简历设为展示。 */
    UserResumeVO update(AuthPrincipal principal, String id, UserResumeUpdateDTO request);

    /** 简历库：删除指定简历。 */
    void delete(AuthPrincipal principal, String id);

    /**
     * 按用户读取简历；includeHidden=false 时，未勾选「展示在个人主页上」返回不可见且不带内容。
     * 调用前必须已绑定目标用户的租户上下文。
     */
    UserResumeVO read(String userId, boolean includeHidden);

    /**
     * 按用户读取简历库列表，供公开个人主页展示多份简历。
     * includeHidden=false 时只返回展示中的简历；includeHidden=true 时返回全部简历（本人预览）。
     * 调用前必须已绑定目标用户的租户上下文。
     */
    List<UserResumeVO> readAll(String userId, boolean includeHidden);
}
