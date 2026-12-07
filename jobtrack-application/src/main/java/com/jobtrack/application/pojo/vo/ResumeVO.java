package com.jobtrack.application.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Schema(description = "简历文件视图：仅元数据（不含存储路径），被简历列表、上传、详情与修改接口返回；"
        + "文件本体经 GET /api/resume/{id}/file 解密输出，HTML 强制下载防脚本执行")
public class ResumeVO {

    @Schema(description = "简历编号（雪花算法字符串），查详情、改名、删除、下载文件都用它",
            accessMode = Schema.AccessMode.READ_ONLY, example = "1853216789901234567")
    private String id;

    @Schema(description = "简历名称，上传时必填（空白拒绝），最长 255 字符，可改名", example = "2027届后端简历")
    private String name;

    @Schema(description = "标签列表：入库为 JSON 数组字符串，此处解析后返回；"
            + "单个最长 32 字符、最多 12 个、自动去空去重，无标签时为空数组",
            accessMode = Schema.AccessMode.READ_ONLY, example = "[\"后端\", \"秋招\"]")
    private List<String> tags;

    @Schema(description = "上传时的原始文件名（已剥离路径、超长保留末 255 字符），下载时作为文件名展示",
            accessMode = Schema.AccessMode.READ_ONLY, example = "张三-后端开发.pdf")
    private String fileName;

    @Schema(description = "文件类型，取扩展名并转小写；仅支持 pdf / docx / pptx / html / png / jpg / "
            + "jpeg / md，决定下载响应的 Content-Type",
            allowableValues = {"pdf", "docx", "pptx", "html", "png", "jpg", "jpeg", "md"},
            accessMode = Schema.AccessMode.READ_ONLY, example = "pdf")
    private String fileType;

    @Schema(description = "文件原始字节大小（加密存储前的实际内容大小），0 字节文件禁止上传",
            accessMode = Schema.AccessMode.READ_ONLY, example = "358400")
    private Long fileSize;

    @Schema(description = "文件是否加密存储：上传时统一 AES 加密落对象存储，读取时按此标记解密；"
            + "新上传恒为 true", accessMode = Schema.AccessMode.READ_ONLY, example = "true")
    private Boolean encrypted;

    @Schema(description = "是否置顶，置顶简历在列表中优先展示，可修改", example = "false")
    private Boolean pinned;

    @Schema(description = "上传时间，服务器时区的 ISO-8601",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-11-20T09:15:00")
    private LocalDateTime createdAt;

    @Schema(description = "最后修改时间，改名/标签/置顶后刷新",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-12-01T08:20:00")
    private LocalDateTime updatedAt;
}
