package com.jobtrack.application.service.impl;

import com.jobtrack.system.mapper.UserProfileMapper;
import com.jobtrack.system.pojo.po.UserProfile;
import com.jobtrack.system.service.AvatarService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 评论区头像解析：按评论者用户 ID 批量读取 user_profile，
 * 再通过 AvatarService 转成可访问的头像地址。
 *
 * <p>分享页对未登录访客开放，查询时没有租户上下文，这里按用户 ID
 * 直接查询（绕过租户拦截器）；匿名评论（userId 为空）不解析。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CommentAvatarResolver {

    private final UserProfileMapper profileMapper;
    private final AvatarService avatarService;

    public Map<Long, String> resolve(List<Long> userIds) {
        List<Long> distinct = userIds.stream()
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (distinct.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> avatars = new HashMap<>();
        try {
            List<UserProfile> profiles = profileMapper.selectAvatarsIgnoreTenant(
                    new ArrayList<>(distinct));
            for (UserProfile profile : profiles) {
                String url = avatarService.url(profile.getUserId(), profile.getAvatarUrl());
                if (url != null) {
                    avatars.put(profile.getUserId(), url);
                }
            }
        } catch (RuntimeException exception) {
            // 头像解析失败不影响评论本身展示，前端回退到占位头像。
            log.warn("评论区头像解析失败: {}", exception.getMessage());
        }
        return avatars;
    }
}
