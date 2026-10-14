package com.joylink.shared.audit.model;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName(value = "operation_log", autoResultMap = true)
public class OperationLog {
    @TableId(type = IdType.AUTO) private Long id;
    private LogType logType;
    private Long actorUserId;
    private LogAction action;
    private LogTarget targetType;
    private Long targetId;
    private LogResult result;
    private String detailJson;
}
