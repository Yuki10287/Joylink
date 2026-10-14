package com.joylink.shared.audit.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.joylink.shared.audit.model.OperationLog;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface OperationLogMapper extends BaseMapper<OperationLog> {}
