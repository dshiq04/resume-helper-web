package com.jobtrack.application.service;

import com.jobtrack.application.pojo.vo.NotificationImageVO;
import com.jobtrack.system.security.AuthPrincipal;
import org.springframework.web.multipart.MultipartFile;

/**
 * 通知正文图片：上传时 AES-256-GCM 加密后写入 S3 兼容对象存储，读取时解密返回。
 */
public interface NotificationImageService {

    NotificationImageVO upload(MultipartFile file, AuthPrincipal operator);

    ImageData read(String imageId);

    /** 删除通知正文中引用的图片记录，并通过 RabbitMQ 异步删除对象存储中的密文文件。 */
    void deleteByContent(String content);

    record ImageData(byte[] data, String contentType) {
    }
}
