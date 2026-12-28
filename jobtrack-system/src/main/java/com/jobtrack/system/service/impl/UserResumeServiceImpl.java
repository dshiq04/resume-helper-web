package com.jobtrack.system.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
import com.jobtrack.common.util.JsonUtils;
import com.jobtrack.system.mapper.UserResumeMapper;
import com.jobtrack.system.pojo.dto.UserResumeCreateDTO;
import com.jobtrack.system.pojo.dto.UserResumeDTO;
import com.jobtrack.system.pojo.dto.UserResumeUpdateDTO;
import com.jobtrack.system.pojo.po.UserResume;
import com.jobtrack.system.pojo.vo.UserResumeSummaryVO;
import com.jobtrack.system.pojo.vo.UserResumeVO;
import com.jobtrack.system.security.AuthPrincipal;
import com.jobtrack.system.service.UserResumeService;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 结构化个人简历：同一账号下支持多份命名简历（简历库），表单整体以 JSON 文本保存。
 *
 * <p>每份简历独立控制是否展示在公开个人主页，可同时展示多份；所有写操作都会清理
 * 结构化简历缓存，下次读取（包括公开个人主页）重新读库并回填。</p>
 */
@Service
@RequiredArgsConstructor
public class UserResumeServiceImpl implements UserResumeService {

    /** 与 application 模块 CacheNames.USER_RESUMES 保持一致。 */
    private static final String CACHE_USER_RESUMES = "userResumes";

    /** 单份简历 JSON 上限：20 万字符，足以容纳大量多条目内容。 */
    private static final int MAX_CONTENT_LENGTH = 200_000;

    /** 简历名称长度上限。 */
    private static final int MAX_NAME_LENGTH = 100;

    /** 单个账号最多保存的简历份数，避免无限制写入。 */
    private static final int MAX_RESUME_COUNT = 50;

    private static final String DEFAULT_NAME = "默认简历";

    private final UserResumeMapper resumeMapper;

    @Override
    @Cacheable(cacheNames = CACHE_USER_RESUMES, key = "'v2:selected:' + #principal.id()")
    public UserResumeVO get(AuthPrincipal principal) {
        UserResume resume = findDisplayedOrLatest(principal.id());
        return resume == null ? empty(principal.id()) : view(resume, true);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = CACHE_USER_RESUMES, allEntries = true)
    public UserResumeVO save(AuthPrincipal principal, UserResumeDTO request) {
        String json = serializeContent(request.getContent());
        UserResume resume = findDisplayedOrLatest(principal.id());
        boolean creating = resume == null;
        if (creating) {
            resume = new UserResume();
            resume.setTenantId(principal.tenantId());
            resume.setUserId(principal.id());
            resume.setName(DEFAULT_NAME);
            resume.setVisible(false);
        }
        boolean visible = request.getVisible() == null || request.getVisible();
        resume.setVisible(visible);
        resume.setContentJson(json);
        if (creating) {
            resumeMapper.insert(resume);
        } else {
            resumeMapper.updateById(resume);
        }
        return view(resume, true);
    }

