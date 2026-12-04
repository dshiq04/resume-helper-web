package com.jobtrack.system.service;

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

    void deleteUser(String operatorId, String userId);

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
