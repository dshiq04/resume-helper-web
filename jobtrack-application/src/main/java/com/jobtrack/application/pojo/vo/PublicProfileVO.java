package com.jobtrack.application.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 公开个人主页视图：账号题头 + 结构化简历 + 公开的投递集 / 投递链接 / 招聘会。
 *
 * <p>只包含访客可见的公开信息；手机号、邮箱、证件号等联系方式不会出现在响应里。</p>
 */
@Data
@Schema(description = "公开个人主页：题头、结构化简历与公开的投递集 / 投递链接 / 招聘会")
public class PublicProfileVO {

    @Schema(description = "用户 ID", accessMode = Schema.AccessMode.READ_ONLY)
    private String userId;

    @Schema(description = "登录用户名", accessMode = Schema.AccessMode.READ_ONLY)
    private String username;

    @Schema(description = "显示昵称", accessMode = Schema.AccessMode.READ_ONLY)
    private String displayName;

    @Schema(description = "头像地址", accessMode = Schema.AccessMode.READ_ONLY)
    private String avatarUrl;

    @Schema(description = "性别：male / female / other", accessMode = Schema.AccessMode.READ_ONLY)
    private String gender;

    @Schema(description = "求职状态：looking / employed / student", accessMode = Schema.AccessMode.READ_ONLY)
    private String jobStatus;

    @Schema(description = "毕业院校", accessMode = Schema.AccessMode.READ_ONLY)
    private String school;

    @Schema(description = "专业", accessMode = Schema.AccessMode.READ_ONLY)
    private String major;

    @Schema(description = "学历", accessMode = Schema.AccessMode.READ_ONLY)
    private String degree;

    @Schema(description = "当前公司", accessMode = Schema.AccessMode.READ_ONLY)
    private String company;

    @Schema(description = "当前职位", accessMode = Schema.AccessMode.READ_ONLY)
    private String title;

    @Schema(description = "目标岗位", accessMode = Schema.AccessMode.READ_ONLY)
    private String targetPosition;

    @Schema(description = "期望薪资", accessMode = Schema.AccessMode.READ_ONLY)
    private String expectedSalary;

    @Schema(description = "所在城市", accessMode = Schema.AccessMode.READ_ONLY)
    private String location;

    @Schema(description = "个人简介", accessMode = Schema.AccessMode.READ_ONLY)
    private String bio;

    @Schema(description = "技能", accessMode = Schema.AccessMode.READ_ONLY)
    private String skills;

    @Schema(description = "结构化简历是否展示在个人主页上（兼容字段，表示首份简历的展示状态）",
            accessMode = Schema.AccessMode.READ_ONLY)
    private Boolean resumeVisible;

    @Schema(description = "当前展示的结构化简历名称（兼容字段，取首份简历）",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String resumeName;

    @Schema(description = "结构化简历 JSON（兼容字段，取首份简历）；未展示且访问者不是本人时为空对象",
            accessMode = Schema.AccessMode.READ_ONLY)
    private Object resume;

    @Schema(description = "公开个人主页展示的简历列表：访客仅拿到展示中的简历，本人预览返回全部简历",
            accessMode = Schema.AccessMode.READ_ONLY)
    private List<PublicResumeVO> resumes = new ArrayList<>();

    @Schema(description = "访问者是否为本人（本人预览时可见未公开的简历）", accessMode = Schema.AccessMode.READ_ONLY)
    private Boolean owner;

    @Schema(description = "账号状态：NORMAL 正常 / BANNED 已封禁 / CANCELLED 已注销（含停用）",
            allowableValues = {"NORMAL", "BANNED", "CANCELLED"},
            accessMode = Schema.AccessMode.READ_ONLY, example = "NORMAL")
    private String accountStatus;

    @Schema(description = "封禁或注销时的提示文案；正常账号为空", accessMode = Schema.AccessMode.READ_ONLY)
    private String accountStatusMessage;

    @Schema(description = "简历数量统计", accessMode = Schema.AccessMode.READ_ONLY, example = "2")
    private Integer resumeCount;

    @Schema(description = "公开投递集数量统计", accessMode = Schema.AccessMode.READ_ONLY, example = "0")
    private Integer collectionCount;

    @Schema(description = "公开投递链接数量统计", accessMode = Schema.AccessMode.READ_ONLY, example = "1")
    private Integer shareCount;

    @Schema(description = "公开招聘会数量统计", accessMode = Schema.AccessMode.READ_ONLY, example = "1")
    private Integer jobFairCount;

    @Schema(description = "公开的投递集", accessMode = Schema.AccessMode.READ_ONLY)
    private List<PublicCollectionVO> collections = new ArrayList<>();

    @Schema(description = "公开的投递链接", accessMode = Schema.AccessMode.READ_ONLY)
    private List<PublicShareVO> shares = new ArrayList<>();

    @Schema(description = "公开的招聘会", accessMode = Schema.AccessMode.READ_ONLY)
    private List<PublicJobFairVO> jobFairs = new ArrayList<>();

    @Data
    @Schema(description = "公开个人主页上的结构化简历")
    public static class PublicResumeVO {
        private String id;
        private String name;
        private Boolean visible;
        private Object content;
    }

    @Data
    @Schema(description = "公开投递集摘要")
    public static class PublicCollectionVO {
        private String id;
        private String name;
        private String shareUuid;
        private Integer itemCount;
        private LocalDateTime updatedAt;
    }

    @Data
    @Schema(description = "公开投递链接摘要")
    public static class PublicShareVO {
        private String shareUuid;
        private String companyName;
        private String position;
        private String status;
        private String category;
        private Integer year;
        private LocalDateTime appliedAt;
    }

    @Data
    @Schema(description = "公开招聘会摘要")
    public static class PublicJobFairVO {
        private String id;
        private String name;
        private String location;
        private Integer companyCount;
        private LocalDateTime startAt;
        private LocalDateTime endAt;
        private String shareUuid;
    }
}
