package com.joylink.catalog.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import java.math.BigDecimal;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/** game 表映射；DATETIME 字段按 UTC 解释，业务规则由所属模块服务校验。 */
@Getter
@Setter
@TableName(value = "game", autoResultMap = true)
public class Game {
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long categoryId;

    private String name;

    private String coverUrl = "";

    private String description = "";

    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> languages;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<Integer> playerCounts;

    private BigDecimal dailyRent;

    private BigDecimal deposit;

    private Integer totalStock;

    private Integer occupiedStock;

    private Boolean published;
}
