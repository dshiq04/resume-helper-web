package com.jobtrack.application.controller;

import com.jobtrack.common.api.Result;

import com.jobtrack.application.pojo.dto.CancelConfirmDTO;
import com.jobtrack.application.pojo.vo.CancelStatusVO;
import com.jobtrack.application.pojo.dto.CancelVerifyDTO;
import com.jobtrack.application.service.AccountCancelService;
import com.jobtrack.system.pojo.dto.EncryptedFormDTO;
import com.jobtrack.system.security.AuthPrincipal;
import com.jobtrack.system.security.FormCryptoService;
import com.jobtrack.system.security.SecurityUtils;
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
 * 用户注销：条件检查、身份验证与注销执行。
 */
@Tag(name = "账号注销", description = """
        自助注销流程（需登录）：先检查注销条件，再验证身份，最后带图形验证码二次确认，
        把账号状态改为注销并让全部登录态与授权码立即失效。

        身份验证与确认的表单和登录一致，走 RSA 传输加密：请求体是 EncryptedFormDTO，
        服务端解密为 CancelVerifyDTO / CancelConfirmDTO 后再校验，明文不出现在网络与日志中。
        注销前建议先用「投递台账-导出投递记录」备份数据。""")
@RestController
@RequestMapping("/api/account/cancel")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearer-jwt")
public class AccountCancelController {

    private final AccountCancelService cancelService;
    private final FormCryptoService formCryptoService;

    /** 注销条件检查：投递已清除、简历库已删除、没有普通用户以外的权限。 */
    @Operation(summary = "检查注销条件", operationId = "getCancelStatus", description = """
            注销条件检查：投递已清除、简历库已删除、没有普通用户以外的权限。
            返回当前剩余的投递数、回收站记录数、简历数、有效授权码数（已删除的授权码不计入）
            以及是否仍持有管理员权限；四项全部清零且无提权后才允许提交注销。""")
    @GetMapping("/status")
    public Result<CancelStatusVO> status() {
        return Result.success(cancelService.status(SecurityUtils.current()));
    }

    /** 验证保留的手机号或邮箱与密码。 */
    @Operation(summary = "注销身份验证", operationId = "verifyCancelIdentity", description = """
            验证保留的手机号或邮箱与密码。contactType 传 phone / email，
            留空时按输入自动识别；账号未设置该联系方式、格式非法、与账号不符或密码错误
            都会返回 400 并带上具体原因。本接口只做校验，不改动任何数据。""")
    @PostMapping("/verify")
    public Result<Map<String, Object>> verify(@Valid @RequestBody EncryptedFormDTO form) {
        CancelVerifyDTO request = formCryptoService.decrypt(form, CancelVerifyDTO.class);
        AuthPrincipal principal = SecurityUtils.current();
        cancelService.verify(principal, request);
        return Result.success(Map.of("verified", true));
    }

    /** 最终确认注销：验证码 + 身份验证，通过后把状态改成注销。 */
    @Operation(summary = "确认注销账号", operationId = "confirmCancelAccount", description = """
            最终确认注销：验证码 + 身份验证，通过后把状态改成注销。

            顺序为先校验一次性图形验证码，再复核手机号/邮箱与密码，最后复查注销条件：
            仍有投递（含回收站）、简历、有效授权码或管理员权限时分别返回 400 对应错误码。
            注销成功后发布用户状态变更消息，登录态与授权码立即失效且不可自助恢复。""")
    @PostMapping("/confirm")
    public Result<Map<String, Object>> confirm(@Valid @RequestBody EncryptedFormDTO form) {
        CancelConfirmDTO request = formCryptoService.decrypt(form, CancelConfirmDTO.class);
        AuthPrincipal principal = SecurityUtils.current();
        cancelService.confirm(principal, request);
        return Result.success(Map.of("cancelled", true));
    }
}
