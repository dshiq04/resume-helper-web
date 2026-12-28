package com.jobtrack.application.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jobtrack.application.pojo.po.Notification;
import org.apache.ibatis.annotations.Mapper;

/** 通知为全局数据，不按租户隔离。 */
@Mapper
@InterceptorIgnore(tenantLine = "true")
public interface NotificationMapper extends BaseMapper<Notification> {
}
