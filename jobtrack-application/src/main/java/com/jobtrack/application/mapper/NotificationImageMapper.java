package com.jobtrack.application.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jobtrack.application.pojo.po.NotificationImage;
import org.apache.ibatis.annotations.Mapper;

/** 媒体文件（media_files，当前用于通知图片）为全局数据，不按租户隔离。 */
@Mapper
@InterceptorIgnore(tenantLine = "true")
public interface NotificationImageMapper extends BaseMapper<NotificationImage> {
}
