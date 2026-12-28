package com.jobtrack.application.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jobtrack.application.pojo.po.NotificationRecipient;
import org.apache.ibatis.annotations.Mapper;

/** 通知指定接收人为全局数据，不按租户隔离。 */
@Mapper
@InterceptorIgnore(tenantLine = "true")
public interface NotificationRecipientMapper extends BaseMapper<NotificationRecipient> {
}
