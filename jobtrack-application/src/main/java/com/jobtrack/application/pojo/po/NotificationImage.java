package com.jobtrack.application.pojo.po;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 通用媒体文件：当前用于通知正文图片。文件先使用 AES-256-GCM 加密再上传到 S3 兼容对象存储，
 * 数据库只保存媒体类型、扩展名、对象 key、真实 MIME 类型等元数据，读取时按随机 ID 解密输出。
 */
@Data
@TableName("media_files")
@Schema(description = "通用媒体文件：AES-256-GCM 加密存储于 S3 兼容对象存储，"
        + "数据库只保存媒体类型、扩展名、对象 key 与元数据；当前用于通知正文图片")
public class NotificationImage {

    @Schema(description = "媒体文件随机 ID（UUID，不含横线），对外图片地址为 /api/notifications/images/{id}")
    @TableId(type = IdType.INPUT)
    private String id;

    @Schema(description = "媒体类型，例如 IMAGE", example = "IMAGE")
    private String mediaType;

    @Schema(description = "文件扩展名（小写，不含点），例如 png / jpg / jpeg / webp / gif",
            example = "png")
    private String extension;

    @Schema(description = "对象存储 key，形如 notifications/images/{id}.enc")
    private String storedName;

    @Schema(description = "图片真实 Content-Type")
    private String contentType;

    @Schema(description = "原始图片字节大小")
    private Long fileSize;

    @Schema(description = "原始文件名")
    private String originalName;

    @Schema(description = "上传管理员用户 ID")
    private String createdBy;

    @Schema(description = "上传时间")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
