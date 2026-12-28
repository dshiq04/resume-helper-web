package com.jobtrack.system.controller;

import com.jobtrack.common.api.Result;

import com.jobtrack.system.pojo.dto.AccessTokenCreateDTO;
import com.jobtrack.system.pojo.vo.AccessTokenLogPageVO;
import com.jobtrack.system.pojo.vo.AccessTokenVO;
import com.jobtrack.system.pojo.dto.ContactUpdateDTO;
import com.jobtrack.system.pojo.dto.TokenStatusDTO;
import com.jobtrack.system.pojo.dto.UserProfileDTO;
import com.jobtrack.system.pojo.dto.UserResumeCreateDTO;
import com.jobtrack.system.pojo.dto.UserResumeDTO;
import com.jobtrack.system.pojo.dto.UserResumeUpdateDTO;
import com.jobtrack.system.pojo.vo.UserProfileVO;
import com.jobtrack.system.pojo.vo.UserResumeSummaryVO;
import com.jobtrack.system.pojo.vo.UserResumeVO;
import com.jobtrack.system.security.AuthPrincipal;
import com.jobtrack.system.security.SecurityUtils;
import com.jobtrack.system.service.AccessTokenService;
import com.jobtrack.system.service.AccountService;
import com.jobtrack.system.service.UserResumeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 账户设置：个人资料、用户名与授权码。
 */
@Tag(name = "账户中心", description = """
        账号安全与资料设置：个人资料档案、联系方式（手机号/邮箱）、头像上传，
        以及供浏览器扩展与第三方工具使用的「授权码」签发、启停、删除与调用日志。

        资料类接口受授权码数据范围 profile 约束；授权码相关接口只接受网页登录态
        （SESSION_WEB），扩展授权码即使勾选全部数据范围也无法自行扩权或读取其他授权码。""")
@RestController
@RequestMapping("/api/account")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearer-jwt")
public class AccountController {

    private final AccountService accountService;
    private final UserResumeService userResumeService;
    private final AccessTokenService accessTokenService;

    @Operation(summary = "查询个人资料", operationId = "getAccountProfile", description = """
            读取当前账号的资料档案（昵称、姓名、应届/毕业信息、联系方式、头像地址等），
            未填写过的字段返回空值而非报错，供「账号与安全」页面首次渲染。""")
    @GetMapping("/profile")
    public Result<UserProfileVO> profile() {
        return Result.success(accountService.profile(SecurityUtils.current()));
    }

    @Operation(summary = "保存个人资料", operationId = "saveAccountProfile", description = """
            全量保存当前账号的资料档案；字段长度与格式由服务端校验，
            留空表示清除该项。头像不走这个接口，见 POST /api/account/avatar。""")
    @PutMapping("/profile")
    public Result<UserProfileVO> saveProfile(@Valid @RequestBody UserProfileDTO request) {
        return Result.success(accountService.saveProfile(SecurityUtils.current(), request));
    }

    @Operation(summary = "保存联系方式", operationId = "saveAccountContact", description = """
            账号与安全 · 保存联系方式：占用检查通过后才能修改。
            手机号/邮箱被其他账号占用时返回 409，避免全局唯一约束被绕过。""")
    @PutMapping("/contact")
    public Result<UserProfileVO> saveContact(@Valid @RequestBody ContactUpdateDTO request) {
        return Result.success(accountService.saveContact(SecurityUtils.current(), request));
    }

    @Operation(summary = "上传头像", operationId = "uploadAccountAvatar", description = """
            以 multipart/form-data 上传头像，仅接受 png / jpg / jpeg / webp / gif，单文件不超过 5 MB。
            成功后对象存储返回新地址，旧文件同步清理；响应内包含刷新后的完整资料。""")
    @PostMapping("/avatar")
    public Result<UserProfileVO> uploadAvatar(
            @Parameter(description = "头像图片文件：png / jpg / jpeg / webp / gif，最大 5 MB",
                    required = true)
            @RequestParam("file") MultipartFile file) {
        return Result.success(accountService.uploadAvatar(SecurityUtils.current(), file));
    }

    @Operation(summary = "查询结构化个人简历", operationId = "getAccountResume", description = """
            读取当前账号的结构化个人简历（基础信息、求职意向、教育/工作/项目等多条目列表），
            以及是否展示在公开个人主页上的开关；从未保存过时返回空内容。""")
    @GetMapping("/resume")
    public Result<UserResumeVO> resume() {
        return Result.success(userResumeService.get(SecurityUtils.current()));
    }

    @Operation(summary = "保存结构化个人简历", operationId = "saveAccountResume", description = """
            整体保存结构化个人简历：content 为完整表单 JSON，visible 控制是否展示在公开个人主页。
            内容上限 20 万字符，服务端不解析内部字段。""")
    @PutMapping("/resume")
    public Result<UserResumeVO> saveResume(@Valid @RequestBody UserResumeDTO request) {
        return Result.success(userResumeService.save(SecurityUtils.current(), request));
    }

    @Operation(summary = "查询简历库列表", operationId = "listAccountResumes", description = """
            列出当前账号简历库中的全部结构化简历摘要（名称、展示开关、更新时间），
            不返回简历正文；列表中的每一份简历对应下方个人简历编辑区的独立详情。""")
    @GetMapping("/resumes")
    public Result<List<UserResumeSummaryVO>> resumes() {
        return Result.success(userResumeService.list(SecurityUtils.current()));
    }