    @Override
    @Cacheable(cacheNames = CACHE_USER_RESUMES, key = "'v2:list:' + #principal.id()")
    public List<UserResumeSummaryVO> list(AuthPrincipal principal) {
        List<UserResume> rows = resumeMapper.selectList(Wrappers.<UserResume>lambdaQuery()
                .eq(UserResume::getUserId, principal.id())
                .orderByAsc(UserResume::getCreatedAt)
                .orderByAsc(UserResume::getId));
        // 使用可序列化的 ArrayList：不可变 List 无法被 Redis 默认类型反序列化。
        return rows.stream().map(this::summary).collect(Collectors.toCollection(ArrayList::new));
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = CACHE_USER_RESUMES, allEntries = true)
    public UserResumeVO create(AuthPrincipal principal, UserResumeCreateDTO request) {
        Long count = resumeMapper.selectCount(Wrappers.<UserResume>lambdaQuery()
                .eq(UserResume::getUserId, principal.id()));
        if (count != null && count >= MAX_RESUME_COUNT) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_REQUEST,
                    "简历数量已达上限，请删除不再使用的简历后再新建");
        }
        UserResume resume = new UserResume();
        resume.setTenantId(principal.tenantId());
        resume.setUserId(principal.id());
        resume.setName(normalizeName(request.getName()));
        resume.setVisible(false);
        resume.setContentJson(serializeContent(request.getContent()));
        resumeMapper.insert(resume);
        return view(resume, true);
    }

    @Override
    @Cacheable(cacheNames = CACHE_USER_RESUMES, key = "'v2:detail:' + #principal.id() + ':' + #id")
    public UserResumeVO detail(AuthPrincipal principal, String id) {
        return view(requireOwned(principal, id), true);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = CACHE_USER_RESUMES, allEntries = true)
    public UserResumeVO update(AuthPrincipal principal, String id, UserResumeUpdateDTO request) {
        UserResume resume = requireOwned(principal, id);
        if (request.getName() != null) {
            resume.setName(normalizeName(request.getName()));
        }
        if (request.getContent() != null) {
            resume.setContentJson(serializeContent(request.getContent()));
        }
        if (request.getVisible() != null) {
            resume.setVisible(request.getVisible());
        }
        resumeMapper.updateById(resume);
        return view(resume, true);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = CACHE_USER_RESUMES, allEntries = true)
    public void delete(AuthPrincipal principal, String id) {
        UserResume resume = requireOwned(principal, id);
        resumeMapper.deleteById(resume.getId());
    }

    @Override
    @Cacheable(cacheNames = CACHE_USER_RESUMES, key = "'v2:read:' + #userId + ':' + #includeHidden")
    public UserResumeVO read(String userId, boolean includeHidden) {
        UserResume resume = findVisible(userId);
        if (resume == null) {
            if (!includeHidden) {
                return empty(userId);
            }
            // 本人预览：没有展示中的简历时回退到最近修改的一份，仍标记为未展示。
            resume = findLatest(userId);
        }
        if (resume == null) {
            return empty(userId);
        }
        return view(resume, includeHidden);
    }

    @Override
    @Cacheable(cacheNames = CACHE_USER_RESUMES, key = "'v2:all:' + #userId + ':' + #includeHidden")
    public List<UserResumeVO> readAll(String userId, boolean includeHidden) {
        List<UserResume> rows = resumeMapper.selectList(Wrappers.<UserResume>lambdaQuery()
                .eq(UserResume::getUserId, userId)
                .eq(!includeHidden, UserResume::getVisible, true)
                .orderByDesc(UserResume::getVisible)
                .orderByAsc(UserResume::getCreatedAt)
                .orderByAsc(UserResume::getId));
        // 使用可序列化的 ArrayList：不可变 List 无法被 Redis 默认类型反序列化。
        return rows.stream()
                .map(row -> view(row, includeHidden))
                .collect(Collectors.toCollection(ArrayList::new));
    }

    private UserResume requireOwned(AuthPrincipal principal, String id) {
        UserResume resume = resumeMapper.selectById(id);
        if (resume == null || !principal.id().equals(resume.getUserId())) {
            throw BusinessException.notFound(ErrorCodes.NOT_FOUND, "简历不存在");
        }
        return resume;
    }

    private UserResume findDisplayedOrLatest(String userId) {
        UserResume visible = findVisible(userId);
        return visible != null ? visible : findLatest(userId);
    }

    private UserResume findVisible(String userId) {
        List<UserResume> rows = resumeMapper.selectList(Wrappers.<UserResume>lambdaQuery()
                .eq(UserResume::getUserId, userId)
                .eq(UserResume::getVisible, true)
                .orderByDesc(UserResume::getUpdatedAt)
                .orderByDesc(UserResume::getCreatedAt)
                .orderByDesc(UserResume::getId));
        return rows.isEmpty() ? null : rows.get(0);
    }

    private UserResume findLatest(String userId) {
        List<UserResume> rows = resumeMapper.selectList(Wrappers.<UserResume>lambdaQuery()
                .eq(UserResume::getUserId, userId)
                .orderByDesc(UserResume::getUpdatedAt)
                .orderByDesc(UserResume::getCreatedAt)
                .orderByDesc(UserResume::getId));
        return rows.isEmpty() ? null : rows.get(0);
    }

    private String normalizeName(String raw) {
        String name = raw == null ? "" : raw.trim();
        if (name.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.NAME_REQUIRED, "请输入简历名称");
        }
        if (name.length() > MAX_NAME_LENGTH) {
            throw BusinessException.badRequest(ErrorCodes.NAME_TOO_LONG,
                    "简历名称不能超过 " + MAX_NAME_LENGTH + " 个字符");
        }
        return name;
    }

    private String serializeContent(Object content) {
        String json;
        try {
            json = JsonUtils.toJson(content == null ? new LinkedHashMap<>() : content);
        } catch (Exception exception) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_REQUEST, "简历内容格式不正确");
        }
        if (json.length() > MAX_CONTENT_LENGTH) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_REQUEST, "简历内容过长，请精简后保存");
        }
        return json;
    }

    private UserResumeSummaryVO summary(UserResume resume) {
        UserResumeSummaryVO view = new UserResumeSummaryVO();
        view.setId(resume.getId());
        view.setName(resume.getName() == null || resume.getName().isBlank() ? DEFAULT_NAME : resume.getName());
        view.setVisible(Boolean.TRUE.equals(resume.getVisible()));
        view.setCreatedAt(resume.getCreatedAt());
        view.setUpdatedAt(resume.getUpdatedAt());
        return view;
    }

    private UserResumeVO view(UserResume resume, boolean includeHidden) {
        UserResumeVO view = new UserResumeVO();
        view.setId(resume.getId());
        view.setName(resume.getName() == null || resume.getName().isBlank() ? DEFAULT_NAME : resume.getName());
        view.setUserId(resume.getUserId());
        view.setVisible(Boolean.TRUE.equals(resume.getVisible()));
        view.setCreatedAt(resume.getCreatedAt());
        view.setUpdatedAt(resume.getUpdatedAt());
        if (includeHidden || view.getVisible()) {
            view.setContent(parse(resume.getContentJson()));
        } else {
            view.setContent(new LinkedHashMap<>());
        }
        return view;
    }

    private UserResumeVO empty(String userId) {
        UserResumeVO empty = new UserResumeVO();
        empty.setUserId(userId);
        empty.setVisible(false);
        empty.setContent(new LinkedHashMap<>());
        return empty;
    }

    private Object parse(String json) {
        if (json == null || json.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            return JsonUtils.fromJson(json, Object.class);
        } catch (Exception exception) {
            return new LinkedHashMap<>();
        }
    }
}
