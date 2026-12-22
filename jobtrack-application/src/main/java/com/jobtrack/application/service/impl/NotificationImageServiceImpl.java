package com.jobtrack.application.service.impl;

import com.jobtrack.application.pojo.vo.NotificationImageVO;
import com.jobtrack.application.pojo.po.NotificationImage;
import com.jobtrack.application.mapper.NotificationImageMapper;
import com.jobtrack.application.service.FileCrypto;
import com.jobtrack.application.service.NotificationImageService;
import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
import com.jobtrack.system.security.AuthPrincipal;
import com.jobtrack.system.storage.FileCleanupScheduler;
import com.jobtrack.system.storage.ObjectStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 通知正文图片：AES-256-GCM 加密后上传到 S3 兼容对象存储（未配置时回退本地 data 目录）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationImageServiceImpl implements NotificationImageService {

    private static final String MEDIA_TYPE_IMAGE = "IMAGE";
    private static final Pattern IMAGE_URL_PATTERN =
            Pattern.compile("/api/notifications/images/([A-Za-z0-9]+)");
    private static final Map<String, String> IMAGE_TYPES = Map.of(
            "png", "image/png",
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "webp", "image/webp",
            "gif", "image/gif");
    private static final long MAX_BYTES = 10L * 1024 * 1024;

    private final NotificationImageMapper imageMapper;
    private final FileCrypto fileCrypto;
    private final ObjectStorageService objectStorage;
    private final FileCleanupScheduler fileCleanupScheduler;

    @Override
    @Transactional
    public NotificationImageVO upload(MultipartFile file, AuthPrincipal operator) {
        if (file == null || file.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.FILE_REQUIRED, "请选择要上传的图片");
        }
        if (file.getSize() > MAX_BYTES) {
            throw BusinessException.badRequest(ErrorCodes.FILE_TOO_LARGE, "图片不能超过 10 MB");
        }
        String originalName = sanitizeName(file.getOriginalFilename());
        String extension = extensionOf(originalName);
        String contentType = IMAGE_TYPES.get(extension);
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

        String imageId = UUID.randomUUID().toString().replace("-", "");
        String storedName = "notifications/images/" + imageId + ".enc";
        // 图片明文先加密再上传，对象存储中只保存密文。
        objectStorage.put(storedName, fileCrypto.encrypt(content), "application/octet-stream");
        // 数据库写入失败时清理刚上传的孤儿文件。
        fileCleanupScheduler.deleteOnRollback(storedName);

        NotificationImage image = new NotificationImage();
        image.setId(imageId);
        image.setMediaType(MEDIA_TYPE_IMAGE);
        image.setExtension(extension);
        image.setStoredName(storedName);
        image.setContentType(contentType);
        image.setFileSize((long) content.length);
        image.setOriginalName(originalName.isBlank() ? "image." + extension : originalName);
        image.setCreatedBy(operator == null ? null : operator.id());
        imageMapper.insert(image);
        return new NotificationImageVO(imageId, "/api/notifications/images/" + imageId);
    }

    @Override
    public ImageData read(String imageId) {
        NotificationImage image = imageId == null ? null : imageMapper.selectById(imageId);
        if (image == null) {
            throw BusinessException.notFound(ErrorCodes.FILE_MISSING, "图片不存在");
        }
        byte[] payload = objectStorage.get(image.getStoredName());
        byte[] data = fileCrypto.decrypt(payload);
        return new ImageData(data, image.getContentType());
    }

    @Override
    @Transactional
    public void deleteByContent(String content) {
        if (content == null || content.isBlank()) {
            return;
        }
        Set<String> imageIds = new LinkedHashSet<>();
        Matcher matcher = IMAGE_URL_PATTERN.matcher(content);
        while (matcher.find()) {
            imageIds.add(matcher.group(1));
        }
        for (String imageId : imageIds) {
            NotificationImage image = imageMapper.selectById(imageId);
            if (image == null) {
                continue;
            }
            imageMapper.deleteById(imageId);
            // 事务提交后通过 RabbitMQ 文件清理队列删除 S3 对象；Broker 不可用时自动同步删除。
            fileCleanupScheduler.deleteAfterCommit(image.getStoredName());
        }
    }

    private String sanitizeName(String value) {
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
        return fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
