package com.jobtrack.application.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 通知图片上传结果。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "通知图片上传结果：id 为随机图片 ID，url 可直接写入 Markdown 正文")
public class NotificationImageVO {

    private String id;

    private String url;
}
