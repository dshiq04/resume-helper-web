package com.jobtrack.system.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
import com.jobtrack.common.util.JsonUtils;
import com.jobtrack.system.mapper.UserResumeMapper;
import com.jobtrack.system.pojo.dto.UserResumeDTO;
import com.jobtrack.system.pojo.po.UserResume;
import com.jobtrack.system.pojo.vo.UserResumeVO;
import com.jobtrack.system.security.AuthPrincipal;
import com.jobtrack.system.service.UserResumeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/**
 * 结构化个人简历：表单整体以 JSON 文本保存。
 */
@Service
@RequiredArgsConstructor
public class UserResumeServiceImpl implements UserResumeService {

    /** 单份简历 JSON 上限：20 万字符，足以容纳大量多条目内容。 */
    private static final int MAX_CONTENT_LENGTH = 200_000;

    private final UserResumeMapper resumeMapper;

    @Override
    public UserResumeVO get(AuthPrincipal principal) {
        return read(principal.id(), true);
    }

    @Override
    @Transactional
    public UserResumeVO save(AuthPrincipal principal, UserResumeDTO request) {
        String json;
        try {
            json = JsonUtils.toJson(request.getContent());
        } catch (Exception exception) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_REQUEST, "简历内容格式不正确");
        }
        if (json.length() > MAX_CONTENT_LENGTH) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_REQUEST, "简历内容过长，请精简后保存");
        }
        UserResume resume = resumeMapper.selectOne(Wrappers.<UserResume>lambdaQuery()
                .eq(UserResume::getUserId, principal.id()));
        boolean creating = resume == null;
        if (creating) {
            resume = new UserResume();
            resume.setTenantId(principal.tenantId());
            resume.setUserId(principal.id());
        }
        resume.setVisible(request.getVisible() == null || request.getVisible());
        resume.setContentJson(json);
        if (creating) {
            resumeMapper.insert(resume);
        } else {
            resumeMapper.updateById(resume);
        }
        return view(resume, true);
    }

    @Override
    public UserResumeVO read(String userId, boolean includeHidden) {
        UserResume resume = resumeMapper.selectOne(Wrappers.<UserResume>lambdaQuery()
                .eq(UserResume::getUserId, userId));
        if (resume == null) {
            UserResumeVO empty = new UserResumeVO();
            empty.setUserId(userId);
            empty.setVisible(false);
            empty.setContent(Map.of());
            return empty;
        }
        return view(resume, includeHidden);
    }

    private UserResumeVO view(UserResume resume, boolean includeHidden) {
        UserResumeVO view = new UserResumeVO();
        view.setUserId(resume.getUserId());
        view.setVisible(Boolean.TRUE.equals(resume.getVisible()));
        view.setUpdatedAt(resume.getUpdatedAt());
        if (includeHidden || view.getVisible()) {
            view.setContent(parse(resume.getContentJson()));
        } else {
            view.setContent(Map.of());
        }
        return view;
    }

    private Object parse(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return JsonUtils.fromJson(json, Object.class);
        } catch (Exception exception) {
            return Map.of();
        }
    }
}
