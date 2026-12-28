package com.jobtrack.system.service.impl;

import com.jobtrack.system.service.AccessTokenService;
import com.jobtrack.system.service.AccessTokenLogWriter;
import com.jobtrack.system.service.AvatarService;
import com.jobtrack.system.service.BanService;
import com.jobtrack.system.service.MaintenanceService;
import com.jobtrack.system.service.PermissionService;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
import com.jobtrack.system.pojo.dto.AccessTokenCreateDTO;
import com.jobtrack.system.pojo.vo.AccessTokenLogPageVO;
import com.jobtrack.system.pojo.vo.AccessTokenLogVO;
import com.jobtrack.system.pojo.vo.AccessTokenVO;
import com.jobtrack.system.pojo.vo.TokenValidationVO;
import com.jobtrack.system.pojo.po.AccessToken;
import com.jobtrack.system.pojo.po.AccessTokenLog;
import com.jobtrack.system.pojo.po.SysUser;
import com.jobtrack.system.pojo.po.UserProfile;
import com.jobtrack.system.mapper.AccessTokenLogMapper;
import com.jobtrack.system.mapper.AccessTokenMapper;
import com.jobtrack.system.config.RedisSettings;
import com.jobtrack.system.mapper.SysUserMapper;
import com.jobtrack.system.mapper.UserProfileMapper;
import com.jobtrack.system.messaging.AsyncTaskPublisher;
import com.jobtrack.system.messaging.TokenLogMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 授权码管理：用于浏览器扩展等外部调用方。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AccessTokenServiceImpl implements AccessTokenService {

    private static final Set<String> RESOURCES = Set.copyOf(AccessTokenService.ALL_RESOURCES);
    private static final List<String> DEFAULT_RESOURCES = AccessTokenService.ALL_RESOURCES;

    private static final String CACHE_PREFIX = "access-code:";

    private final AccessTokenMapper tokenMapper;
    private final AccessTokenLogMapper logMapper;
    private final SysUserMapper userMapper;
    private final UserProfileMapper profileMapper;
    private final AvatarService avatarService;
    private final StringRedisTemplate redisTemplate;
    private final RedisSettings redisSettings;
    private final AsyncTaskPublisher publisher;
    private final AccessTokenLogWriter logWriter;
    private final BanService banService;
    private final MaintenanceService maintenanceService;
    private final PermissionService permissionService;

    public List<AccessTokenVO> list(String userId) {
        return tokenMapper.selectList(Wrappers.<AccessToken>lambdaQuery()
                        .eq(AccessToken::getUserId, userId)
                        .orderByDesc(AccessToken::getCreatedAt))
                .stream()
                .map(token -> view(token, false))
                .toList();
    }

    public void evictUserCache(String userId) {
        if (userId == null || !cacheEnabled()) {
            return;
        }
        try {
            tokenMapper.selectList(Wrappers.<AccessToken>lambdaQuery()
                            .eq(AccessToken::getUserId, userId))
                    .forEach(token -> evictToken(token.getCode()));
        } catch (Exception exception) {
            log.warn("清理用户授权码缓存失败: {}", exception.getMessage());
        }
    }

    /**
     * 清空全部授权码缓存。缓存未命中视为授权码无效，因此维护开始时删除全部缓存
     * 可以让现有授权码立即失效；维护期间新建的授权码会重新写入缓存并正常使用，
     * 维护结束后由管理服务重新预热数据库中的授权码。
     */
    public void evictAllCache() {
        if (!cacheEnabled()) {
            return;
        }
        String pattern = redisSettings.getKeyPrefix() + CACHE_PREFIX + "*";
        try (Cursor<String> cursor = redisTemplate.scan(
                ScanOptions.scanOptions().match(pattern).count(500).build())) {
            List<String> batch = new ArrayList<>();
            while (cursor.hasNext()) {
                batch.add(cursor.next());
                if (batch.size() >= 200) {
                    redisTemplate.delete(batch);
                    batch.clear();
                }
            }
            if (!batch.isEmpty()) {
                redisTemplate.delete(batch);
            }
            log.info("授权码缓存已全部清空");
        } catch (Exception exception) {
            log.warn("清空授权码缓存失败: {}", exception.getMessage());
        }
    }

    @Transactional
    public AccessTokenVO create(String tenantId, String userId, AccessTokenCreateDTO request) {
        LocalDate expiresOn = request.getExpiresOn();
        if (expiresOn != null && expiresOn.isBefore(LocalDate.now())) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_EXPIRY, "有效期不能早于今天");
        }

        AccessToken token = new AccessToken();
        token.setTenantId(tenantId);
        token.setUserId(userId);
        token.setName(normalizeName(request.getName()));
        // 授权码不再区分只读 / 只写 / 读写，读写能力统一开放，由可访问的数据范围控制权限。
        token.setScope("readwrite");
        token.setResources(joinResources(request.getResources()));
        token.setEnabled(true);
        token.setExpiresOn(expiresOn);
        token.setCode("rt_" + UUID.randomUUID().toString().replace("-", ""));
        tokenMapper.insert(token);
        cacheToken(token);
        // 完整授权码只在创建成功时返回一次，后续列表与详情只返回脱敏值。
        return view(token, true);
    }

    @Transactional
    public void delete(String userId, String id) {
        AccessToken token = tokenMapper.selectById(id);
        if (token == null || !userId.equals(token.getUserId())) {
            throw BusinessException.notFound(ErrorCodes.TOKEN_NOT_FOUND, "授权码不存在或已删除");
        }
        // 逻辑删除：数据库保留记录，查询与校验都会自动排除。
        tokenMapper.deleteById(id);
        evictToken(token.getCode());
    }

    @Transactional
    public AccessTokenVO setEnabled(String userId, String id, boolean enabled) {
        AccessToken token = tokenMapper.selectById(id);
        if (token == null || !userId.equals(token.getUserId())) {
            throw BusinessException.notFound(ErrorCodes.TOKEN_NOT_FOUND, "授权码不存在或已删除");
        }
        AccessToken update = new AccessToken();
        update.setId(id);
        update.setEnabled(enabled);
        tokenMapper.updateById(update);
        token.setEnabled(enabled);
        cacheToken(token);
        return view(token, false);
    }

    /**
     * 供扩展调用：校验授权码是否存在、是否过期、账号是否可用。
     * 该方法不需要登录态，因此 access_token 表在租户拦截器中已被忽略。
     */
    @Transactional
    public TokenValidationVO validate(String rawCode, String ip, String userAgent) {
        String code = rawCode == null ? "" : rawCode.trim();
        if (code.isEmpty()) {
            logUse(null, null, "invalid", code, ip, userAgent);
            return TokenValidationVO.invalid("invalid");
        }
        AccessToken token = loadToken(code);
        if (token == null) {
            logUse(null, null, "invalid", code, ip, userAgent);
            return TokenValidationVO.invalid("invalid");
        }
        // 每次使用（含过期 / 停用）都刷新最近使用时间。
        AccessToken touch = new AccessToken();
        touch.setId(token.getId());
        touch.setLastUsedAt(LocalDateTime.now());
        tokenMapper.updateById(touch);

        if (token.getExpiresOn() != null && token.getExpiresOn().isBefore(LocalDate.now())) {
            logUse(token, null, "expired", code, ip, userAgent);
            return TokenValidationVO.invalid("expired");
        }
        if (Boolean.FALSE.equals(token.getEnabled())) {
            logUse(token, null, "disabled", code, ip, userAgent);
            return TokenValidationVO.invalid("disabled");
        }
        SysUser user = userMapper.selectById(token.getUserId());
        if (user == null || !Boolean.TRUE.equals(user.getEnabled())
                || "CANCELLED".equalsIgnoreCase(user.getStatus())) {
            logUse(token, null, "disabled", code, ip, userAgent);
            return TokenValidationVO.invalid("disabled", "该账号已停用");
        }
        // 封禁之后授权码立即失效：校验时检查 Redis 封禁集合与数据库状态。
        if (banService.isBanned(user)) {
            logUse(token, null, "banned", code, ip, userAgent);
            return TokenValidationVO.invalid("banned", banService.message(user));
        }
        // 维护期间除管理员权限与 TESTER 测试员外，授权码使用一律拒绝。
        if (maintenanceService.isActive()
                && !maintenanceService.isExempt(permissionService.permissionsOf(user.getId()))) {
            logUse(token, user, "maintenance", code, ip, userAgent);
            return TokenValidationVO.invalid("maintenance", maintenanceService.message());
        }

        logUse(token, user, "valid", code, ip, userAgent);

        TokenValidationVO response = new TokenValidationVO();
        response.setValid(true);
        response.setScope("readwrite");
        response.setResources(splitResources(token.getResources()));
        response.setExpiresOn(token.getExpiresOn());
        response.setUserId(user.getId());
        response.setTenantId(user.getTenantId());
        response.setUsername(user.getUsername());
        response.setDisplayName(user.getDisplayName());
        UserProfile profile = profileMapper.selectByUserIdIgnoreTenant(user.getId());
        if (profile != null) {
            response.setAvatarUrl(avatarService.url(user.getId(), profile.getAvatarUrl()));
        }
        return response;
    }

    /**
     * 供 JWT 过滤器使用：授权码作为 Bearer 凭证访问 API。
     * 只做身份解析与最近使用时间刷新，不写使用日志（日志由校验接口记录）。
     */
    public AccessTokenService.TokenAuth authenticate(String rawCode) {
        String code = rawCode == null ? "" : rawCode.trim();
        if (code.isEmpty()) {
            return null;
        }
        AccessToken token = loadToken(code);
        if (token == null
                || Boolean.FALSE.equals(token.getEnabled())
                || (token.getExpiresOn() != null && token.getExpiresOn().isBefore(LocalDate.now()))) {
            return null;
        }
        SysUser user = userMapper.selectById(token.getUserId());
        if (user == null || !Boolean.TRUE.equals(user.getEnabled())
                || "CANCELLED".equalsIgnoreCase(user.getStatus())) {
            return null;
        }
        // 封禁用户仍返回身份信息，由 JWT 过滤器给出明确的封禁提示。
        AccessToken touch = new AccessToken();
        touch.setId(token.getId());
        touch.setLastUsedAt(LocalDateTime.now());
        tokenMapper.updateById(touch);
        return new AccessTokenService.TokenAuth(token, user);
    }

    public List<String> resources(AccessToken token) {
        return splitResources(token == null ? null : token.getResources());
    }

    public AccessTokenLogPageVO logs(String userId, int page, int pageSize, String name, String result) {
        int current = Math.max(1, page);
        int size = Math.min(100, Math.max(1, pageSize));
        String normalizedResult = result == null ? "" : result.trim().toLowerCase(Locale.ROOT);
        String nameKeyword = name == null ? "" : name.trim();
        Page<AccessTokenLog> query = new Page<>(current, size);
        Page<AccessTokenLog> resultPage = logMapper.selectPage(query,
                Wrappers.<AccessTokenLog>lambdaQuery()
                        .eq(AccessTokenLog::getUserId, userId)
                        .like(!nameKeyword.isEmpty(), AccessTokenLog::getTokenName, nameKeyword)
                        .eq(!normalizedResult.isEmpty(), AccessTokenLog::getResult, normalizedResult)
                        .orderByDesc(AccessTokenLog::getCreatedAt));
        List<AccessTokenLogVO> items = resultPage.getRecords().stream()
                .map(log -> {
                    AccessTokenLogVO view = new AccessTokenLogVO();
                    BeanUtils.copyProperties(log, view, "resources");
                    view.setResources(splitResources(log.getResources()));
                    return view;
                })
                .toList();
        return new AccessTokenLogPageVO(items, resultPage.getTotal(), current, size);
    }

    /**
     * 生成 / 启动时把授权码写入 Redis Hash，校验与鉴权优先从 Redis 读取。
     * Redis 未启用时自动退回数据库。
     */
    public void warmCache() {
        if (!cacheEnabled()) {
            return;
        }
        try {
            List<AccessToken> tokens = tokenMapper.selectList(null);
            tokens.forEach(this::cacheToken);
            log.info("授权码缓存已同步: {} 条", tokens.size());
        } catch (Exception exception) {
            log.warn("授权码缓存同步失败: {}", exception.getMessage());
        }
    }

    private AccessToken loadToken(String code) {
        if (cacheEnabled()) {
            AccessToken cached = readCache(code);
            if (cached != null) {
                return cached;
            }
            // 缓存未命中视为无效（启动时会全量同步数据库中的授权码）。
            // 维护开始时清空全部授权码缓存，因此旧授权码会立即失效；
            // 维护期间新建的授权码会重新写入缓存并正常使用。
            return null;
        }
        return selectByCode(code);
    }

    private AccessToken selectByCode(String code) {
        return tokenMapper.selectOne(Wrappers.<AccessToken>lambdaQuery()
                .eq(AccessToken::getCode, code));
    }

    private boolean cacheEnabled() {
        return redisSettings.isEnabled() && redisTemplate != null;
    }

    private String cacheKey(String code) {
        return redisSettings.getKeyPrefix() + CACHE_PREFIX + code;
    }

    private void cacheToken(AccessToken token) {
        if (!cacheEnabled() || token == null || token.getCode() == null) {
            return;
        }
        try {
            Map<String, String> fields = new LinkedHashMap<>();
            fields.put("id", String.valueOf(token.getId()));
            fields.put("tenantId", String.valueOf(token.getTenantId()));
            fields.put("userId", String.valueOf(token.getUserId()));
            fields.put("name", token.getName() == null ? "" : token.getName());
            fields.put("scope", token.getScope() == null ? "" : token.getScope());
            fields.put("resources", token.getResources() == null ? "" : token.getResources());
            fields.put("expiresOn", token.getExpiresOn() == null ? "" : token.getExpiresOn().toString());
            fields.put("enabled", Boolean.FALSE.equals(token.getEnabled()) ? "0" : "1");
            String key = cacheKey(token.getCode());
            redisTemplate.opsForHash().putAll(key, fields);
            if (token.getExpiresOn() == null) {
                redisTemplate.persist(key);
            } else {
                // 到期日当天仍可用：TTL 到次日 00:00 才失效，与有效期覆盖范围一致。
                Duration ttl = Duration.between(LocalDateTime.now(),
                        token.getExpiresOn().plusDays(1).atStartOfDay());
                if (ttl.isNegative() || ttl.isZero()) {
                    // 有效期已过：缓存立即移除，校验时自然按未命中拒绝。
                    redisTemplate.delete(key);
                    return;
                }
                redisTemplate.expire(key, ttl);
            }
        } catch (Exception exception) {
            log.warn("写入授权码缓存失败: {}", exception.getMessage());
        }
    }

    private AccessToken readCache(String code) {
        if (!cacheEnabled()) {
            return null;
        }
        try {
            Map<Object, Object> fields = redisTemplate.opsForHash().entries(cacheKey(code));
            if (fields == null || fields.isEmpty()) {
                return null;
            }
            AccessToken token = new AccessToken();
            token.setId(String.valueOf(fields.get("id")));
            token.setTenantId(String.valueOf(fields.get("tenantId")));
            token.setUserId(String.valueOf(fields.get("userId")));
            token.setName(String.valueOf(fields.get("name")));
            token.setScope(String.valueOf(fields.get("scope")));
            token.setResources(String.valueOf(fields.get("resources")));
            token.setCode(code);
            String expiresOn = String.valueOf(fields.getOrDefault("expiresOn", ""));
            if (!expiresOn.isBlank() && !"null".equals(expiresOn)) {
                token.setExpiresOn(LocalDate.parse(expiresOn));
            }
            token.setEnabled(!"0".equals(String.valueOf(fields.get("enabled"))));
            return token;
        } catch (Exception exception) {
            log.warn("读取授权码缓存失败: {}", exception.getMessage());
            return null;
        }
    }

    private void evictToken(String code) {
        if (!cacheEnabled() || code == null) {
            return;
        }
        try {
            redisTemplate.delete(cacheKey(code));
        } catch (Exception exception) {
            log.warn("删除授权码缓存失败: {}", exception.getMessage());
        }
    }

    private void logUse(AccessToken token, SysUser user, String result,
                        String code, String ip, String userAgent) {
        String tenantId = null;
        String userId = null;
        String tokenId = null;
        String tokenName = null;
        String scope = null;
        String resources = null;
        if (token != null) {
            tokenId = token.getId();
            tokenName = token.getName();
            scope = token.getScope();
            resources = token.getResources();
            tenantId = token.getTenantId();
            userId = token.getUserId();
        }
        if (user != null) {
            userId = user.getId();
            tenantId = user.getTenantId();
        }
        TokenLogMessage message = new TokenLogMessage(tenantId, userId, tokenId, tokenName,
                code.length() > 10 ? code.substring(0, 10) : code,
                scope, resources, result, ip, userAgent);
        // Broker 不可用时降级为同步写库，保证日志不丢。
        if (!publisher.publishTokenLog(message)) {
            logWriter.save(message);
        }
    }

    private AccessTokenVO view(AccessToken token) {
        return view(token, false);
    }

    private AccessTokenVO view(AccessToken token, boolean revealCode) {
        AccessTokenVO view = new AccessTokenVO();
        BeanUtils.copyProperties(token, view, "resources", "code");
        view.setResources(splitResources(token.getResources()));
        String code = token.getCode() == null ? "" : token.getCode();
        view.setCodeMasked(maskCode(code));
        view.setCode(revealCode ? token.getCode() : null);
        return view;
    }

    private String maskCode(String code) {
        if (code == null || code.isBlank()) {
            return "—";
        }
        if (code.length() <= 11) {
            return code;
        }
        return code.substring(0, 7) + "••••" + code.substring(code.length() - 4);
    }

    private String joinResources(List<String> resources) {
        List<String> normalized = resources == null ? List.of() : resources.stream()
                .map(item -> item == null ? "" : item.trim().toLowerCase(Locale.ROOT))
                .filter(RESOURCES::contains)
                .distinct()
                .toList();
        if (normalized.isEmpty()) {
            normalized = DEFAULT_RESOURCES;
        }
        return String.join(",", normalized);
    }

    private List<String> splitResources(String resources) {
        if (resources == null || resources.isBlank()) {
            return DEFAULT_RESOURCES;
        }
        List<String> raw = Arrays.stream(resources.split(","))
                .map(String::trim)
                .filter(item -> !item.isEmpty())
                .toList();
        java.util.LinkedHashSet<String> normalized = raw.stream()
                .filter(RESOURCES::contains)
                .collect(java.util.stream.Collectors.toCollection(java.util.LinkedHashSet::new));
        // 兼容旧授权码：旧版数据范围不含 dashboard / job_fairs / shares / trash，
        // 而是由 applications 一次性覆盖这些模块；新授权码按勾选的具体范围鉴权。
        if (raw.contains("profile") && raw.contains("applications")) {
            normalized.addAll(List.of("dashboard", "job_fairs", "shares", "trash"));
        }
        if (normalized.isEmpty()) {
            return DEFAULT_RESOURCES;
        }
        return new ArrayList<>(normalized);
    }

    private String normalizeName(String name) {
        String value = name == null ? "" : name.trim();
        if (value.isEmpty()) {
            return "快速录入插件";
        }
        return value.length() > 64 ? value.substring(0, 64) : value;
    }
}
