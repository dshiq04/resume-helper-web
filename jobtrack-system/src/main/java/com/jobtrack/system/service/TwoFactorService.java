package com.jobtrack.system.service;

import com.jobtrack.system.pojo.po.SysUser;
import com.jobtrack.system.pojo.vo.TwoFactorSetupVO;
import com.jobtrack.system.pojo.vo.TwoFactorStatusVO;
import com.jobtrack.system.security.AuthPrincipal;

/**
 * 账号二次验证（TOTP / 2FA）设置与校验。
 */
public interface TwoFactorService {

    /** 查询当前账号的二次验证状态。 */
    TwoFactorStatusVO status(AuthPrincipal principal);

    /** 校验当前登录密码后生成新的密钥与二维码；已开启时拒绝重新设置。 */
    TwoFactorSetupVO setup(AuthPrincipal principal, String password);

    /** 输入一次有效验证码后正式开启二次验证。 */
    TwoFactorStatusVO enable(AuthPrincipal principal, String code);

    /** 输入当前有效验证码后关闭二次验证并清除密钥。 */
    TwoFactorStatusVO disable(AuthPrincipal principal, String code);

    /** 仅测试验证码，不改变开启/关闭状态。 */
    boolean test(AuthPrincipal principal, String code);

    /** 登录第二步校验：使用账号已保存的密钥验证动态验证码，返回命中的时间步；失败返回 -1。 */
    long verifyLoginCode(SysUser user, String code);
}
