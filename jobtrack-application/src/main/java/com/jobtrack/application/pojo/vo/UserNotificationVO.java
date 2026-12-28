package com.jobtrack.application.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/** 普通用户通知列表项：名称、查看状态、发布时间。 */
@Data
@Schema(description = "普通用户通知列表项：只返回名称、是否已查看与发布时间，点击名称后按 ID 获取正文")
public class UserNotificationVO {

    private String id;

    private String title;

    private boolean read;

    private LocalDateTime publishedAt;
}
