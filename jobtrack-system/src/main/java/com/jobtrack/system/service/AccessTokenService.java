package com.jobtrack.system.service;

import com.jobtrack.system.pojo.dto.AccessTokenCreateDTO;
import com.jobtrack.system.pojo.vo.AccessTokenLogPageVO;
import com.jobtrack.system.pojo.vo.AccessTokenVO;
import com.jobtrack.system.pojo.vo.TokenValidationVO;
import com.jobtrack.system.pojo.po.AccessToken;
import com.jobtrack.system.pojo.po.SysUser;

import java.util.List;

/**
 * 授权码管理：用于浏览器扩展等外部调用方。
 */
public interface AccessTokenService {

    /** 授权码可授权的数据范围，与 OAuth 2.1 单点登录范围一致。 */
    List<String> ALL_RESOURCES = List.of(
            "dashboard", "applications", "resumes", "job_fairs", "shares", "statistics", "trash");

    List<AccessTokenVO> list(String userId);

    /** 删除指定用户授权码在 Redis 中的缓存，用于级联删除用户。 */
    void evictUserCache(String userId);

    /** 删除全部授权码缓存，维护开始时用于强制所有授权码立即失效。 */
    void evictAllCache();

    AccessTokenVO create(String tenantId, String userId, AccessTokenCreateDTO request);

    void delete(String userId, String id);

    AccessTokenVO setEnabled(String userId, String id, boolean enabled);

    TokenValidationVO validate(String rawCode, String ip, String userAgent);

    TokenAuth authenticate(String rawCode);

    /** 解析授权码保存的数据范围（已过滤非法值，空值回退为全部范围）。 */
    List<String> resources(AccessToken token);

    AccessTokenLogPageVO logs(String userId, int page, int pageSize, String name, String result);

    void warmCache();

    record TokenAuth(AccessToken token, SysUser user) {
    }
}
