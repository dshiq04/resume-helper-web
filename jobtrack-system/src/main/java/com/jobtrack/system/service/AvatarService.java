package com.jobtrack.system.service;

/**
 * 头像地址与内容读取。
 */
public interface AvatarService {

    String url(String userId, String key);

    AvatarData read(String userId);

    record AvatarData(byte[] data, String contentType) {
    }
}
