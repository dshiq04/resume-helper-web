package com.jobtrack.system.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.jobtrack.common.api.PageResult;
import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
import com.jobtrack.common.util.JsonUtils;
import com.jobtrack.system.config.AppProperties;
import com.jobtrack.system.mapper.OAuthClientAppMapper;
import com.jobtrack.system.pojo.dto.OAuthClientAppDTO;
import com.jobtrack.system.pojo.dto.OAuthClientAppName;
import com.jobtrack.system.pojo.po.OAuthClientApp;
import com.jobtrack.system.pojo.vo.OAuthClientAppVO;
import com.jobtrack.system.security.AuthPrincipal;
import com.jobtrack.system.storage.FileCleanupScheduler;
import com.jobtrack.system.storage.MediaCrypto;
import com.jobtrack.system.storage.ObjectStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * OAuth 2.1 授权应用管理：数据库存储应用元数据，图片 AES-256-GCM 加密后写入 S3 兼容存储。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OAuthClientAppService {

    private static final Pattern BUSINESS_ID_PATTERN = Pattern.compile("^[A-Za-z0-9_.-]{2,64}$");
    private static final Set<String> IMAGE_TYPES = Set.of("png", "jpg", "jpeg", "webp", "gif");
    private static final long MAX_IMAGE_BYTES = 5L * 1024 * 1024;
    private static final TypeReference<List<OAuthClientAppName>> NAMES_TYPE =
            new TypeReference<>() { };
    private static final TypeReference<List<String>> STRING_LIST_TYPE =
            new TypeReference<>() { };

    private final OAuthClientAppMapper appMapper;
    private final AppProperties appProperties;
    private final ObjectStorageService objectStorage;
    private final MediaCrypto mediaCrypto;
    private final FileCleanupScheduler fileCleanupScheduler;

    public PageResult<OAuthClientAppVO> page(String search, Boolean enabled,
                                             int page, int pageSize) {
        int current = Math.max(1, page);
        int size = Math.min(100, Math.max(1, pageSize));
        var query = Wrappers.<OAuthClientApp>lambdaQuery();
        if (enabled != null) {
            query.eq(OAuthClientApp::getEnabled, enabled);
        }
        if (StringUtils.hasText(search)) {
            String keyword = search.trim();
            query.and(w -> w.like(OAuthClientApp::getBusinessId, keyword)
                    .or().like(OAuthClientApp::getNameI18n, keyword));
        }
        query.orderByAsc(OAuthClientApp::getSortOrder)
                .orderByDesc(OAuthClientApp::getCreatedAt)
                .orderByDesc(OAuthClientApp::getId);
        Page<OAuthClientApp> result = appMapper.selectPage(new Page<>(current, size), query);
        List<OAuthClientAppVO> items = result.getRecords().stream().map(this::toVO).toList();
        return PageResult.of(new ArrayList<>(items), result.getTotal(), current, size);
    }

    public OAuthClientAppVO detail(String id) {
        return toVO(requireById(id));
    }

    public OAuthClientApp findByBusinessId(String businessId) {
        if (!StringUtils.hasText(businessId)) {
            return null;
        }
        return appMapper.selectOne(Wrappers.<OAuthClientApp>lambdaQuery()
                .eq(OAuthClientApp::getBusinessId, businessId.trim())
                .last("LIMIT 1"));
    }

    public List<OAuthClientApp> listEnabled() {
        return appMapper.selectList(Wrappers.<OAuthClientApp>lambdaQuery()
                .eq(OAuthClientApp::getEnabled, true)
                .orderByAsc(OAuthClientApp::getSortOrder));
    }

    @Transactional
    public OAuthClientAppVO create(OAuthClientAppDTO request, AuthPrincipal operator) {
        String businessId = validateBusinessId(request.getBusinessId());
        if (findByBusinessId(businessId) != null) {
            throw BusinessException.conflict(ErrorCodes.DUPLICATE_REQUEST, "业务 ID 已存在");
        }
        OAuthClientApp entity = new OAuthClientApp();
        entity.setBusinessId(businessId);
        apply(entity, request, operator);
        entity.setCreatedBy(operator == null ? null : operator.id());
        entity.setUpdatedBy(operator == null ? null : operator.id());
        appMapper.insert(entity);
        return toVO(entity);
    }

    @Transactional
    public OAuthClientAppVO update(String id, OAuthClientAppDTO request, AuthPrincipal operator) {
        OAuthClientApp entity = requireById(id);
        String businessId = validateBusinessId(request.getBusinessId());
        if (!businessId.equals(entity.getBusinessId())) {
            OAuthClientApp existing = findByBusinessId(businessId);
            if (existing != null && !existing.getId().equals(id)) {
                throw BusinessException.conflict(ErrorCodes.DUPLICATE_REQUEST, "业务 ID 已存在");
            }
            entity.setBusinessId(businessId);
        }
        apply(entity, request, operator);
        entity.setUpdatedBy(operator == null ? null : operator.id());
        appMapper.updateById(entity);
        return toVO(entity);
    }

    @Transactional
    public OAuthClientAppVO setEnabled(String id, Boolean enabled, AuthPrincipal operator) {
        OAuthClientApp entity = requireById(id);
        entity.setEnabled(Boolean.TRUE.equals(enabled));
        entity.setUpdatedBy(operator == null ? null : operator.id());
        appMapper.updateById(entity);
        return toVO(entity);
    }

    @Transactional
    public void delete(String id) {
        OAuthClientApp entity = requireById(id);
        String oldImageKey = entity.getImageKey();
        appMapper.deleteById(id);
        if (StringUtils.hasText(oldImageKey)) {
            fileCleanupScheduler.deleteAfterCommit(oldImageKey);
        }
    }

    @Transactional
    public OAuthClientAppVO uploadImage(String id, MultipartFile file, AuthPrincipal operator) {
        OAuthClientApp entity = requireById(id);
        if (file == null || file.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.FILE_REQUIRED, "请选择要上传的图片");
        }
        if (file.getSize() > MAX_IMAGE_BYTES) {
            throw BusinessException.badRequest(ErrorCodes.FILE_TOO_LARGE, "图片不能超过 5 MB");
        }
        String originalName = sanitizeName(file.getOriginalFilename());
        String extension = extensionOf(originalName);
        String contentType = IMAGE_TYPES.contains(extension) ? contentTypeOf(extension) : null;
        if (contentType == null) {
            throw BusinessException.badRequest(ErrorCodes.UNSUPPORTED_FILE_TYPE,
                    "仅支持 PNG、JPG、JPEG、WEBP、GIF 图片");
        }
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException exception) {
            throw BusinessException.badRequest(ErrorCodes.FILE_UNREADABLE, "无法读取图片文件");
        }
        if (content.length == 0) {
            throw BusinessException.badRequest(ErrorCodes.FILE_EMPTY, "图片大小为 0，禁止上传");
        }
        String oldImageKey = entity.getImageKey();
        storeImage(entity, content, originalName, extension, contentType);
        entity.setUpdatedBy(operator == null ? null : operator.id());
        appMapper.updateById(entity);
        if (StringUtils.hasText(oldImageKey) && !oldImageKey.equals(entity.getImageKey())) {
            fileCleanupScheduler.deleteAfterCommit(oldImageKey);
        }
        return toVO(entity);
    }

    @Transactional
    public OAuthClientAppVO deleteImage(String id, AuthPrincipal operator) {
        OAuthClientApp entity = requireById(id);
        String oldKey = entity.getImageKey();
        entity.setImageKey(null);
        entity.setImageExtension(null);
        entity.setImageContentType(null);
        entity.setImageSize(null);
        entity.setImageOriginalName(null);
        entity.setUpdatedBy(operator == null ? null : operator.id());
        appMapper.updateById(entity);
        if (StringUtils.hasText(oldKey)) {
            fileCleanupScheduler.deleteAfterCommit(oldKey);
        }
        return toVO(entity);
    }

    public ImageData readImage(String businessId) {
        OAuthClientApp entity = findByBusinessId(businessId);
        if (entity == null || !StringUtils.hasText(entity.getImageKey())) {
            throw BusinessException.notFound(ErrorCodes.FILE_MISSING, "应用图片不存在");
        }
        byte[] encrypted = objectStorage.get(entity.getImageKey());
        byte[] data = mediaCrypto.decrypt(encrypted);
        return new ImageData(data, entity.getImageContentType() == null
                ? "image/png" : entity.getImageContentType());
    }

    /** 首次启动（表为空）时写入默认扩展与织梦机应用，并上传 PNG Logo（加密保存到 S3）。 */
    @Transactional
    public void ensureDefaultApps() {
        if (appMapper.selectCount(null) > 0) {
            return;
        }
        AppProperties.OAuth oauth = appProperties.getOauth();
        OAuthClientApp extension = new OAuthClientApp();
        extension.setBusinessId(oauth.getClientId());
        extension.setEnabled(true);
        extension.setNameI18n(JsonUtils.toJson(List.of(
                name("zh-CN", "履途 ResumeTrail快速录入插件"),
                name("zh-TW", "履途 ResumeTrail快速錄入插件"),
                name("en", "ResumeTrail Quick Entry Extension"),
                name("ja", "履途 ResumeTrail クイック入力プラグイン"),
                name("ko", "이력서트레일 빠른 입력 확장 프로그램"),
                name("ru", "Расширение ResumeTrail для быстрого ввода"))));
        extension.setRedirectUris(JsonUtils.toJson(oauth.getRedirectUris()));
        extension.setScopes(String.join(" ", oauth.getScopes()));
        extension.setSortOrder(0);
        appMapper.insert(extension);
        seedImage(extension, "oauth-apps/resumetrail-extension.png", "resumetrail-extension.png");

        OAuthClientApp aigc = new OAuthClientApp();
        aigc.setBusinessId(oauth.getAigcClientId());
        aigc.setEnabled(true);
        aigc.setNameI18n(JsonUtils.toJson(List.of(
                name("zh-CN", "履途 ResumeTrail 织梦机"),
                name("zh-TW", "履途 ResumeTrail 織夢機"),
                name("en", "ResumeTrail Dream Engine"),
                name("ja", "履途 ResumeTrail ドリームエンジン"),
                name("ko", "이력서트레일 드림 엔진"),
                name("ru", "ResumeTrail Машина грёз"))));
        aigc.setRedirectUris(JsonUtils.toJson(List.of()));
        aigc.setScopes(String.join(" ", oauth.getScopes()));
        aigc.setSortOrder(1);
        appMapper.insert(aigc);
        seedImage(aigc, "oauth-apps/resumetrail-aigc.png", "resumetrail-aigc.png");
        log.info("已初始化默认 OAuth 2.1 授权应用: {}, {}",
                extension.getBusinessId(), aigc.getBusinessId());
    }

    private void seedImage(OAuthClientApp app, String classpath, String originalName) {
        try {
            ClassPathResource resource = new ClassPathResource(classpath);
            if (!resource.exists()) {
                log.warn("默认授权应用 Logo 不存在: {}", classpath);
                return;
            }
            storeImage(app, resource.getInputStream().readAllBytes(),
                    originalName, "png", "image/png");
            appMapper.updateById(app);
        } catch (Exception exception) {
            log.warn("初始化授权应用 Logo 失败 {}: {}", app.getBusinessId(), exception.getMessage());
        }
    }

    private void storeImage(OAuthClientApp entity, byte[] content, String originalName,
                            String extension, String contentType) {
        String key = "oauth-apps/" + entity.getBusinessId() + "/"
                + UUID.randomUUID().toString().replace("-", "") + "." + extension + ".enc";
        // 图片先加密再上传，S3 中只保存密文。
        objectStorage.put(key, mediaCrypto.encrypt(content), "application/octet-stream");
        fileCleanupScheduler.deleteOnRollback(key);
        entity.setImageKey(key);
        entity.setImageExtension(extension);
        entity.setImageContentType(contentType);
        entity.setImageSize((long) content.length);
        entity.setImageOriginalName(originalName.isBlank() ? "image." + extension : originalName);
    }

    private void apply(OAuthClientApp entity, OAuthClientAppDTO request, AuthPrincipal operator) {
        entity.setEnabled(!Boolean.FALSE.equals(request.getEnabled()));
        List<OAuthClientAppName> names = normalizeNames(request.getNames());
        if (names.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.NAME_REQUIRED, "请至少填写一种语言的名称");
        }
        entity.setNameI18n(JsonUtils.toJson(names));
        List<String> redirects = cleanList(request.getRedirectUris());
        entity.setRedirectUris(JsonUtils.toJson(redirects));
        List<String> scopes = cleanList(request.getScopes());
        entity.setScopes(String.join(" ", scopes));
        entity.setSortOrder(request.getSortOrder() == null ? 0 : request.getSortOrder());
    }

    private List<OAuthClientAppName> normalizeNames(
            List<OAuthClientAppName> input) {
        List<OAuthClientAppName> result = new ArrayList<>();
        if (input == null) {
            return result;
        }
        for (OAuthClientAppName item : input) {
            if (item == null || !StringUtils.hasText(item.getLocale())
                    || !StringUtils.hasText(item.getName())) {
                continue;
            }
            OAuthClientAppName normalized = new OAuthClientAppName();
            normalized.setLocale(item.getLocale().trim());
            normalized.setName(item.getName().trim());
            result.add(normalized);
        }
        return result;
    }

    private List<String> cleanList(List<String> values) {
        List<String> result = new ArrayList<>();
        if (values == null) {
            return result;
        }
        for (String value : values) {
            if (value == null) continue;
            for (String part : value.split("[,\\s]+")) {
                String trimmed = part.trim();
                if (!trimmed.isEmpty() && !result.contains(trimmed)) {
                    result.add(trimmed);
                }
            }
        }
        return result;
    }

    private OAuthClientApp requireById(String id) {
        OAuthClientApp entity = id == null ? null : appMapper.selectById(id);
        if (entity == null) {
            throw BusinessException.notFound(ErrorCodes.NOT_FOUND, "授权应用不存在");
        }
        return entity;
    }

    private String validateBusinessId(String value) {
        String businessId = value == null ? "" : value.trim();
        if (!BUSINESS_ID_PATTERN.matcher(businessId).matches()) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_PARAMS,
                    "业务 ID 需为 2-64 位字母、数字、下划线、点或短横线");
        }
        return businessId;
    }

    public List<OAuthClientAppName> parseNames(OAuthClientApp app) {
        if (app == null || !StringUtils.hasText(app.getNameI18n())) {
            return List.of();
        }
        try {
            return JsonUtils.fromJson(app.getNameI18n(), NAMES_TYPE);
        } catch (Exception exception) {
            return List.of();
        }
    }

    public List<String> parseRedirectUris(OAuthClientApp app) {
        if (app == null || !StringUtils.hasText(app.getRedirectUris())) {
            return List.of();
        }
        try {
            return JsonUtils.fromJson(app.getRedirectUris(), STRING_LIST_TYPE);
        } catch (Exception exception) {
            return List.of();
        }
    }

    public List<String> parseScopes(OAuthClientApp app) {
        if (app == null || !StringUtils.hasText(app.getScopes())) {
            return List.of();
        }
        return List.of(app.getScopes().trim().split("\\s+"));
    }

    /** 按 Accept-Language 从多语言名称数组选择显示名称。 */
    public String localizedName(OAuthClientApp app, String acceptLanguage) {
        List<OAuthClientAppName> names = parseNames(app);
        if (names.isEmpty()) {
            return app == null ? "" : app.getBusinessId();
        }
        String requested = normalizeLanguage(acceptLanguage);
        if (requested != null) {
            for (OAuthClientAppName item : names) {
                if (requested.equalsIgnoreCase(item.getLocale())) {
                    return item.getName();
                }
            }
        }
        for (OAuthClientAppName item : names) {
            if ("zh-CN".equalsIgnoreCase(item.getLocale())) {
                return item.getName();
            }
        }
        return names.get(0).getName();
    }

    private String normalizeLanguage(String header) {
        if (!StringUtils.hasText(header)) {
            return null;
        }
        String tag = header.split(",")[0].split(";")[0].trim().replace('_', '-');
        if (tag.isEmpty()) return null;
        String lower = tag.toLowerCase(Locale.ROOT);
        if (lower.startsWith("zh-cn") || lower.equals("zh")) return "zh-CN";
        if (lower.startsWith("zh-tw") || lower.startsWith("zh-hk")
                || lower.startsWith("zh-hant")) return "zh-TW";
        if (lower.startsWith("en")) return "en";
        if (lower.startsWith("ja")) return "ja";
        if (lower.startsWith("ko")) return "ko";
        if (lower.startsWith("ru")) return "ru";
        return tag;
    }

    private OAuthClientAppName name(String locale, String name) {
        OAuthClientAppName item = new OAuthClientAppName();
        item.setLocale(locale);
        item.setName(name);
        return item;
    }

    private OAuthClientAppVO toVO(OAuthClientApp entity) {
        OAuthClientAppVO vo = new OAuthClientAppVO();
        vo.setId(entity.getId());
        vo.setBusinessId(entity.getBusinessId());
        vo.setEnabled(entity.getEnabled());
        vo.setNames(parseNames(entity));
        vo.setRedirectUris(parseRedirectUris(entity));
        vo.setScopes(parseScopes(entity));
        vo.setSortOrder(entity.getSortOrder());
        if (StringUtils.hasText(entity.getImageKey())) {
            vo.setImageUrl("/api/oauth/apps/" + entity.getBusinessId() + "/image?v="
                    + (entity.getUpdatedAt() == null ? entity.getId()
                    : String.valueOf(entity.getUpdatedAt().atZone(java.time.ZoneId.systemDefault())
                    .toInstant().toEpochMilli())));
        }
        vo.setImageOriginalName(entity.getImageOriginalName());
        vo.setImageContentType(entity.getImageContentType());
        vo.setImageSize(entity.getImageSize());
        vo.setCreatedBy(entity.getCreatedBy());
        vo.setUpdatedBy(entity.getUpdatedBy());
        vo.setCreatedAt(entity.getCreatedAt());
        vo.setUpdatedAt(entity.getUpdatedAt());
        return vo;
    }

    private String sanitizeName(String value) {
        if (value == null) return "";
        String name = value.replace('\\', '/');
        int slash = name.lastIndexOf('/');
        if (slash >= 0) name = name.substring(slash + 1);
        name = name.trim();
        return name.length() > 255 ? name.substring(name.length() - 255) : name;
    }

    private String extensionOf(String fileName) {
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) return "";
        return fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private String contentTypeOf(String extension) {
        return switch (extension) {
            case "png" -> "image/png";
            case "jpg", "jpeg" -> "image/jpeg";
            case "webp" -> "image/webp";
            case "gif" -> "image/gif";
            default -> null;
        };
    }

    public record ImageData(byte[] data, String contentType) {
    }
}
