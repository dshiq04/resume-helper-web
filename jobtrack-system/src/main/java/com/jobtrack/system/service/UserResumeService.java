package com.jobtrack.system.service;

import com.jobtrack.system.pojo.dto.UserResumeDTO;
import com.jobtrack.system.pojo.vo.UserResumeVO;
import com.jobtrack.system.security.AuthPrincipal;

/**
 * 结构化个人简历。
 */
public interface UserResumeService {

    UserResumeVO get(AuthPrincipal principal);

    UserResumeVO save(AuthPrincipal principal, UserResumeDTO request);

    /**
     * 按用户读取简历；includeHidden=false 时，未勾选「展示在个人主页上」返回不可见且不带内容。
     * 调用前必须已绑定目标用户的租户上下文。
     */
    UserResumeVO read(String userId, boolean includeHidden);
}
