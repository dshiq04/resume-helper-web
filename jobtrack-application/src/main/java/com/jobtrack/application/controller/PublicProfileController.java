package com.jobtrack.application.controller;

import com.jobtrack.application.pojo.vo.PublicProfileVO;
import com.jobtrack.application.service.PublicProfileService;
import com.jobtrack.common.api.Result;
import com.jobtrack.system.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 公开个人主页（无需登录）：/api/public-profiles/{userId}。
 *
 * <p>返回题头资料、所有已公开的结构化简历（可同时展示多份），以及公开的投递集 / 投递链接 / 招聘会。
 * 只暴露主页展示所需的公开字段，联系方式与未公开内容一律不下发。</p>
 */
@Tag(name = "公开个人主页", description = """
        按用户 ID 查看公开个人主页：题头（昵称、头像、性别、学生/职场人身份）、
        已勾选展示的结构化简历，以及处于公开且有效期内的投递集、投递链接与招聘会。
        未登录访客可直接访问；本人访问时可预览未勾选展示的简历。""")
@RestController
@RequestMapping("/api/public-profiles")
@RequiredArgsConstructor
public class PublicProfileController {

    private final PublicProfileService publicProfileService;

    @Operation(summary = "查询公开个人主页", operationId = "getPublicProfile", description = """
            按用户 ID 返回公开个人主页数据。用户不存在返回 404；已封禁 / 已注销 / 已停用账号
            通过 accountStatus 标记，简历、投递集、投递链接与招聘会均不返回数据且统计数为 0。
            resumes 返回全部已开启展示开关的结构化简历；本人访问时额外返回未展示的简历用于预览。
            投递集 / 投递链接 / 招聘会仅返回公开且处于有效期内的条目。
            resumeCount / collectionCount / shareCount / jobFairCount 返回对应数量统计。""")
    @GetMapping("/{userId}")
    public Result<PublicProfileVO> get(
            @Parameter(description = "用户 ID", required = true)
            @PathVariable String userId) {
        String viewer = SecurityUtils.authenticated() ? SecurityUtils.currentUserId() : null;
        return Result.success(publicProfileService.get(userId, viewer));
    }
}
