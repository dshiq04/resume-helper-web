package com.jobtrack.system.controller;

import com.jobtrack.common.api.Result;
import com.jobtrack.system.pojo.dto.EncryptedFormDTO;
import com.jobtrack.system.pojo.dto.TwoFactorCodeDTO;
import com.jobtrack.system.pojo.dto.TwoFactorSetupDTO;
import com.jobtrack.system.pojo.vo.TwoFactorSetupVO;
import com.jobtrack.system.pojo.vo.TwoFactorStatusVO;
import com.jobtrack.system.security.FormCryptoService;
import com.jobtrack.system.security.SecurityUtils;
import com.jobtrack.system.service.TwoFactorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 二次验证（2FA / TOTP）设置接口。
 *
 * <p>只允许网页登录态访问（SESSION_WEB），扩展授权码不能读取密钥或关闭二次验证。</p>
 */
@Tag(name = "二次验证", description = """
        账号二次验证（2FA，TOTP，RFC 6238）：生成密钥与二维码、测试动态验证码、
        开启/关闭二次验证。开启后登录分为两步：密码校验通过只返回短期 mfaTicket，
        再提交认证器动态验证码，两步都通过才签发正式 JWT。

        密钥使用 AES-GCM 加密落库；验证码允许前后各一个 30 秒时间窗口。""")
@RestController
@RequestMapping("/api/account/2fa")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearer-jwt")
public class TwoFactorController {

    private final TwoFactorService twoFactorService;
    private final FormCryptoService formCryptoService;

    @Operation(summary = "查询二次验证状态", operationId = "getTwoFactorStatus", description = """
            返回是否已开启、开启时间，以及是否存在未确认的待绑定密钥。""")
    @GetMapping
    public Result<TwoFactorStatusVO> status() {
        return Result.success(twoFactorService.status(SecurityUtils.current()));
    }

    @Operation(summary = "生成二次验证密钥", operationId = "setupTwoFactor", description = """
            生成新的 TOTP 密钥并返回二维码与 otpauth 链接，同时把密钥以“待确认”状态保存。
            提交前必须先验证当前账号登录密码：请求体是 RSA 加密的 EncryptedFormDTO（解密后为 TwoFactorSetupDTO），
            密码错误时返回 400「密码不正确」且不生成密钥。
            此时尚未开启二次验证，需要再提交一次有效动态验证码。已开启时拒绝重新生成。""")
    @PostMapping("/setup")
    public Result<TwoFactorSetupVO> setup(@Valid @RequestBody EncryptedFormDTO form) {
        TwoFactorSetupDTO request = formCryptoService.decrypt(form, TwoFactorSetupDTO.class);
        return Result.success(twoFactorService.setup(SecurityUtils.current(), request.getPassword()));
    }

    @Operation(summary = "开启二次验证", operationId = "enableTwoFactor", description = """
            校验认证器中的 6 位动态验证码，通过后正式开启；此后登录需要第二步验证码。""")
    @PostMapping("/enable")
    public Result<TwoFactorStatusVO> enable(@Valid @RequestBody TwoFactorCodeDTO request) {
        return Result.success(twoFactorService.enable(SecurityUtils.current(), request.getCode()));
    }

    @Operation(summary = "关闭二次验证", operationId = "disableTwoFactor", description = """
            需要提交当前有效的动态验证码，通过后清除密钥并关闭二次验证。""")
    @PostMapping("/disable")
    public Result<TwoFactorStatusVO> disable(@Valid @RequestBody TwoFactorCodeDTO request) {
        return Result.success(twoFactorService.disable(SecurityUtils.current(), request.getCode()));
    }

    @Operation(summary = "测试动态验证码", operationId = "testTwoFactor", description = """
            只校验验证码是否正确，不改变开启/关闭状态；设置阶段与已开启后都可以使用。""")
    @PostMapping("/test")
    public Result<Map<String, Object>> test(@Valid @RequestBody TwoFactorCodeDTO request) {
        twoFactorService.test(SecurityUtils.current(), request.getCode());
        return Result.success(Map.of("valid", true));
    }
}
