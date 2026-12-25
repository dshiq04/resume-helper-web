package com.jobtrack.system.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jobtrack.system.pojo.po.OAuthClientApp;
import org.apache.ibatis.annotations.Mapper;

/** 授权应用为全局配置表，没有 tenant_id 列，不参与租户拦截。 */
@Mapper
@InterceptorIgnore(tenantLine = "true")
public interface OAuthClientAppMapper extends BaseMapper<OAuthClientApp> {
}
