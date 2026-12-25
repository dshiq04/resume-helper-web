package com.jobtrack.system.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jobtrack.common.api.PageResult;
import com.jobtrack.common.context.TenantContext;
import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
import com.jobtrack.system.oauth.OAuthSsoService;
import com.jobtrack.system.mapper.SysTenantMapper;
import com.jobtrack.system.mapper.SysUserMapper;
import com.jobtrack.system.mapper.UserProfileMapper;
import com.jobtrack.system.messaging.AsyncTaskPublisher;
import com.jobtrack.system.messaging.UserBanMessage;
import com.jobtrack.system.pojo.dto.AccessTokenCreateDTO;
import com.jobtrack.system.pojo.dto.AdminPasswordDTO;
import com.jobtrack.system.pojo.dto.AdminStatusDTO;
import com.jobtrack.system.pojo.dto.AdminUserUpdateDTO;
import com.jobtrack.system.pojo.dto.ContactUpdateDTO;
import com.jobtrack.system.pojo.dto.UserProfileDTO;
import com.jobtrack.system.pojo.po.SysTenant;
import com.jobtrack.system.pojo.po.SysUser;
import com.jobtrack.system.pojo.po.SysUserBan;
import com.jobtrack.system.pojo.po.UserProfile;
import com.jobtrack.system.pojo.vo.AccessTokenLogPageVO;
import com.jobtrack.system.pojo.vo.AccessTokenVO;
import com.jobtrack.system.pojo.vo.AdminUserDetailVO;
import com.jobtrack.system.pojo.vo.AdminUserPageVO;
import com.jobtrack.system.pojo.vo.AdminUserVO;
import com.jobtrack.system.pojo.vo.OAuthSsoSessionVO;
import com.jobtrack.system.pojo.vo.OnlineUserVO;
import com.jobtrack.system.pojo.vo.PermissionVO;
import com.jobtrack.system.pojo.vo.UserAgreementVO;
import com.jobtrack.system.pojo.vo.UserActivityVO;
import com.jobtrack.system.pojo.vo.UserProfileVO;
import com.jobtrack.system.security.SessionInfo;
import com.jobtrack.system.security.SessionService;
import com.jobtrack.system.service.AccessTokenService;
import com.jobtrack.system.service.AdminService;
import com.jobtrack.system.service.AvatarService;
import com.jobtrack.system.service.BanService;
import com.jobtrack.system.service.CacheService;
import com.jobtrack.system.service.ContactService;
import com.jobtrack.system.service.PermissionService;
import com.jobtrack.system.service.UserAgreementService;
import com.jobtrack.system.service.UserOperationLogService;
import com.jobtrack.system.storage.FileCleanupScheduler;
import com.jobtrack.system.storage.ObjectStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * 管理员控制台实现。所有查询都跨租户进行，写入时临时切换到目标用户的租户上下文，
 * 保证 MyBatis-Plus 租户拦截器不会把数据写到管理员自己的租户下。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminServiceImpl implements AdminService {

    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?"
                    + "(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)+$");
    private static final Pattern PHONE_PATTERN = Pattern.compile("^[0-9]{6,15}$");
    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[A-Za-z0-9_.-]{3,32}$");
    private static final Set<String> AVATAR_TYPES = Set.of("png", "jpg", "jpeg", "webp", "gif");
    private static final long AVATAR_MAX_BYTES = 5L * 1024 * 1024;
    private static final Set<String> STATUSES = Set.of("NORMAL", "CANCELLED", "BANNED");

    private final SysUserMapper userMapper;
    private final SysTenantMapper tenantMapper;
    private final UserProfileMapper profileMapper;
    private final PermissionService permissionService;
    private final AccessTokenService accessTokenService;
    private final BanService banService;
    private final SessionService sessionService;
    private final PasswordEncoder passwordEncoder;
    private final ContactService contactService;
    private final AvatarService avatarService;
    private final UserAgreementService agreementService;
    private final UserOperationLogService operationLogService;
    private final ObjectStorageService objectStorage;
    private final FileCleanupScheduler fileCleanupScheduler;
    private final AsyncTaskPublisher publisher;
    private final CacheService cacheService;
    private final JdbcTemplate jdbcTemplate;
    private final OAuthSsoService oauthSsoService;

    public AdminUserPageVO listUsers(String search, String status, int page, int pageSize) {
        int current = Math.max(1, page);
        int size = Math.min(200, Math.max(1, pageSize));
        String keyword = clean(search);
        String normalizedStatus = clean(status).toUpperCase(Locale.ROOT);
        var query = Wrappers.<SysUser>lambdaQuery();
        if (!keyword.isEmpty()) {
            query.and(w -> w.like(SysUser::getUsername, keyword)
                    .or().like(SysUser::getDisplayName, keyword));
        }
        if (STATUSES.contains(normalizedStatus)) {
            // 封禁状态来自 sys_user_ban 记录表，而不是 sys_user.status。
            List<String> bannedIds = banService.activeBans().stream()
                    .map(ban -> ban.getUserId())
                    .filter(java.util.Objects::nonNull)
                    .distinct()
                    .toList();
            if ("BANNED".equals(normalizedStatus)) {
                if (bannedIds.isEmpty()) {
                    return new AdminUserPageVO(List.of(), 0, current, size);
                }
                query.in(SysUser::getId, bannedIds);
            } else if ("NORMAL".equals(normalizedStatus)) {
                query.and(w -> w.eq(SysUser::getStatus, "NORMAL")
                        .or().isNull(SysUser::getStatus));
                if (!bannedIds.isEmpty()) {
                    query.notIn(SysUser::getId, bannedIds);
                }
            } else {
                query.eq(SysUser::getStatus, normalizedStatus);
                if (!bannedIds.isEmpty()) {
                    query.notIn(SysUser::getId, bannedIds);
                }
            }
        }
        query.orderByDesc(SysUser::getId);
        Page<SysUser> result = userMapper.selectPage(new Page<>(current, size), query);

        Map<String, String> tenantNames = tenantNames();
        Map<String, Integer> online = onlineCounts();
        Map<String, UserActivityVO> activity = operationLogService.lastActivity(
                result.getRecords().stream().map(SysUser::getId).toList());
        List<AdminUserVO> items = result.getRecords().stream()
                .map(user -> view(user, tenantNames, online, activity))
                .toList();
        return new AdminUserPageVO(items, result.getTotal(), current, size);
    }

    public AdminUserDetailVO detail(String userId) {
        SysUser user = requireUser(userId);
        UserProfile profile = profileMapper.selectByUserIdIgnoreTenant(userId);
        return new AdminUserDetailVO(view(user, tenantNames(), onlineCounts()), profileView(profile, userId));
    }

    public UserAgreementVO userAgreement(String userId) {
        requireUser(userId);
        return agreementService.find(userId);
    }

    @Transactional
    public AdminUserVO updateUser(String userId, AdminUserUpdateDTO request) {
        SysUser user = requireUser(userId);
        String username = clean(request.getUsername());
        if (!USERNAME_PATTERN.matcher(username).matches()) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_USERNAME,
                    "用户名只能包含字母、数字、下划线、点和短横线，长度 3-32 位");
        }
        Long duplicated = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, username)
                .ne(SysUser::getId, userId)
                .and(w -> w.isNull(SysUser::getStatus)
                        .or().ne(SysUser::getStatus, "CANCELLED")));
        if (duplicated != null && duplicated > 0) {
            throw BusinessException.conflict(ErrorCodes.USERNAME_TAKEN, "该用户名已被其他账号占用");
        }
        user.setUsername(username);
        user.setDisplayName(clean(request.getDisplayName()));
        userMapper.updateById(user);

        SysTenant tenant = tenantMapper.selectById(user.getTenantId());
        if (tenant != null) {
            tenant.setName(clean(request.getTenantName()));
            tenantMapper.updateById(tenant);
        }
        return view(user, tenantNames(), onlineCounts());
    }

    @Transactional
    public UserProfileVO saveProfile(String userId, UserProfileDTO request) {
        SysUser user = requireUser(userId);
        UserProfile profile = inTenant(user.getTenantId(), () ->
                profileMapper.selectOne(Wrappers.<UserProfile>lambdaQuery()
                        .eq(UserProfile::getUserId, userId)));
        boolean creating = profile == null;
        if (creating) {
            profile = new UserProfile();
            profile.setTenantId(user.getTenantId());
            profile.setUserId(userId);
        }
        String avatarKey = profile.getAvatarUrl();
        BeanUtils.copyProperties(request, profile);
        profile.setAvatarUrl(avatarKey);
        UserProfile target = profile;
        inTenant(user.getTenantId(), () -> {
            if (creating) {
                profileMapper.insert(target);
            } else {
                profileMapper.updateById(target);
            }
            return null;
        });
        return profileView(target, userId);
    }

    @Transactional
    public UserProfileVO saveContact(String userId, ContactUpdateDTO request) {
        SysUser user = requireUser(userId);
        String phone = clean(request.getPhone());
        String email = clean(request.getEmail());
        if (!phone.isEmpty()) {
            String full = fullPhone(request.getCountryCode(), phone);
            if (!PHONE_PATTERN.matcher(phoneDigits(full)).matches()) {
                throw BusinessException.badRequest(ErrorCodes.INVALID_PHONE, "请输入正确的手机号");
            }
            phone = full;
        }
        if (!email.isEmpty() && !EMAIL_PATTERN.matcher(email).matches()) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_EMAIL, "请输入正确的邮箱地址");
        }
        if (phone.isEmpty() && email.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.CONTACT_REQUIRED,
                    "手机号和邮箱至少保留一项，用于修改密码时验证身份");
        }
        contactService.ensureAvailable(userId, phone, email);

        UserProfile profile = inTenant(user.getTenantId(), () ->
                profileMapper.selectOne(Wrappers.<UserProfile>lambdaQuery()
                        .eq(UserProfile::getUserId, userId)));
        boolean creating = profile == null;
        if (creating) {
            profile = new UserProfile();
            profile.setTenantId(user.getTenantId());
            profile.setUserId(userId);
        }
        profile.setPhone(phone.isEmpty() ? null : phone);
        profile.setEmail(email.isEmpty() ? null : email);
        UserProfile target = profile;
        inTenant(user.getTenantId(), () -> {
            if (creating) {
                profileMapper.insert(target);
            } else {
                profileMapper.updateById(target);
            }
            return null;
        });
        return profileView(target, userId);
    }

    @Transactional
    public UserProfileVO uploadAvatar(String userId, MultipartFile file) {
        SysUser user = requireUser(userId);
        if (file == null || file.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.FILE_REQUIRED, "请选择头像图片");
        }
        if (file.getSize() > AVATAR_MAX_BYTES) {
            throw BusinessException.badRequest(ErrorCodes.FILE_TOO_LARGE, "头像不能超过 5 MB");
        }
        String original = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        int dot = original.lastIndexOf('.');
        String extension = dot < 0 ? "" : original.substring(dot + 1).toLowerCase(Locale.ROOT);
        if (!AVATAR_TYPES.contains(extension)) {
            throw BusinessException.badRequest(ErrorCodes.UNSUPPORTED_FILE_TYPE,
                    "头像仅支持 PNG、JPG、JPEG、WEBP、GIF");
        }
        byte[] content;
        try {
            content = file.getBytes();
        } catch (Exception exception) {
            throw BusinessException.badRequest(ErrorCodes.FILE_UNREADABLE, "无法读取头像文件");
        }
        String key = "avatars/" + user.getTenantId() + "/" + userId
                + "-" + System.currentTimeMillis() + "." + extension;
        objectStorage.put(key, content, contentType(extension));
        fileCleanupScheduler.deleteOnRollback(key);

        UserProfile profile = inTenant(user.getTenantId(), () ->
                profileMapper.selectOne(Wrappers.<UserProfile>lambdaQuery()
                        .eq(UserProfile::getUserId, userId)));
        String previous = profile == null ? null : profile.getAvatarUrl();
        boolean creating = profile == null;
        if (creating) {
            profile = new UserProfile();
            profile.setTenantId(user.getTenantId());
            profile.setUserId(userId);
        }
        profile.setAvatarUrl(key);
        UserProfile target = profile;
        inTenant(user.getTenantId(), () -> {
            if (creating) {
                profileMapper.insert(target);
            } else {
                profileMapper.updateById(target);
            }
            return null;
        });
        if (previous != null && !previous.isBlank() && !previous.equals(key)) {
            fileCleanupScheduler.deleteAfterCommit(previous);
        }
        return profileView(target, userId);
    }

    @Transactional
    public AdminUserVO resetPassword(String userId, AdminPasswordDTO request) {
        com.jobtrack.system.security.PasswordPolicy.validate(request.getNewPassword());
        SysUser user = requireUser(userId);
        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        userMapper.updateById(user);
        // 修改密码后：注销全部登录令牌，并删除 Redis 中的在线状态与令牌信息。
        sessionService.deleteByUser(userId, user.getTenantId());
        // 异步通知其他实例清空该用户的会话缓存，确保重启密码后旧令牌立即失效。
        publisher.publishTokenInvalidate(userId, user.getTenantId(), null);
        return view(user, tenantNames(), onlineCounts());
    }

    @Transactional
    public AdminUserVO updateStatus(String operatorId, String userId, AdminStatusDTO request) {
        SysUser user = requireUser(userId);
        String status = clean(request.getStatus()).toUpperCase(Locale.ROOT);
        if (!STATUSES.contains(status)) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_STATUS, "不支持的用户状态");
        }
        if (operatorId != null && operatorId.equals(userId) && !"NORMAL".equals(status)) {
            throw BusinessException.badRequest(ErrorCodes.CANNOT_CHANGE_SELF_STATUS, "不能封禁或注销当前登录的管理员账号");
        }

        String reason = clean(request.getReason());
        if (reason.length() > 255) {
            throw BusinessException.badRequest(ErrorCodes.REASON_TOO_LONG, "封禁原因不能超过 255 个字符");
        }

        if ("BANNED".equals(status)) {
            String banType = clean(request.getBanType()).toUpperCase(Locale.ROOT);
            if (banType.isEmpty()) {
                banType = "PERMANENT";
            }
            LocalDateTime until = null;
            if ("TEMPORARY".equals(banType)) {
                until = request.getBanUntil();
                if (until == null || !until.isAfter(LocalDateTime.now())) {
                    throw BusinessException.badRequest(ErrorCodes.BAN_UNTIL_REQUIRED,
                            "暂时封禁请选择未来的解封时间");
                }
            } else if (!"PERMANENT".equals(banType)) {
                throw BusinessException.badRequest(ErrorCodes.INVALID_BAN_TYPE, "不支持的封禁类型");
            } else {
                banType = "PERMANENT";
            }
            // 兼容历史数据：账号状态不再保存 BANNED。
            if ("BANNED".equalsIgnoreCase(user.getStatus())) {
                user.setStatus("NORMAL");
                userMapper.updateById(user);
            }
            // 新增封禁记录，并把到期时间同步到 Redis 封禁集合。
            banService.ban(userId, user.getTenantId(), operatorId, banType, until, reason);
            publisher.publishUserBan(new UserBanMessage(userId, true, until));
        } else {
            // 恢复为正常 / 注销：解除有效封禁记录并移出 Redis 集合。
            banService.unban(userId);
            user.setStatus(status);
            userMapper.updateById(user);
            publisher.publishUserBan(new UserBanMessage(userId, false, null));
        }

        // 封禁 / 注销 / 恢复都让旧登录态立即失效。
        sessionService.deleteByUser(userId, user.getTenantId());
        return view(user, tenantNames(), onlineCounts());
    }

    @Transactional
    public void deleteUser(String operatorId, String userId) {
        SysUser user = requireUser(userId);
        if (operatorId != null && operatorId.equals(userId)) {
            throw BusinessException.badRequest(ErrorCodes.CANNOT_DELETE_SELF, "不能删除当前登录的管理员账号");
        }
        if (isLastConsoleHolder(userId)) {
            throw BusinessException.badRequest(ErrorCodes.LAST_ADMIN, "系统至少需要保留一个管理员控制台账号");
        }

        String tenantId = user.getTenantId();
        UserProfile profile = profileMapper.selectByUserIdIgnoreTenant(userId);
        List<String> fileKeys = new ArrayList<>();
        if (profile != null && profile.getAvatarUrl() != null && !profile.getAvatarUrl().isBlank()) {
            fileKeys.add(profile.getAvatarUrl());
        }
        fileKeys.addAll(jdbcTemplate.queryForList(
                "SELECT stored_name FROM resumes WHERE tenant_id = ?", String.class, tenantId));

        // 先清理 Redis 中的授权码缓存与登录会话，再删除数据库。
        accessTokenService.evictUserCache(userId);
        sessionService.deleteByUser(userId, tenantId);
        banService.apply(userId, false, null);

        jdbcTemplate.update("DELETE FROM application_changes WHERE tenant_id = ?", tenantId);
        jdbcTemplate.update("DELETE FROM applications WHERE tenant_id = ?", tenantId);
        jdbcTemplate.update("DELETE FROM deleted_applications WHERE tenant_id = ?", tenantId);
        jdbcTemplate.update("DELETE FROM resumes WHERE tenant_id = ?", tenantId);
        jdbcTemplate.update("DELETE FROM user_resume WHERE user_id = ?", userId);
        jdbcTemplate.update("DELETE FROM tenant_setting WHERE tenant_id = ?", tenantId);
        jdbcTemplate.update("DELETE FROM sys_user_ban WHERE user_id = ?", userId);
        jdbcTemplate.update("DELETE FROM user_agreement WHERE user_id = ?", userId);
        jdbcTemplate.update("DELETE FROM user_profile WHERE user_id = ?", userId);
        jdbcTemplate.update("DELETE FROM access_token_log WHERE user_id = ?", userId);
        jdbcTemplate.update("DELETE FROM access_token WHERE user_id = ?", userId);
        jdbcTemplate.update("DELETE FROM sys_user_permission WHERE user_id = ?", userId);
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", userId);
        Long remaining = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_user WHERE tenant_id = ?", Long.class, tenantId);
        if (remaining == null || remaining == 0) {
            jdbcTemplate.update("DELETE FROM sys_tenant WHERE id = ?", tenantId);
        }
        // 投递列表缓存按租户版本号失效，避免删除后仍读到旧数据。
        cacheService.bumpEpoch();

        for (String key : fileKeys) {
            if (key != null && !key.isBlank()) {
                // 数据库删除事务提交后再清理文件，回滚时保留文件。
                fileCleanupScheduler.deleteAfterCommit(key);
            }
        }
        log.info("管理员已删除用户 {}（租户 {}），清理文件 {} 个", userId, tenantId, fileKeys.size());
    }

    @Override
    @Transactional
    public AdminUserVO disableTwoFactor(String operatorId, String userId) {
        SysUser user = requireUser(userId);
        userMapper.update(null, Wrappers.<SysUser>lambdaUpdate()
                .eq(SysUser::getId, userId)
                .set(SysUser::getTotpSecret, null)
                .set(SysUser::getTotpEnabled, false)
                .set(SysUser::getTotpEnabledAt, null));
        user.setTotpSecret(null);
        user.setTotpEnabled(false);
        user.setTotpEnabledAt(null);
        log.info("管理员 {} 关闭了用户 {} 的二次验证", operatorId, userId);
        return view(user, tenantNames(), onlineCounts());
    }

    @Override
    public PageResult<OAuthSsoSessionVO> ssoSessions(String userId, int page, int pageSize,
                                                     java.util.List<String> clientIds,
                                                     java.util.List<String> scopes,
                                                     String from, String to) {
        requireUser(userId);
        return oauthSsoService.listAllForUser(userId, page, pageSize,
                clientIds, scopes, from, to);
    }

    @Override
    public void logoutSsoSession(String userId, String sessionId) {
        requireUser(userId);
        oauthSsoService.logoutForAdmin(userId, sessionId);
    }

    @Override
    public void deleteSsoSession(String userId, String sessionId) {
        requireUser(userId);
        oauthSsoService.deleteForAdmin(userId, sessionId);
    }

    @Override
    @Transactional
    public int logoutSsoSessionsBatch(String userId, List<String> sessionIds) {
        requireUser(userId);
        return oauthSsoService.logoutBatchForAdmin(userId, sessionIds);
    }

    @Override
    @Transactional
    public int deleteSsoSessionsBatch(String userId, List<String> sessionIds) {
        requireUser(userId);
        return oauthSsoService.deleteBatchForAdmin(userId, sessionIds);
    }

    public List<AccessTokenVO> tokens(String userId) {
        requireUser(userId);
        return accessTokenService.list(userId);
    }

    @Transactional
    public AccessTokenVO createToken(String userId, AccessTokenCreateDTO request) {
        SysUser user = requireUser(userId);
        return accessTokenService.create(user.getTenantId(), userId, request);
    }

    @Transactional
    public AccessTokenVO setTokenEnabled(String userId, String tokenId, boolean enabled) {
        requireUser(userId);
        return accessTokenService.setEnabled(userId, tokenId, enabled);
    }

    @Transactional
    public void deleteToken(String userId, String tokenId) {
        requireUser(userId);
        accessTokenService.delete(userId, tokenId);
    }

    public AccessTokenLogPageVO tokenLogs(String userId, int page, int pageSize,
                                          String name, String result) {
        requireUser(userId);
        return accessTokenService.logs(userId, page, pageSize, name, result);
    }

    public List<OnlineUserVO> onlineUsers() {
        Map<String, List<SessionService.OnlineSession>> grouped = new LinkedHashMap<>();
        for (SessionService.OnlineSession session : sessionService.listSessions()) {
            if (session.info() == null || session.info().getUserId() == null) {
                continue;
            }
            grouped.computeIfAbsent(session.info().getUserId(), key -> new ArrayList<>())
                    .add(session);
        }
        Map<String, String> tenantNames = tenantNames();
        List<OnlineUserVO> result = new ArrayList<>();
        grouped.forEach((userId, sessions) -> {
            SysUser user = userMapper.selectById(userId);
            if (user == null) {
                return;
            }
            SessionInfo info = sessions.get(0).info();
            UserProfile profile = profileMapper.selectByUserIdIgnoreTenant(userId);
            OnlineUserVO view = new OnlineUserVO();
            view.setUserId(userId);
            view.setTenantId(user.getTenantId());
            view.setUsername(user.getUsername());
            view.setDisplayName(user.getDisplayName());
            view.setTenantName(tenantNames.getOrDefault(user.getTenantId(), ""));
            view.setAvatarUrl(profile == null ? null
                    : avatarService.url(userId, profile.getAvatarUrl()));
            view.setSessions(sessions.size());
            view.setRemainingSeconds(sessions.stream()
                    .map(SessionService.OnlineSession::expiresInSeconds)
                    .sorted(Comparator.reverseOrder())
                    .toList());
            // 会话中的用户名以 Redis 快照为准，避免与数据库不一致时显示为空。
            if (view.getUsername() == null) {
                view.setUsername(info.getUsername());
            }
            result.add(view);
        });
        result.sort(Comparator.comparing(OnlineUserVO::getUsername,
                Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));
        return result;
    }

    public int kick(String operatorId, String userId) {
        SysUser user = requireUser(userId);
        if (operatorId != null && operatorId.equals(userId)) {
            throw BusinessException.badRequest(ErrorCodes.CANNOT_KICK_SELF, "不能踢出当前登录的管理员账号");
        }
        int sessions = sessionService.listSessions().stream()
                .filter(item -> item.info() != null && userId.equals(item.info().getUserId()))
                .toList().size();
        // 注销令牌 + 删除 Redis 中的在线状态与令牌信息。
        sessionService.deleteByUser(userId, user.getTenantId());
        return sessions;
    }

    public List<PermissionVO> permissions() {
        return permissionService.listPermissions().stream()
                .map(permission -> new PermissionVO(permission.getId(), permission.getCode(),
                        permission.getName(), permission.getDescription()))
                .toList();
    }

    public List<String> userPermissions(String userId) {
        requireUser(userId);
        return permissionService.permissionsOf(userId);
    }

    @Transactional
    public AdminUserVO grantPermission(String operatorId, String userId, String code) {
        SysUser user = requireUser(userId);
        permissionService.grant(userId, clean(code));
        invalidatePermissionSessions(userId, user.getTenantId());
        return view(user, tenantNames(), onlineCounts());
    }

    @Transactional
    public AdminUserVO revokePermission(String operatorId, String userId, String code) {
        SysUser user = requireUser(userId);
        String normalized = clean(code);
        if (PermissionService.adminConsolePermissions().stream()
                .anyMatch(item -> item.equalsIgnoreCase(normalized))
                && permissionService.has(userId, normalized)
                && countPermissionHolders(normalized) <= 1) {
            throw BusinessException.badRequest(ErrorCodes.LAST_ADMIN, "系统至少需要保留一个管理员控制台账号");
        }
        permissionService.revoke(userId, normalized);
        invalidatePermissionSessions(userId, user.getTenantId());
        return view(user, tenantNames(), onlineCounts());
    }

    /**
     * 权限变更后彻底清理目标用户在 Redis 中的登录态：
     * 在线会话、会话中保存的旧权限快照、在线人数集合、授权码缓存全部删除，
     * 目标用户必须重新登录才能获得新的权限。
     */
    private void invalidatePermissionSessions(String userId, String tenantId) {
        sessionService.deleteByUser(userId, tenantId);
        accessTokenService.evictUserCache(userId);
        log.info("权限变更，已清除用户 {} 的在线状态、权限快照与令牌缓存", userId);
    }

    private boolean isLastConsoleHolder(String userId) {
        return PermissionService.adminConsolePermissions().stream()
                .anyMatch(code -> permissionService.has(userId, code)
                        && countPermissionHolders(code) <= 1);
    }

    private long countPermissionHolders(String code) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(DISTINCT up.user_id) FROM sys_user_permission up "
                        + "JOIN sys_permission p ON p.id = up.permission_id WHERE p.code = ?",
                Long.class, code);
        return count == null ? 0 : count;
    }

    private SysUser requireUser(String userId) {
        if (userId == null) {
            throw BusinessException.badRequest(ErrorCodes.USER_REQUIRED, "请选择用户");
        }
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw BusinessException.notFound(ErrorCodes.USER_NOT_FOUND, "用户不存在");
        }
        return user;
    }

    private AdminUserVO view(SysUser user, Map<String, String> tenantNames,
                             Map<String, Integer> online) {
        return view(user, tenantNames, online, null);
    }

    private AdminUserVO view(SysUser user, Map<String, String> tenantNames,
                             Map<String, Integer> online,
                             Map<String, UserActivityVO> activity) {
        List<String> permissions = permissionService.permissionsOf(user.getId());
        UserProfile profile = profileMapper.selectByUserIdIgnoreTenant(user.getId());
        // 封禁状态、时间与原因统一从封禁记录表读取。
        SysUserBan ban = banService.activeBan(user.getId());
        AdminUserVO view = new AdminUserVO();
        view.setId(user.getId());
        view.setTenantId(user.getTenantId());
        view.setUsername(user.getUsername());
        view.setDisplayName(user.getDisplayName());
        view.setRole(PermissionService.roleOf(permissions));
        view.setStatus(ban != null ? "BANNED" : statusOf(user));
        view.setEnabled(user.getEnabled());
        view.setTotpEnabled(Boolean.TRUE.equals(user.getTotpEnabled()));
        view.setTenantName(tenantNames.getOrDefault(user.getTenantId(), ""));
        view.setAvatarUrl(profile == null ? null
                : avatarService.url(user.getId(), profile.getAvatarUrl()));
        view.setPermissions(permissions);
        int sessions = online.getOrDefault(user.getId(), 0);
        view.setOnline(sessions > 0);
        view.setOnlineSessions(sessions);
        view.setBanType(ban == null ? null : ban.getBanType());
        view.setBanUntil(ban == null ? null : ban.getBanUntil());
        view.setBannedAt(ban == null ? null : ban.getBannedAt());
        view.setBanReason(ban == null ? null : ban.getReason());
        view.setCreatedAt(user.getCreatedAt());
        view.setUpdatedAt(user.getUpdatedAt());
        UserActivityVO last = activity == null
                ? operationLogService.activityOf(user.getId())
                : activity.get(user.getId());
        view.setLastOperationAt(last == null ? null : last.getLastOperationAt());
        view.setLastLoginAt(last == null ? null : last.getLastLoginAt());
        return view;
    }

    private UserProfileVO profileView(UserProfile profile, String userId) {
        if (profile == null) {
            UserProfileVO empty = new UserProfileVO();
            empty.setUserId(userId);
            return empty;
        }
        UserProfileVO view = new UserProfileVO();
        BeanUtils.copyProperties(profile, view);
        view.setAvatarUrl(avatarService.url(userId, profile.getAvatarUrl()));
        return view;
    }

    private Map<String, String> tenantNames() {
        Map<String, String> names = new HashMap<>();
        for (SysTenant tenant : tenantMapper.selectList(null)) {
            names.put(tenant.getId(), tenant.getName());
        }
        return names;
    }

    private Map<String, Integer> onlineCounts() {
        Map<String, Integer> counts = new HashMap<>();
        for (SessionService.OnlineSession session : sessionService.listSessions()) {
            if (session.info() != null && session.info().getUserId() != null) {
                counts.merge(session.info().getUserId(), 1, Integer::sum);
            }
        }
        return counts;
    }

    private <T> T inTenant(String tenantId, Supplier<T> action) {
        String previous = TenantContext.get();
        TenantContext.set(tenantId);
        try {
            return action.get();
        } finally {
            if (previous == null) {
                TenantContext.clear();
            } else {
                TenantContext.set(previous);
            }
        }
    }

    private String statusOf(SysUser user) {
        return user.getStatus() == null || user.getStatus().isBlank()
                ? "NORMAL" : user.getStatus();
    }

    private String contentType(String extension) {
        return switch (extension) {
            case "png" -> "image/png";
            case "gif" -> "image/gif";
            case "webp" -> "image/webp";
            default -> "image/jpeg";
        };
    }

    private String clean(String value) {
        return value == null ? "" : value.trim();
    }

    private String fullPhone(String countryCode, String phone) {
        String code = clean(countryCode);
        if (code.isEmpty()) {
            return phone;
        }
        if (!code.startsWith("+")) {
            code = "+" + code;
        }
        String value = phone.replaceAll("[\\s-]", "");
        if (code.length() > 1 && value.startsWith(code)) {
            value = value.substring(code.length());
        }
        return code + value;
    }

    private String phoneDigits(String value) {
        return value == null ? "" : value.replaceAll("[^0-9]", "");
    }
}
