package com.jobtrack.system.service.impl;

import com.jobtrack.system.service.PermissionService;
import com.jobtrack.system.service.AuthService;
import com.jobtrack.system.service.BanService;
import com.jobtrack.system.service.CaptchaService;
import com.jobtrack.system.service.AvatarService;
import com.jobtrack.system.service.CacheService;
import com.jobtrack.system.service.MaintenanceService;
import com.jobtrack.system.service.TwoFactorService;
import com.jobtrack.system.service.UserAgreementService;
import com.jobtrack.system.config.AppProperties;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
import com.jobtrack.system.pojo.vo.AuthVO;
import com.jobtrack.system.pojo.dto.ChangePasswordDTO;
import com.jobtrack.system.pojo.dto.ForgotPasswordResetDTO;
import com.jobtrack.system.pojo.dto.ForgotPasswordVerifyDTO;
import com.jobtrack.system.pojo.dto.LoginDTO;
import com.jobtrack.system.pojo.dto.LoginTotpDTO;
import com.jobtrack.system.pojo.vo.OnlineStatusVO;
import com.jobtrack.system.pojo.dto.ProfileDTO;
import com.jobtrack.system.pojo.dto.RegisterDTO;
import com.jobtrack.system.pojo.vo.UserVO;
import com.jobtrack.system.pojo.po.SysTenant;
import com.jobtrack.system.pojo.po.SysUser;
import com.jobtrack.system.pojo.po.SysUserBan;
import com.jobtrack.system.pojo.po.UserProfile;
import com.jobtrack.system.mapper.UserProfileMapper;

