package com.jobtrack.application.pojo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

/**
 * 向投递集中新增投递记录。
 */
@Data
public class ApplicationCollectionItemAddDTO {

    @NotEmpty(message = "请至少选择 1 条投递记录")
    private List<@NotBlank(message = "投递编号不能为空") String> applicationIds;
}
