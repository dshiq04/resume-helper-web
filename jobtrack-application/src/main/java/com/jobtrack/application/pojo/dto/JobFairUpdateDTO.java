package com.jobtrack.application.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 修改招聘会请求：字段与新增一致。
 *
 * <p>每次修改使用新的 requestId，命中已有记录说明是重复提交，服务端会拒绝。
 * 修改同样要求名称、省市区、详细地点与起止时间合法；仅「未开始」状态允许修改，
 * 即将开始（开始前 1 天内）、进行中或已结束都会被拒绝并回滚事务。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "修改招聘会：PUT /api/job-fairs/{id} 的请求体，字段与新增一致。"
        + "每次修改使用新的 requestId，重复提交会被拒绝")
public class JobFairUpdateDTO extends JobFairCreateDTO {
}
