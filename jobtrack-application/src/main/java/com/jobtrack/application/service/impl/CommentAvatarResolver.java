package com.jobtrack.application.service.impl;

import com.jobtrack.system.mapper.UserProfileMapper;
import com.jobtrack.system.pojo.po.UserProfile;
import com.jobtrack.system.service.AvatarService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 评论区头像解析：按评论者用户 ID 批量判断是否设置了头像。
 *
 * <p>这里只返回「有头像的用户 ID 集合」，不会把用户 ID 发给前端：
 * 评论视图中的头像地址统一使用按评论序号读取的
 * {@code /api/share/comments/{commentId}/avatar}，避免泄漏评论者用户 ID。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CommentAvatarResolver {

    private final UserProfileMapper profileMapper;
    private final AvatarService avatarService;

    /** 评论头像的公开地址：按评论序号读取，不暴露评论者用户 ID。 */
    public static String avatarUrl(String commentId) {
        return "/api/share/comments/" + commentId + "/avatar";
    }

    /** 返回这些用户中确实可读取到头像的用户 ID 集合。 */
    public Set<String> usersWithAvatar(List<String> userIds) {
        List<String> distinct = userIds.stream()
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (distinct.isEmpty()) {
            return Set.of();
        }
        Set<String> result = new HashSet<>();
        try {
            List<UserProfile> profiles = profileMapper.selectAvatarsIgnoreTenant(
                    new ArrayList<>(distinct));
            for (UserProfile profile : profiles) {
                if (avatarService.url(profile.getUserId(), profile.getAvatarUrl()) != null) {
                    result.add(profile.getUserId());
                }
            }
        } catch (RuntimeException exception) {
            // 头像解析失败不影响评论本身展示，前端回退到占位头像。
            log.warn("评论区头像解析失败: {}", exception.getMessage());
        }
        return result;
    }
}
