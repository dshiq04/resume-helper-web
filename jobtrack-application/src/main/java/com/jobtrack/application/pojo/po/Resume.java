package com.jobtrack.application.pojo.po;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("resumes")
@Schema(description = "简历附件：用户上传的一份简历文件的元数据，对应 resumes 表。"
        + "文件本体加密后存入对象存储，本表只保存名称、存储键、类型与大小")
public class Resume {

    @Schema(description = "简历 ID（雪花算法字符串），预览、下载与删除接口使用它",
            example = "1853216789901234574")
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @JsonIgnore
    private String tenantId;

    @Schema(description = "简历名称，必填，最长 255 字符，用于列表展示与搜索",
            example = "后端开发-秋招-张三")
    private String name;

    /** JSON 数组字符串，服务层转换为 List&lt;String&gt;。 */
    @Schema(description = "标签，JSON 字符串数组（如 [\"秋招\",\"后端\"]），"
            + "服务层解析为字符串列表后返回，解析失败按空列表处理", example = "[\"秋招\",\"后端\"]")
    private String tags;

    @Schema(description = "上传时的原始文件名（已清洗非法字符），最长 255 字符",
            example = "resume-backend.pdf")
    private String fileName;

    @Schema(description = "文件在对象存储中的键（形如 resumes/{tenantId}/{随机名}），"
            + "服务端读取文件用，永不出现在接口响应中；租户内唯一",
            accessMode = Schema.AccessMode.READ_ONLY, example = "resumes/1853216789901234500/9f2c1a.pdf")
    private String storedName;

    @Schema(description = "文件扩展名，决定下载时的 Content-Type；"
            + "仅接受 pdf / docx / pptx / html / png / jpg / jpeg / md",
            allowableValues = {"pdf", "docx", "pptx", "html", "png", "jpg", "jpeg", "md"}, example = "pdf")
    private String fileType;

    @Schema(description = "文件字节数（加密前的原始大小），0 字节的文件会被拒绝上传", example = "286720")
    private Long fileSize;

    @Schema(description = "对象存储中的内容是否已加密：当前上传链路固定写入 true，"
            + "读取时据此决定是否调用密钥解密", example = "true")
    private Boolean encrypted;

    @Schema(description = "是否置顶，置顶简历在列表中优先展示", example = "false")
    private Boolean pinned;

    @Schema(description = "上传时间，由 MyBatis-Plus 在插入时自动填充",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-12-01T09:30:00")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @Schema(description = "最后修改时间，每次更新自动刷新",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-12-05T18:12:00")
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