import com.jobtrack.system.mapper.SysTenantMapper;
import com.jobtrack.system.mapper.SysUserMapper;
import com.jobtrack.system.security.AuthPrincipal;
import com.jobtrack.system.security.JwtService;
import com.jobtrack.system.security.LoginAttemptService;
import com.jobtrack.system.security.PasswordPolicy;
import com.jobtrack.system.security.SessionInfo;
import com.jobtrack.system.security.SessionService;
import com.jobtrack.system.messaging.AsyncTaskPublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private static final String INVALID_CREDENTIALS_MESSAGE = "用户名或密码错误";
    private static final String CONTACT_TAKEN_MESSAGE =
            "当前手机号/邮箱已存在，请更换其他的手机号/邮箱或者直接登录";
    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[A-Za-z0-9_.-]{3,32}$");
    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?"
                    + "(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)+$");
    private static final Pattern PHONE_PATTERN = Pattern.compile("^[0-9]{6,15}$");

    private final SysUserMapper userMapper;
    private final SysTenantMapper tenantMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final SessionService sessionService;
    private final CaptchaService captchaService;
    private final UserProfileMapper profileMapper;
    private final UserAgreementService agreementService;
    private final AvatarService avatarService;
    private final PermissionService permissionService;
    private final BanService banService;
    private final TwoFactorService twoFactorService;
    private final CacheService cacheService;
    private final AsyncTaskPublisher publisher;
    private final AppProperties appProperties;
    private final MaintenanceService maintenanceService;
    private final LoginAttemptService loginAttemptService;

    private static final int MFA_MAX_ATTEMPTS = 5;
    private static final String MFA_USED_PREFIX = "mfa:used:";
    private static final String MFA_FAIL_PREFIX = "mfa:fail:";
    private static final String MFA_TOTP_USED_PREFIX = "mfa:totp:used:";

    public AuthVO login(LoginDTO request) {
        captchaService.verify(request.getCaptchaId(), request.getCaptchaCode());
        String username = normalizeUsername(request.getUsername());
        // 同一账号连续密码错误达到阈值后临时锁定（Redis 多实例共享）。
        loginAttemptService.checkNotLocked(username);
        // 查询用户时直接排除已注销账号：注销账号视同不存在（返回用户名或密码错误）。
        // 唯一性改为逻辑判断后可能存在注销+新注册同名行，取第一条有效记录。
        SysUser user = userMapper.selectOne(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, username)
                .and(w -> w.isNull(SysUser::getStatus)
                        .or().ne(SysUser::getStatus, "CANCELLED"))
                .orderByAsc(SysUser::getId)
                .last("LIMIT 1"));
        if (user == null || !passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            loginAttemptService.recordFailure(username);
            throw BusinessException.unauthorized(ErrorCodes.INVALID_CREDENTIALS, INVALID_CREDENTIALS_MESSAGE);
        }
        loginAttemptService.reset(username);
        if (!Boolean.TRUE.equals(user.getEnabled())) {
            throw BusinessException.forbidden(ErrorCodes.ACCOUNT_DISABLED, "该账号已被停用");
        }
        // 封禁集合优先：永久封禁或暂时封禁未到期时，登录直接拒绝并提示解封时间。
        if (banService.isBanned(user)) {
            throw BusinessException.forbidden(ErrorCodes.ACCOUNT_BANNED, banService.message(user));
        }
        // 兼容历史数据：封禁状态已迁移到封禁记录表，账号状态只保留正常 / 注销。
        if ("BANNED".equalsIgnoreCase(user.getStatus())) {
            user.setStatus("NORMAL");
            userMapper.updateById(user);
        }
        // 系统维护：管理员权限与 TESTER 测试员可正常登录，其余账号一律拒绝。
        if (!maintenanceService.isExempt(permissionService.permissionsOf(user.getId()))) {
            maintenanceService.requireAvailable();
        }
        // 第一因子（密码）通过后不能直接签发令牌：已开启二次验证的账号
        // 只拿到 5 分钟有效的 mfaTicket，必须再通过 TOTP 校验。
        if (Boolean.TRUE.equals(user.getTotpEnabled())) {
            JwtService.MfaTicket ticket = jwtService.issueMfaTicket(user);
            AuthVO challenge = new AuthVO();
            challenge.setMfaRequired(true);
            challenge.setMfaTicket(ticket.token());
            challenge.setMfaExpiresAt(ticket.expiresAt());
            return challenge;
        }
        return session(user);
    }

    /**
     * 登录第二步：密码已经通过，校验 TOTP 动态验证码后正式建立会话并签发 JWT。
     */
    public AuthVO loginTotp(LoginTotpDTO request) {
        JwtService.ParsedMfaTicket ticket;
        try {
            ticket = jwtService.parseMfaTicket(request.getTicket());
        } catch (JwtService.MfaTicketExpiredException exception) {
            throw BusinessException.badRequest(ErrorCodes.MFA_TICKET_EXPIRED,
                    "验证已过期，请重新输入用户名和密码");
        } catch (IllegalArgumentException exception) {
            throw BusinessException.badRequest(ErrorCodes.MFA_TICKET_INVALID,
                    "验证票据无效，请重新登录");
        }
        String usedKey = MFA_USED_PREFIX + ticket.ticketId();
        if (cacheService.getString(usedKey) != null) {
            throw BusinessException.badRequest(ErrorCodes.MFA_TICKET_USED,
                    "该验证票据已使用，请重新登录");
        }
        String failKey = MFA_FAIL_PREFIX + ticket.ticketId();
        int failures = failureCount(failKey);
        if (failures >= MFA_MAX_ATTEMPTS) {
            throw BusinessException.badRequest(ErrorCodes.MFA_TOO_MANY_ATTEMPTS,
                    "动态验证码错误次数过多，请重新登录");
        }
        SysUser user = userMapper.selectById(ticket.userId());
        if (user == null || !Boolean.TRUE.equals(user.getEnabled())) {
            throw BusinessException.unauthorized(ErrorCodes.USER_NOT_FOUND, "账号不存在或已被停用");
        }
        if (banService.isBanned(user)) {
            throw BusinessException.forbidden(ErrorCodes.ACCOUNT_BANNED, banService.message(user));
        }
        if (!Boolean.TRUE.equals(user.getTotpEnabled())) {
            throw BusinessException.badRequest(ErrorCodes.TOTP_NOT_ENABLED,
                    "该账号未开启二次验证，请重新登录");
        }
        // 两步验证之间如果开启维护，同样按维护规则拦截（管理员 / TESTER 除外）。
        if (!maintenanceService.isExempt(permissionService.permissionsOf(user.getId()))) {
            maintenanceService.requireAvailable();
        }
        long timeStep = twoFactorService.verifyLoginCode(user, request.getCode());
        if (timeStep < 0) {
            int next = failures + 1;
            cacheService.putString(failKey, String.valueOf(next),
                    Duration.ofMinutes(jwtService.mfaTicketMinutes()));
            if (next >= MFA_MAX_ATTEMPTS) {
                // 达到上限后票据作废：即使之后输入正确验证码也必须重新走登录流程。
                cacheService.putString(usedKey, "1", Duration.ofMinutes(jwtService.mfaTicketMinutes()));
                throw BusinessException.badRequest(ErrorCodes.MFA_TOO_MANY_ATTEMPTS,
                        "动态验证码错误次数过多，请重新登录");
            }
            throw BusinessException.badRequest(ErrorCodes.INVALID_TOTP_CODE,
                    "动态验证码不正确，请确认认证器时间后重试");
        }
        // 动态验证码一次性使用：验证通过后立刻按“用户 + 时间步”原子消费，
        // 同一验证码在有效期内不能再次登录。保留 2 分钟覆盖前后时间窗口。
        String usedCodeKey = MFA_TOTP_USED_PREFIX + user.getId() + ":" + timeStep;
        if (!cacheService.putIfAbsent(usedCodeKey, "1", Duration.ofMinutes(2))) {
            throw BusinessException.badRequest(ErrorCodes.TOTP_CODE_USED,
                    "该动态验证码已使用，请等待认证器显示下一个验证码");
        }
        // 成功一次后票据立即作废，避免同一票据重复换取多个 JWT。
        cacheService.putString(usedKey, "1", Duration.ofMinutes(jwtService.mfaTicketMinutes()));
        cacheService.evict(failKey);
        return session(user);
    }

    private int failureCount(String key) {
        String value = cacheService.getString(key);
        if (value == null || value.isBlank()) {
            return 0;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            return 0;
        }
    }

    @Transactional
    public AuthVO register(RegisterDTO request) {
        captchaService.verify(request.getCaptchaId(), request.getCaptchaCode());
        // 维护期间不开放注册：新账号必然是普通用户，无法登录。
        maintenanceService.requireAvailable();
        if (!Boolean.TRUE.equals(request.getAgreementAccepted())) {
            throw BusinessException.badRequest(ErrorCodes.AGREEMENT_REQUIRED, "请先阅读并同意用户协议");
        }
        String contactType = clean(request.getContactType()).toLowerCase(Locale.ROOT);
        String phone = clean(request.getPhone());
        String email = clean(request.getEmail());
        if ("phone".equals(contactType)) {
            email = "";
        } else if ("email".equals(contactType)) {
            phone = "";
        } else if (!contactType.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_CONTACT_TYPE, "不支持的联系方式类型");
        }
        if (phone.isEmpty() && email.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.CONTACT_REQUIRED, "请选择手机号或邮箱其中一种");
        }
        if (!phone.isEmpty()
                && !PHONE_PATTERN.matcher(phoneDigits(fullPhone(request.getCountryCode(), phone))).matches()) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_PHONE, "请输入正确的手机号");
        }
        if (!email.isEmpty() && !EMAIL_PATTERN.matcher(email).matches()) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_EMAIL, "请输入正确的邮箱地址");
        }
        if (request.getPassword() == null
                || !request.getPassword().equals(request.getConfirmPassword())) {
            throw BusinessException.badRequest(ErrorCodes.PASSWORD_MISMATCH, "两次输入的密码不一致");
        }
        PasswordPolicy.validate(request.getPassword());
        String username = normalizeUsername(request.getUsername());
        if (!USERNAME_PATTERN.matcher(username).matches()) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_USERNAME,
                    "用户名只能包含字母、数字、下划线、点和短横线，长度 3-32 位");
        }
        // 管理员用户名保留给初始化器创建的账号，禁止普通用户注册。
        String reservedAdmin = normalizeUsername(appProperties.getAdmin().getUsername());
        if (!reservedAdmin.isEmpty() && reservedAdmin.equalsIgnoreCase(username)) {
            throw BusinessException.conflict(ErrorCodes.USERNAME_RESERVED,
                    "该用户名为系统保留的管理员用户名，请更换其他用户名");
        }
        // 用户名唯一性逻辑判断：已注销账号的用户名允许被重新注册。
        Long existing = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, username)
                .and(w -> w.isNull(SysUser::getStatus)
                        .or().ne(SysUser::getStatus, "CANCELLED")));
        if (existing != null && existing > 0) {
            throw BusinessException.conflict(ErrorCodes.USERNAME_TAKEN,
                    "该用户名已被占用，请更换其他用户名或者直接登录");
        }
        // 已注销账号占用的手机号/邮箱允许被重新注册，这里只检查未注销账号。
        for (UserProfile saved : profileMapper.selectActiveContactsIgnoreTenant()) {
            if (!phone.isEmpty() && samePhone(fullPhone(request.getCountryCode(), phone), saved.getPhone())) {
                throw BusinessException.conflict(ErrorCodes.CONTACT_TAKEN, CONTACT_TAKEN_MESSAGE);
            }
            if (!email.isEmpty() && saved.getEmail() != null
                    && email.equalsIgnoreCase(saved.getEmail().trim())) {
                throw BusinessException.conflict(ErrorCodes.CONTACT_TAKEN, CONTACT_TAKEN_MESSAGE);
            }
        }

        String tenantName = clean(request.getTenantName());
        if (tenantName.isEmpty()) {
            tenantName = username + " 的工作区";
        }
        if (tenantName.length() > 64) {
            throw BusinessException.badRequest(ErrorCodes.TENANT_NAME_TOO_LONG, "工作区名称过长");
        }

        SysTenant tenant = new SysTenant();
        tenant.setCode("ws-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12));
        tenant.setName(tenantName);
        tenantMapper.insert(tenant);

        SysUser user = new SysUser();
        user.setTenantId(tenant.getId());
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        user.setDisplayName(clean(request.getDisplayName()).isEmpty()
                ? username : clean(request.getDisplayName()));
        user.setRole("USER");
        user.setEnabled(true);
        userMapper.insert(user);
        // 普通用户权限写入用户权限对应表。
        permissionService.grant(user.getId(), "USER");
        // 注册成功即记录该用户已同意协议，并保留签署语言与时区。
        agreementService.recordRegistration(tenant.getId(), user.getId(),
                user.getDisplayName(), request.getAgreementLanguage(),
                request.getAgreementTimezone());

        UserProfile profile = new UserProfile();
        profile.setTenantId(tenant.getId());
        profile.setUserId(user.getId());
        profile.setPhone(phone.isEmpty() ? null : fullPhone(request.getCountryCode(), phone));
        profile.setEmail(email.isEmpty() ? null : email);
        profileMapper.insert(profile);

        return session(user, tenant);
    }

    public UserVO me(AuthPrincipal principal) {
        SysUser user = userMapper.selectById(principal.id());
        if (user == null) {
            throw BusinessException.unauthorized(ErrorCodes.USER_NOT_FOUND, "账号不存在");
        }
        return view(user);
    }

    @Transactional
    public UserVO updateProfile(AuthPrincipal principal, ProfileDTO request) {
        SysUser user = userMapper.selectById(principal.id());
        if (user == null) {
            throw BusinessException.unauthorized(ErrorCodes.USER_NOT_FOUND, "账号不存在");
        }
        user.setDisplayName(request.getDisplayName().trim());
        userMapper.updateById(user);
        return view(user);
    }

    @Transactional
    public void changePassword(AuthPrincipal principal, ChangePasswordDTO request) {
        SysUser user = userMapper.selectById(principal.id());
        if (user == null) {
            throw BusinessException.unauthorized(ErrorCodes.USER_NOT_FOUND, "账号不存在");
        }
        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPasswordHash())) {
            // 当前密码错误属于输入校验失败，不能返回 401，否则前端会误判为登录失效。
            throw BusinessException.badRequest(ErrorCodes.INVALID_PASSWORD, "当前密码不正确");
        }
        if (request.getConfirmPassword() == null
                || !request.getNewPassword().equals(request.getConfirmPassword())) {
            throw BusinessException.badRequest(ErrorCodes.PASSWORD_MISMATCH, "两次输入的新密码不一致");
        }
        if (request.getCurrentPassword().equals(request.getNewPassword())) {
            throw BusinessException.badRequest(ErrorCodes.SAME_PASSWORD, "新密码不能与当前密码相同");
        }
        PasswordPolicy.validate(request.getNewPassword());
        UserProfile profile = profileMapper.selectByUserIdIgnoreTenant(principal.id());
        String storedPhone = profile == null ? "" : clean(profile.getPhone());
        String storedEmail = profile == null ? "" : clean(profile.getEmail());
        if (storedPhone.isEmpty() && storedEmail.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.CONTACT_NOT_SET,
                    "请先在账号与安全中设置手机号或邮箱");
        }
        String contactType = clean(request.getContactType()).toLowerCase(Locale.ROOT);
        String contact = clean(request.getContact());
        if (contact.isEmpty()) {
            String message = "email".equals(contactType) ? "请输入邮箱"
                    : "phone".equals(contactType) ? "请输入手机号" : "请输入手机号或邮箱";
            throw BusinessException.badRequest(ErrorCodes.CONTACT_REQUIRED, message);
        }
        if ("phone".equals(contactType)) {
            String contactPhone = phoneDigits(contact);
            if (!PHONE_PATTERN.matcher(contactPhone).matches()) {
                throw BusinessException.badRequest(ErrorCodes.INVALID_PHONE, "请输入正确的手机号");
            }
            String storedPhoneDigits = phoneDigits(storedPhone);
            // 兼容历史数据：账号里可能没有保存国家区号，只保存了本地号码。
            boolean matched = !storedPhoneDigits.isEmpty()
                    && (contactPhone.equals(storedPhoneDigits)
                    || storedPhoneDigits.endsWith(contactPhone)
                    || contactPhone.endsWith(storedPhoneDigits));
            if (!matched) {
                throw BusinessException.badRequest(ErrorCodes.CONTACT_MISMATCH, "手机号与账号不符");
            }
        } else if ("email".equals(contactType)) {
            if (!EMAIL_PATTERN.matcher(contact).matches()) {
                throw BusinessException.badRequest(ErrorCodes.INVALID_EMAIL, "请输入正确的邮箱地址");
            }
            if (storedEmail.isEmpty() || !contact.equalsIgnoreCase(storedEmail)) {
                throw BusinessException.badRequest(ErrorCodes.CONTACT_MISMATCH, "邮箱与账号不符");
            }
        } else if (!contactType.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_CONTACT_TYPE, "不支持的联系方式类型");
        } else {
            // 兼容旧客户端：未传类型时按手机号或邮箱自动识别。
            boolean emailMatched = !storedEmail.isEmpty() && contact.equalsIgnoreCase(storedEmail);
            String contactPhone = normalizePhone(contact);
            String storedPhoneDigits = normalizePhone(storedPhone);
            boolean phoneMatched = contactPhone.length() >= 7 && !storedPhoneDigits.isEmpty()
                    && (contactPhone.equals(storedPhoneDigits)
                    || storedPhoneDigits.endsWith(contactPhone)
                    || contactPhone.endsWith(storedPhoneDigits));
            if (!emailMatched && !phoneMatched) {
                throw BusinessException.badRequest(ErrorCodes.CONTACT_MISMATCH,
                        "手机号或邮箱与账号不符");
            }
        }
        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        userMapper.updateById(user);
        // 修改密码后让所有旧会话立即失效。
        sessionService.deleteByUser(principal.id(), principal.tenantId());
    }

    /** 忘记密码第一步：验证用户名与保留的手机号/邮箱，验证方式与修改密码一致。 */
    public void forgotPasswordVerify(ForgotPasswordVerifyDTO request) {
        SysUser user = findUserForForgotPassword(request.getUsername());
        verifyForgotContact(user, request.getContactType(), request.getContact());
    }

    @Transactional
    public void forgotPasswordReset(ForgotPasswordResetDTO request) {
        SysUser user = findUserForForgotPassword(request.getUsername());
        verifyForgotContact(user, request.getContactType(), request.getContact());
        if (request.getNewPassword() == null
                || !request.getNewPassword().equals(request.getConfirmPassword())) {
            throw BusinessException.badRequest(ErrorCodes.PASSWORD_MISMATCH, "两次输入的密码不一致");
        }
        PasswordPolicy.validate(request.getNewPassword());
        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        userMapper.updateById(user);
        // 先同步删除本机会话，立即生效；再发送异步消息清理其他实例的会话缓存。
        // 不再依赖消息是否成功投递，避免重置密码后旧令牌仍可短暂使用。
        sessionService.deleteByUser(user.getId(), user.getTenantId());
        publisher.publishTokenInvalidate(user.getId(), user.getTenantId(), null);
    }

    private SysUser findUserForForgotPassword(String rawUsername) {
        String username = normalizeUsername(rawUsername);
        // 排除已注销账号：注销账号视同不存在，其用户名/联系方式可被重新注册。
        SysUser user = userMapper.selectOne(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, username)
                .and(w -> w.isNull(SysUser::getStatus)
                        .or().ne(SysUser::getStatus, "CANCELLED"))
                .orderByAsc(SysUser::getId)
                .last("LIMIT 1"));
        if (user == null) {
            throw BusinessException.badRequest(ErrorCodes.USER_NOT_FOUND, "用户名不存在");
        }
        if (banService.isBanned(user)) {
            throw BusinessException.forbidden(ErrorCodes.ACCOUNT_BANNED, banService.message(user));
        }
        return user;
    }

    private void verifyForgotContact(SysUser user, String contactType, String contact) {
        UserProfile profile = profileMapper.selectByUserIdIgnoreTenant(user.getId());
        String storedPhone = profile == null ? "" : clean(profile.getPhone());
        String storedEmail = profile == null ? "" : clean(profile.getEmail());
        if (storedPhone.isEmpty() && storedEmail.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.CONTACT_NOT_SET,
                    "该账号未设置手机号或邮箱，无法自助找回密码");
        }
        String type = clean(contactType).toLowerCase(Locale.ROOT);
        String value = clean(contact);
        if (value.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.CONTACT_REQUIRED, "请输入手机号或邮箱");
        }
        if ("phone".equals(type)) {
            String contactPhone = phoneDigits(value);
            if (!PHONE_PATTERN.matcher(contactPhone).matches()) {
                throw BusinessException.badRequest(ErrorCodes.INVALID_PHONE, "请输入正确的手机号");
            }
            if (!samePhone(value, storedPhone)) {
                throw BusinessException.badRequest(ErrorCodes.CONTACT_MISMATCH, "手机号与账号不符");
            }
        } else if ("email".equals(type)) {
            if (!EMAIL_PATTERN.matcher(value).matches()) {
                throw BusinessException.badRequest(ErrorCodes.INVALID_EMAIL, "请输入正确的邮箱地址");
            }
            if (storedEmail.isEmpty() || !value.equalsIgnoreCase(storedEmail)) {
                throw BusinessException.badRequest(ErrorCodes.CONTACT_MISMATCH, "邮箱与账号不符");
            }
        } else {
            // 未传类型时按手机号或邮箱自动识别。
            boolean emailMatched = !storedEmail.isEmpty() && value.equalsIgnoreCase(storedEmail);
            boolean phoneMatched = samePhone(value, storedPhone);
            if (!emailMatched && !phoneMatched) {
                throw BusinessException.badRequest(ErrorCodes.CONTACT_MISMATCH,
                        "手机号或邮箱与账号不符");
            }
        }
    }

    public void logout(AuthPrincipal principal) {
        // 退出登录必须同步删除 Redis 会话：先本地失效，再广播异步清理消息。
        // 这样即使消息延迟或丢失，旧令牌也不会再被接受。
        sessionService.delete(principal.sessionId());
        publisher.publishTokenInvalidate(null, principal.tenantId(), principal.sessionId());
    }

    public OnlineStatusVO online(AuthPrincipal principal) {
        return new OnlineStatusVO(sessionService.mode(),
                sessionService.countOnline(principal.tenantId()), true);
    }

    private AuthVO session(SysUser user) {
        SysTenant tenant = tenantMapper.selectById(user.getTenantId());
        return session(user, tenant);
    }

    private AuthVO session(SysUser user, SysTenant tenant) {
        Duration ttl = Duration.ofHours(jwtService.ttlHours());
        // 登录通过后，从数据库查询权限，与令牌一起写入 Redis（过期时间与令牌一致）。
        List<String> permissions = permissionService.permissionsOf(user.getId());
        if (permissions.isEmpty()) {
            // 兼容旧数据：权限对应表缺失时按 role 兜底授予普通用户权限。
            permissionService.grant(user.getId(), "USER".equalsIgnoreCase(user.getRole())
                    ? "USER" : user.getRole());
            permissions = permissionService.permissionsOf(user.getId());
        }
        String role = PermissionService.roleOf(permissions);
        SessionInfo info = new SessionInfo(user.getId(), user.getTenantId(),
                user.getUsername(), user.getDisplayName(), role, permissions);
        String sessionId = sessionService.create(info, ttl);
        JwtService.IssuedToken issued = jwtService.issue(user, sessionId);
        return new AuthVO(issued.token(), issued.expiresAt(), view(user, tenant));
    }

    private UserVO view(SysUser user) {
        return view(user, tenantMapper.selectById(user.getTenantId()));
    }

    private UserVO view(SysUser user, SysTenant tenant) {
        // 登录时还没有 TenantContext，按 user_id 直接查询。
        UserProfile profile = profileMapper.selectByUserIdIgnoreTenant(user.getId());
        String avatarUrl = profile == null ? null
                : avatarService.url(user.getId(), profile.getAvatarUrl());
        List<String> permissions = permissionService.permissionsOf(user.getId());
        // 封禁状态、时间与原因统一从封禁记录表读取。
        SysUserBan ban = banService.activeBan(user.getId());
        return new UserVO(user.getId(), user.getTenantId(), user.getUsername(),
                user.getDisplayName(), PermissionService.roleOf(permissions),
                ban != null ? "BANNED" : statusOf(user),
                tenant == null ? "" : tenant.getName(), avatarUrl,
                permissions, user.getEnabled(),
                ban == null ? null : ban.getBanType(),
                ban == null ? null : ban.getBanUntil(),
                ban == null ? null : ban.getBannedAt(),
                ban == null ? null : ban.getReason(),
                user.getCreatedAt());
    }

    /** 空状态按正常处理，兼容历史数据。 */
    private String statusOf(SysUser user) {
        return user.getStatus() == null || user.getStatus().isBlank()
                ? "NORMAL" : user.getStatus();
    }

    private String normalizeUsername(String value) {
        return value == null ? "" : value.trim();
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
        // 用户把带区号的完整号码填进了手机号输入框：去掉与所选区号重复的部分，
        // 保证入库/查询的都是「区号 + 本地号码」各一份的完整号码。
        if (code.length() > 1 && value.startsWith(code)) {
            value = value.substring(code.length());
        }
        return code + value;
    }

    private String normalizePhone(String value) {
        return value == null ? "" : value.replaceAll("[^0-9+]", "");
    }

    private String phoneDigits(String value) {
        return normalizePhone(value).replace("+", "");
    }

    /** 兼容账号中只保存本地号码、没有国家区号的历史数据。 */
    private boolean samePhone(String left, String right) {
        String a = phoneDigits(left);
        String b = phoneDigits(right);
        if (a.isEmpty() || b.isEmpty()) {
            return false;
        }
        return a.equals(b)
                || (a.length() >= 7 && b.length() >= 7
                && (a.endsWith(b) || b.endsWith(a)));
    }
}
