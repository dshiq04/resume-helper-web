package com.jobtrack.system.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.jobtrack.common.api.Result;
import com.jobtrack.system.mapper.SysUserMapper;
import com.jobtrack.system.mapper.UserProfileMapper;
import com.jobtrack.system.pojo.po.SysUser;
import com.jobtrack.system.pojo.po.UserProfile;
import com.jobtrack.system.pojo.vo.UserSearchVO;
import com.jobtrack.system.service.AvatarService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

/**
 * 用户目录：登录用户在控制台按 ID / 用户名 / 昵称查找其他人，进入对方公开个人主页。
 * 只返回主页展示所需的公开信息，不暴露手机号、邮箱等联系方式。
 */
@Tag(name = "用户目录", description = """
        控制台「查询他人」：按用户 ID、用户名或昵称查找其他正常账号，
        返回个人主页题头所需的公开信息（昵称、头像、性别、学生/职场人身份等），
        点击结果可直接进入对方的公开个人主页。""")
@RestController
@RequestMapping("/api/directory")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearer-jwt")
public class UserDirectoryController {

    private static final int MAX_RESULTS = 20;

    private final SysUserMapper userMapper;
    private final UserProfileMapper profileMapper;
    private final AvatarService avatarService;

    @Operation(summary = "查询其他用户", operationId = "searchDirectoryUsers", description = """
            按关键字查找正常且启用的账号：纯数字按用户 ID 精确匹配，
            其余按用户名或昵称模糊匹配，最多返回 20 条。
            已注销或停用账号不参与查询；结果仅包含公开资料字段。""")
    @GetMapping("/users")
    public Result<List<UserSearchVO>> users(
            @Parameter(description = "用户 ID、用户名或昵称关键字", required = true)
            @RequestParam String keyword) {
        String trimmed = keyword == null ? "" : keyword.trim();
        if (trimmed.isEmpty()) {
            return Result.success(List.of());
        }
        List<SysUser> users = userMapper.selectList(Wrappers.<SysUser>lambdaQuery()
                .and(w -> w.eq(SysUser::getId, trimmed)
                        .or().like(SysUser::getUsername, trimmed)
                        .or().like(SysUser::getDisplayName, trimmed))
                .and(w -> w.isNull(SysUser::getStatus).or().ne(SysUser::getStatus, "CANCELLED"))
                .and(w -> w.isNull(SysUser::getEnabled).or().eq(SysUser::getEnabled, true))
                .orderByAsc(SysUser::getId)
                .last("LIMIT " + MAX_RESULTS));
        List<UserSearchVO> items = new ArrayList<>();
        for (SysUser user : users) {
            UserProfile profile = profileMapper.selectByUserIdIgnoreTenant(user.getId());
            UserSearchVO item = new UserSearchVO();
            item.setUserId(user.getId());
            item.setUsername(user.getUsername());
            item.setDisplayName(user.getDisplayName() == null || user.getDisplayName().isBlank()
                    ? user.getUsername() : user.getDisplayName());
            item.setAvatarUrl(avatarService.url(user.getId(),
                    profile == null ? null : profile.getAvatarUrl()));
            if (profile != null) {
                item.setGender(profile.getGender());
                item.setJobStatus(profile.getJobStatus());
                item.setSchool(profile.getSchool());
                item.setCompany(profile.getCurrentCompany());
                item.setTargetPosition(profile.getTargetPosition());
            }
            items.add(item);
        }
        return Result.success(items);
    }
}
