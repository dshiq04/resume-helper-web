package com.jobtrack.system.pojo.po;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 结构化个人简历：与 sys_user 一对多，构成账号下的简历库。
 *
 * <p>每份简历有独立名称与表单内容，表单内容以 JSON 文本整体保存，便于教育、工作、
 * 项目等多条目列表自由扩展；visible 控制该份简历是否在公开个人主页上展示，
 * 同一用户最多只有一份处于展示状态。</p>
 */
@Data
@TableName("user_resume")
@Schema(description = "结构化个人简历：对应 user_resume 表，内容保存在 content_json，"
        + "visible 控制是否展示在公开个人主页；同一用户可保存多份")
public class UserResume {

    @Schema(description = "简历记录 ID（雪花算法字符串）", example = "1853216789901234599")
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @JsonIgnore
    private String tenantId;

    @Schema(description = "所属用户 ID，关联 sys_user.id", example = "1853216789901234501")
    private String userId;

    @Schema(description = "简历名称", example = "前端开发简历")
    private String name;

    @Schema(description = "是否展示在公开个人主页上", example = "true")
    private Boolean visible;

    /** 结构化简历 JSON：基础信息、求职意向、教育/工作/项目等多条目列表。 */
    @Schema(description = "结构化简历 JSON 文本，服务端不解析内部字段，按表单整体保存")
    @TableField("content_json")
    private String contentJson;

    @Schema(description = "创建时间", accessMode = Schema.AccessMode.READ_ONLY,
            example = "2026-12-10T09:30:00")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @Schema(description = "最后修改时间", accessMode = Schema.AccessMode.READ_ONLY,
            example = "2026-12-10T09:30:00")
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
