package com.jobtrack.application.service.impl;

import com.jobtrack.application.config.CacheNames;
import com.jobtrack.application.service.ResumeService;
import com.jobtrack.application.service.FileCrypto;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.type.TypeReference;
import com.jobtrack.application.pojo.vo.ResumeListVO;
import com.jobtrack.application.pojo.dto.ResumeUpdateDTO;
import com.jobtrack.application.pojo.vo.ResumeVO;
import com.jobtrack.application.pojo.po.Resume;
import com.jobtrack.application.mapper.ResumeMapper;
import com.jobtrack.common.constant.DomainConstants;
import com.jobtrack.common.context.TenantContext;
import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
import com.jobtrack.common.util.JsonUtils;
import com.jobtrack.system.config.AppProperties;
import com.jobtrack.system.config.DatabaseDialect;
import com.jobtrack.system.storage.FileCleanupScheduler;
import com.jobtrack.system.storage.ObjectStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ResumeServiceImpl implements ResumeService {

    public static final Map<String, String> SUPPORTED_TYPES = Map.ofEntries(
            Map.entry("pdf", "application/pdf"),
            Map.entry("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
            Map.entry("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
            Map.entry("html", "text/html; charset=utf-8"),
            Map.entry("png", "image/png"),
            Map.entry("jpg", "image/jpeg"),
            Map.entry("jpeg", "image/jpeg"),
            Map.entry("md", "text/markdown; charset=utf-8"));

    private final ResumeMapper resumeMapper;
    private final FileCrypto fileCrypto;
    private final AppProperties appProperties;
    private final ObjectStorageService objectStorage;
    private final FileCleanupScheduler fileCleanupScheduler;
    private final DatabaseDialect databaseDialect;

    @Cacheable(cacheNames = CacheNames.RESUMES)
    public ResumeListVO list(String search) {
        var query = Wrappers.<Resume>lambdaQuery();
        if (search != null && !search.isBlank()) {
            String keyword = search.trim();
            if (databaseDialect.useFullText(keyword)) {
                query.apply("MATCH(name, file_name, tags) AGAINST ({0} IN NATURAL LANGUAGE MODE)",
                        keyword);
            } else {
                String like = "%" + keyword.toLowerCase() + "%";
                query.and(wrapper -> wrapper
                        .apply("LOWER(name) LIKE {0}", like)
                        .or().apply("LOWER(file_name) LIKE {0}", like)
                        .or().apply("LOWER(tags) LIKE {0}", like));
            }
        }
        query.orderByDesc(Resume::getPinned)
                .orderByDesc(Resume::getCreatedAt)
                .orderByDesc(Resume::getId);
        List<Resume> rows = resumeMapper.selectList(query);
        List<ResumeVO> items = rows.stream().map(this::view).toList();
        return new ResumeListVO(items, items.size());
    }

    @Cacheable(cacheNames = CacheNames.RESUMES)
    public ResumeVO get(String id) {
        return view(entity(id));
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheNames.RESUMES, CacheNames.STATS}, allEntries = true)
    public ResumeVO create(String name, String tagsRaw, MultipartFile file) {
        if (file == null) {
            throw BusinessException.badRequest(ErrorCodes.FILE_REQUIRED, "请选择要上传的简历文件");
        }
        if (file.getSize() <= 0 || file.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.FILE_EMPTY, "文件大小为 0，禁止上传");
        }
        int maxMb = Math.max(1, appProperties.getStorage().getMaxFileSizeMb());
        if (file.getSize() > (long) maxMb * 1024 * 1024) {
            throw BusinessException.badRequest(ErrorCodes.FILE_TOO_LARGE, "文件不能超过 " + maxMb + " MB");
        }

        String originalName = sanitizeFileName(file.getOriginalFilename());
        String extension = extensionOf(originalName);
        if (!SUPPORTED_TYPES.containsKey(extension)) {
            throw BusinessException.badRequest(ErrorCodes.UNSUPPORTED_FILE_TYPE,
                    "仅支持 PDF、HTML、PPTX、DOCX、PNG、JPG、JPEG、MD 文件");
        }
        if (originalName.isBlank()) {
            originalName = "resume." + extension;
        }

        String resumeName = name == null ? "" : name.trim();
        if (resumeName.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.NAME_REQUIRED, "请输入简历名称");
        }
        if (resumeName.length() > 255) {
            throw BusinessException.badRequest(ErrorCodes.NAME_TOO_LONG, "简历名称不能超过 255 个字符");
        }
        List<String> tags = parseTags(tagsRaw);

        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException exception) {
            throw BusinessException.badRequest(ErrorCodes.FILE_UNREADABLE, "无法读取上传的文件");
        }
        if (content.length == 0) {
            throw BusinessException.badRequest(ErrorCodes.FILE_EMPTY, "文件大小为 0，禁止上传");
        }

        String tenantId = TenantContext.get() == null ? "0" : TenantContext.require();
        String storedName = "resumes/" + tenantId + "/" + generateStoredName();
        objectStorage.put(storedName, fileCrypto.encrypt(content), "application/octet-stream");
        // 数据库写入或事务提交失败时删除刚上传的孤儿文件。
        fileCleanupScheduler.deleteOnRollback(storedName);

        Resume resume = new Resume();
        resume.setName(resumeName);
        resume.setTags(JsonUtils.toJson(tags));
        resume.setFileName(originalName);
        resume.setStoredName(storedName);
        resume.setFileType(extension);
        resume.setFileSize((long) content.length);
        resume.setEncrypted(true);
        resume.setPinned(false);
        resumeMapper.insert(resume);
        return view(resume);
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheNames.RESUMES, CacheNames.STATS}, allEntries = true)
    public ResumeVO update(String id, ResumeUpdateDTO request) {
        Resume resume = entity(id);
        if (request.getName() != null) {
            String name = request.getName().trim();
            if (name.isEmpty()) {
                throw BusinessException.badRequest(ErrorCodes.NAME_REQUIRED, "请输入简历名称");
            }
            if (name.length() > 255) {
                throw BusinessException.badRequest(ErrorCodes.NAME_TOO_LONG, "简历名称不能超过 255 个字符");
            }
            resume.setName(name);
        }
        if (request.getTags() != null) {
            resume.setTags(JsonUtils.toJson(normalizeTags(request.getTags())));
        }
        if (request.getPinned() != null) {
            resume.setPinned(request.getPinned());
        }
        resumeMapper.updateById(resume);
        return view(resumeMapper.selectById(id));
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheNames.RESUMES, CacheNames.STATS}, allEntries = true)
    public void delete(String id) {
        Resume resume = entity(id);
        resumeMapper.deleteById(id);
        // 事务提交成功后才删除对象存储中的文件，回滚时保留文件。
        fileCleanupScheduler.deleteAfterCommit(resume.getStoredName());
    }

    public Resume entity(String id) {
        Resume resume = resumeMapper.selectById(id);
        if (resume == null) {
            throw BusinessException.notFound(ErrorCodes.NOT_FOUND, "简历不存在");
        }
        return resume;
    }

    public byte[] readFile(Resume resume) {
        byte[] payload = objectStorage.get(resume.getStoredName());
        if (Boolean.TRUE.equals(resume.getEncrypted())) {
            return fileCrypto.decrypt(payload);
        }
        return payload;
    }

    public String contentType(Resume resume) {
        return SUPPORTED_TYPES.getOrDefault(resume.getFileType(), "application/octet-stream");
    }

    public ResumeVO view(Resume resume) {
        ResumeVO view = new ResumeVO();
        view.setId(resume.getId());
        view.setName(resume.getName());
        view.setTags(parseStoredTags(resume.getTags()));
        view.setFileName(resume.getFileName());
        view.setFileType(resume.getFileType());
        view.setFileSize(resume.getFileSize());
        view.setEncrypted(resume.getEncrypted());
        view.setPinned(resume.getPinned());
        view.setCreatedAt(resume.getCreatedAt());
        view.setUpdatedAt(resume.getUpdatedAt());
        return view;
    }

    private List<String> parseStoredTags(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        try {
            return JsonUtils.fromJson(raw, new TypeReference<List<String>>() {
            });
        } catch (IllegalArgumentException ignored) {
            return List.of();
        }
    }

    private List<String> parseTags(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        List<String> values;
        String trimmed = raw.trim();
        if (trimmed.startsWith("[")) {
            try {
                values = JsonUtils.fromJson(trimmed, new TypeReference<List<String>>() {
                });
            } catch (IllegalArgumentException exception) {
                throw BusinessException.badRequest(ErrorCodes.INVALID_TAGS, "简历标签格式不正确");
            }
        } else {
            values = List.of(trimmed.split(","));
        }
        return normalizeTags(values);
    }

    private List<String> normalizeTags(List<String> tags) {
        Set<String> unique = new LinkedHashSet<>();
        for (String tag : tags) {
            if (tag == null) {
                continue;
            }
            String value = tag.trim();
            if (value.isEmpty()) {
                continue;
            }
            if (value.length() > 32) {
                throw BusinessException.badRequest(ErrorCodes.TAG_TOO_LONG, "单个标签不能超过 32 个字符");
            }
            unique.add(value);
            if (unique.size() > 12) {
                throw BusinessException.badRequest(ErrorCodes.TOO_MANY_TAGS, "最多设置 12 个标签");
            }
        }
        return new ArrayList<>(unique);
    }

    private String generateStoredName() {
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        return stamp + "-" + UUID.randomUUID().toString().replace("-", "") + ".enc";
    }

    private String sanitizeFileName(String value) {
        if (value == null) {
            return "";
        }
        String name = value.replace('\\', '/');
        int slash = name.lastIndexOf('/');
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        name = name.trim();
        return name.length() > 255 ? name.substring(name.length() - 255) : name;
    }

    private String extensionOf(String fileName) {
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) {
            return "";
        }
        return DomainConstants.normalize(fileName.substring(dot + 1));
    }
}
