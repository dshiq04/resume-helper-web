package com.jobtrack.application.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jobtrack.application.pojo.po.ShareLink;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface ShareLinkMapper extends BaseMapper<ShareLink> {

    /**
     * 投递分享管理页分页查询：支持按企业名称 / 投递集名称搜索（MySQL 使用 ngram 全文索引）、
     * 启用状态与分享类型筛选，按创建时间倒序。
     */
    Page<ShareLink> selectManagePage(
            Page<ShareLink> page,
            @Param("tenantId") String tenantId,
            @Param("search") String search,
            @Param("enabled") Boolean enabled,
            @Param("shareType") String shareType);
}
