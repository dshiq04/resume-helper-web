package com.jobtrack.system.service;

import com.jobtrack.common.api.PageResult;
import com.jobtrack.system.pojo.dto.AccessTokenCreateDTO;
import com.jobtrack.system.pojo.dto.AdminPasswordDTO;
import com.jobtrack.system.pojo.dto.AdminStatusDTO;
import com.jobtrack.system.pojo.dto.AdminUserUpdateDTO;
import com.jobtrack.system.pojo.dto.ContactUpdateDTO;
import com.jobtrack.system.pojo.dto.UserProfileDTO;
import com.jobtrack.system.pojo.vo.AccessTokenLogPageVO;
import com.jobtrack.system.pojo.vo.AccessTokenVO;
import com.jobtrack.system.pojo.vo.AdminUserDetailVO;
import com.jobtrack.system.pojo.vo.AdminUserPageVO;
import com.jobtrack.system.pojo.vo.AdminUserVO;
import com.jobtrack.system.pojo.vo.OAuthSsoSessionVO;
import com.jobtrack.system.pojo.vo.OnlineUserVO;
import com.jobtrack.system.pojo.vo.PermissionVO;
import com.jobtrack.system.pojo.vo.UserAgreementVO;
import com.jobtrack.system.pojo.vo.UserProfileVO;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 管理员控制台：跨租户用户管理、在线用户与权限授权。
 */
public interface AdminService {

    AdminUserPageVO listUsers(String search, String status, int page, int pageSize);

    AdminUserDetailVO detail(String userId);

    UserAgreementVO userAgreement(String userId);

    AdminUserVO updateUser(String userId, AdminUserUpdateDTO request);

    UserProfileVO saveProfile(String userId, UserProfileDTO request);

    UserProfileVO saveContact(String userId, ContactUpdateDTO request);

    UserProfileVO uploadAvatar(String userId, MultipartFile file);

    AdminUserVO resetPassword(String userId, AdminPasswordDTO request);

    AdminUserVO updateStatus(String operatorId, String userId, AdminStatusDTO request);

    /** 管理员关闭指定用户的二次验证（清除 TOTP 密钥并关闭开关）。 */
    AdminUserVO disableTwoFactor(String operatorId, String userId);

    void deleteUser(String operatorId, String userId);

    /** 管理员分页查询指定用户的全部 OAuth 2.1 单点登录会话（含已退出/过期）。 */
    PageResult<OAuthSsoSessionVO> ssoSessions(String userId, int page, int pageSize,
                                              java.util.List<String> clientIds,
                                              java.util.List<String> scopes,
                                              String from, String to);

    /** 管理员退出指定用户的单点登录会话（效果与普通用户退出登录一致）。 */
    void logoutSsoSession(String userId, String sessionId);

    /** 管理员删除指定用户的单点登录会话记录（在线会话同时作废令牌）。 */
    void deleteSsoSession(String userId, String sessionId);

    /** 管理员批量退出指定用户的单点登录会话，返回实际退出条数。 */
    int logoutSsoSessionsBatch(String userId, List<String> sessionIds);

    /** 管理员批量删除指定用户的单点登录会话记录，返回实际删除条数。 */
    int deleteSsoSessionsBatch(String userId, List<String> sessionIds);

    List<AccessTokenVO> tokens(String userId);

    AccessTokenVO createToken(String userId, AccessTokenCreateDTO request);

    AccessTokenVO setTokenEnabled(String userId, String tokenId, boolean enabled);

    void deleteToken(String userId, String tokenId);

    AccessTokenLogPageVO tokenLogs(String userId, int page, int pageSize, String name, String result);

    List<OnlineUserVO> onlineUsers();

    int kick(String operatorId, String userId);

    List<PermissionVO> permissions();

    List<String> userPermissions(String userId);

    AdminUserVO grantPermission(String operatorId, String userId, String code);

    AdminUserVO revokePermission(String operatorId, String userId, String code);
}
