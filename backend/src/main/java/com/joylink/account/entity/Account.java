package com.joylink.account.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.joylink.account.AccountRole;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** account 表映射；DATETIME 字段按 UTC 解释，业务规则由所属模块服务校验。 */
@Getter
@Setter
@TableName(value = "account", autoResultMap = true)
public class Account {
    @TableId(type = IdType.AUTO)
    private Long id;

    private String username;

    private String passwordHash;

    private Long authVersion;

    private String nickname;

    private String email;

    private AccountRole role;

    private LocalDateTime createdAt;
}
