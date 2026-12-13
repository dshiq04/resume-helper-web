package com.jobtrack.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jobtrack.system.pojo.po.MaintenanceRecord;
import org.apache.ibatis.annotations.Mapper;

/**
 * 维护记录。维护记录是全局数据，没有 tenant_id 列，
 * 表名已在 JobTenantLineHandler 中排除租户拦截。
 */
@Mapper
public interface MaintenanceRecordMapper extends BaseMapper<MaintenanceRecord> {
}
