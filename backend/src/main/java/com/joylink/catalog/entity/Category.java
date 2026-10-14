package com.joylink.catalog.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

/** category 表映射；DATETIME 字段按 UTC 解释，业务规则由所属模块服务校验。 */
@Getter
@Setter
@TableName(value = "category", autoResultMap = true)
public class Category {
    @TableId(type = IdType.AUTO)
    private Long id;

    private String name;

    private Boolean enabled;
}
