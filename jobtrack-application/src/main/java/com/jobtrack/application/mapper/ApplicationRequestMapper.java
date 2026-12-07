package com.jobtrack.application.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jobtrack.application.pojo.po.ApplicationRequest;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface ApplicationRequestMapper extends BaseMapper<ApplicationRequest> {
}
