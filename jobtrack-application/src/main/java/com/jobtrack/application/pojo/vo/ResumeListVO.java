package com.jobtrack.application.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "简历列表：GET /api/resumes 的响应体（结果写 Spring Cache），"
        + "置顶优先、创建时间倒序；管理端按用户查看简历时也复用该结构")
public class ResumeListVO {

    @Schema(description = "简历条目，置顶在前，其余按上传时间倒序；search 参数按名称/文件名/标签模糊过滤",
            accessMode = Schema.AccessMode.READ_ONLY)
    private List<ResumeVO> items;

    @Schema(description = "符合条件的简历总数，等于 items 长度（本接口不分页）",
            accessMode = Schema.AccessMode.READ_ONLY, example = "8")
    private long total;
}
