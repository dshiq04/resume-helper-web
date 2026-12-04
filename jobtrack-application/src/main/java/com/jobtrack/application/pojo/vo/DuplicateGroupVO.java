package com.jobtrack.application.pojo.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 同公司同岗位重复投递检测分组：
 * 一组代表「同一企业 + 同一岗位（忽略大小写，岗位可空）」下的多条投递记录，
 * 前端据此给出合并 / 清理提示。
 */
@Data
public class DuplicateGroupVO {

    private String companyName;
    private String position;
    private List<DuplicateItem> items;

    @Data
    public static class DuplicateItem {
        private String id;
        private String companyName;
        private String position;
        private String status;
        private String category;
        private Integer year;
        private LocalDateTime appliedAt;
    }
}