    @Operation(summary = "新建简历库简历", operationId = "createAccountResume", description = """
            在简历库中新建一份命名简历，可携带初始内容；新简历默认不展示在公开个人主页，
            需要再打开对应简历的展示开关。""")
    @PostMapping("/resumes")
    public Result<UserResumeVO> createResume(@Valid @RequestBody UserResumeCreateDTO request) {
        return Result.success(userResumeService.create(SecurityUtils.current(), request));
    }

    @Operation(summary = "查询简历库简历详情", operationId = "getAccountResumeDetail", description = """
            读取简历库中指定简历的完整表单内容与展示状态；只能访问本人名下的简历。""")
    @GetMapping("/resumes/{id}")
    public Result<UserResumeVO> resumeDetail(
            @Parameter(description = "简历记录 ID", required = true) @PathVariable String id) {
        return Result.success(userResumeService.detail(SecurityUtils.current(), id));
    }

    @Operation(summary = "修改简历库简历", operationId = "updateAccountResume", description = """
            按需修改指定简历：name 修改简历名称，visible 切换是否展示在公开个人主页
            （同一账号可同时展示多份简历），content 保存完整表单 JSON。
            未传字段保持原值；变更后会清理结构化简历 / 公开主页相关缓存。""")
    @PutMapping("/resumes/{id}")
    public Result<UserResumeVO> updateResume(
            @Parameter(description = "简历记录 ID", required = true) @PathVariable String id,
            @Valid @RequestBody UserResumeUpdateDTO request) {
        return Result.success(userResumeService.update(SecurityUtils.current(), id, request));
    }

    @Operation(summary = "删除简历库简历", operationId = "deleteAccountResume", description = """
            删除简历库中指定简历及其内容，并清理结构化简历 / 公开主页相关缓存；
            只能删除本人名下的简历，删除后不可恢复。""")
    @DeleteMapping("/resumes/{id}")
    public Result<Map<String, Object>> deleteResume(
            @Parameter(description = "简历记录 ID", required = true) @PathVariable String id) {
        userResumeService.delete(SecurityUtils.current(), id);
        return Result.success(Map.of("deleted", true));
    }

    @Operation(summary = "查询授权码列表", operationId = "listAccessTokens", description = """
            当前账号已签发的全部授权码，按创建时间倒序。
            授权码明文只在这一次创建响应里出现，列表统一返回脱敏值。""")
    @GetMapping("/tokens")
    public Result<List<AccessTokenVO>> tokens() {
        return Result.success(accessTokenService.list(SecurityUtils.currentUserId()));
    }

    @Operation(summary = "签发授权码", operationId = "createAccessToken", description = """
            新建一个以 rt_ 开头的授权码：指定名称与可访问的数据范围
            （dashboard / applications / resumes / job_fairs / shares / statistics / trash），
            读写权限统一开放，按数据范围控制可访问模块，
            有效期为空表示长期有效，早于今天则拒绝。
            响应中的 code 为完整明文，仅此一次返回，请立即复制保存。""")
    @PostMapping("/tokens")
    public Result<AccessTokenVO> createToken(@Valid @RequestBody AccessTokenCreateDTO request) {
        AuthPrincipal principal = SecurityUtils.current();
        return Result.success(accessTokenService.create(principal.tenantId(), principal.id(), request));
    }

    @Operation(summary = "删除授权码", operationId = "deleteAccessToken", description = """
            逻辑删除指定授权码：数据库保留记录，校验与列表立即排除，并清理 Redis 中的令牌缓存。
            只能删除本人签发的授权码，否则返回 404。""")
    @DeleteMapping("/tokens/{id}")
    public Result<Map<String, Object>> deleteToken(
            @Parameter(description = "授权码记录 ID（非授权码明文）", required = true)
            @PathVariable String id) {
        accessTokenService.delete(SecurityUtils.currentUserId(), id);
        return Result.success(Map.of("deleted", true));
    }

    @Operation(summary = "启用或停用授权码", operationId = "updateAccessTokenStatus", description = """
            切换授权码的启用状态。停用后正在使用该授权码的扩展立即校验失败（403），
            重新启用无需再次签发。""")
    @PutMapping("/tokens/{id}/enabled")
    public Result<AccessTokenVO> updateTokenStatus(
            @Parameter(description = "授权码记录 ID", required = true)
            @PathVariable String id,
            @Valid @RequestBody TokenStatusDTO request) {
        return Result.success(accessTokenService.setEnabled(SecurityUtils.currentUserId(), id, request.getEnabled()));
    }

    @Operation(summary = "分页查询授权码调用日志", operationId = "listAccessTokenLogs", description = """
            每次扩展调用 /api/tokens/validate 都会留痕：按授权码名称模糊搜索、按校验结果筛选，
            时间倒序分页。用于排查「扩展突然不可用」是过期、停用还是账号被封禁。""")
    @GetMapping("/tokens/logs")
    public Result<AccessTokenLogPageVO> tokenLogs(
            @Parameter(description = "页码，从 1 开始", example = "1")
            @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页条数", example = "10")
            @RequestParam(defaultValue = "10") int pageSize,
            @Parameter(description = "授权码名称关键字，模糊匹配")
            @RequestParam(required = false) String name,
            @Parameter(description = "校验结果筛选：valid 通过 / invalid 无效或已删除 / expired 已过期 "
                    + "/ disabled 已停用 / banned 账号封禁",
                    example = "valid")
            @RequestParam(required = false) String result) {
        return Result.success(accessTokenService.logs(SecurityUtils.currentUserId(), page, pageSize, name, result));
    }
}
