package com.jobtrack.system.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
import com.jobtrack.system.pojo.po.SysUser;
import com.jobtrack.system.pojo.vo.TwoFactorSetupVO;
import com.jobtrack.system.pojo.vo.TwoFactorStatusVO;
import com.jobtrack.system.mapper.SysUserMapper;
import com.jobtrack.system.security.AuthPrincipal;
import com.jobtrack.system.security.TotpSecretCipher;
import com.jobtrack.system.service.TotpService;
import com.jobtrack.system.service.TwoFactorService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 二次验证设置：密钥加密落库，只有输入过一次正确验证码后才真正开启。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TwoFactorServiceImpl implements TwoFactorService {

    private static final String ISSUER = "ResumeTrail";

    private final SysUserMapper userMapper;
    private final TotpService totpService;
    private final TotpSecretCipher secretCipher;
    private final PasswordEncoder passwordEncoder;

    @Override
    public TwoFactorStatusVO status(AuthPrincipal principal) {
        SysUser user = requireUser(principal.id());
        return new TwoFactorStatusVO(Boolean.TRUE.equals(user.getTotpEnabled()),
                user.getTotpEnabledAt(), hasText(user.getTotpSecret()));
    }

    @Override
    @Transactional
    public TwoFactorSetupVO setup(AuthPrincipal principal, String password) {
        SysUser user = requireUser(principal.id());
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_PASSWORD, "密码不正确");
        }
        if (Boolean.TRUE.equals(user.getTotpEnabled())) {
            throw BusinessException.conflict(ErrorCodes.TOTP_ALREADY_ENABLED,
                    "二次验证已开启，如需重新绑定请先关闭后再设置");
        }
        String secret = totpService.generateSecret();
        user.setTotpSecret(secretCipher.encrypt(secret));
        user.setTotpEnabled(false);
        userMapper.updateById(user);

        String account = user.getUsername();
        String otpauthUrl = totpService.otpauthUrl(ISSUER, account, secret);
        return new TwoFactorSetupVO(secret, otpauthUrl, ISSUER + ":" + account);
    }

    @Override
    @Transactional
    public TwoFactorStatusVO enable(AuthPrincipal principal, String code) {
        SysUser user = requireUser(principal.id());
        if (Boolean.TRUE.equals(user.getTotpEnabled())) {
            throw BusinessException.conflict(ErrorCodes.TOTP_ALREADY_ENABLED, "二次验证已开启");
        }
        String secret = decryptSecret(user);
        if (secret == null) {
            throw BusinessException.badRequest(ErrorCodes.TOTP_SETUP_REQUIRED,
                    "请先生成二次验证密钥");
        }
        if (!totpService.verify(secret, code)) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_TOTP_CODE,
                    "动态验证码不正确，请确认认证器时间后重试");
        }
        user.setTotpEnabled(true);
        user.setTotpEnabledAt(LocalDateTime.now());
        userMapper.updateById(user);
        log.info("用户 {} 已开启二次验证", user.getUsername());
        return status(principal);
    }

    @Override
    @Transactional
    public TwoFactorStatusVO disable(AuthPrincipal principal, String code) {
        SysUser user = requireUser(principal.id());
        if (!Boolean.TRUE.equals(user.getTotpEnabled())) {
            throw BusinessException.badRequest(ErrorCodes.TOTP_NOT_ENABLED, "二次验证尚未开启");
        }
        String secret = decryptSecret(user);
        if (!totpService.verify(secret, code)) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_TOTP_CODE,
                    "动态验证码不正确，请确认认证器时间后重试");
        }
        // updateById 会忽略 null 字段，关闭时必须显式清空密钥与开启时间。
        userMapper.update(null, Wrappers.<SysUser>lambdaUpdate()
                .eq(SysUser::getId, user.getId())
                .set(SysUser::getTotpSecret, null)
                .set(SysUser::getTotpEnabled, false)
                .set(SysUser::getTotpEnabledAt, null));
        log.info("用户 {} 已关闭二次验证", user.getUsername());
        return new TwoFactorStatusVO(false, null, false);
    }

    @Override
    public boolean test(AuthPrincipal principal, String code) {
        SysUser user = requireUser(principal.id());
        String secret = decryptSecret(user);
        if (secret == null) {
            throw BusinessException.badRequest(ErrorCodes.TOTP_SETUP_REQUIRED,
                    "请先生成二次验证密钥");
        }
        if (!totpService.verify(secret, code)) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_TOTP_CODE,
                    "动态验证码不正确，请确认认证器时间后重试");
        }
        return true;
    }

    @Override
    public long verifyLoginCode(SysUser user, String code) {
        if (user == null || !Boolean.TRUE.equals(user.getTotpEnabled())) {
            return -1L;
        }
        return totpService.matchedTimeStep(decryptSecret(user), code);
    }

    private SysUser requireUser(String userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw BusinessException.unauthorized(ErrorCodes.USER_NOT_FOUND, "账号不存在");
        }
        return user;
    }

    private String decryptSecret(SysUser user) {
        if (!hasText(user.getTotpSecret())) {
            return null;
        }
        try {
            return secretCipher.decrypt(user.getTotpSecret());
        } catch (IllegalStateException exception) {
            // 主密钥变更或数据损坏时不要静默放行，明确提示重新绑定。
            log.warn("用户 {} 的二次验证密钥无法解密: {}", user.getUsername(), exception.getMessage());
            throw BusinessException.badRequest(ErrorCodes.TOTP_SECRET_INVALID,
                    "二次验证密钥不可用，请联系管理员重置后重新绑定");
        }
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
