package com.jobtrack.application.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jobtrack.application.pojo.po.PendingEvent;
import org.apache.ibatis.annotations.Mapper;

/** 仪表盘待处理事项 Mapper。 */
@Mapper
public interface PendingEventMapper extends BaseMapper<PendingEvent> {
}
