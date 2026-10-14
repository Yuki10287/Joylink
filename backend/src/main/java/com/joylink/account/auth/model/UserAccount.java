package com.joylink.account.auth.model;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Getter;
import lombok.Setter;

/**
 * 数据库中的账户记录。
 *
 * AI 辅助：字段映射骨架经 Codex 协助整理，字段含义和安全边界由项目使用者按
 * user_account 表复核；passwordHash 只在后端内部流转，不进入 API 响应。
 */
@TableName(value = "user_account", autoResultMap = true)
@Getter
@Setter
public class UserAccount {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String email;
    private String passwordHash;
    private String nickname;
    private AccountRole role;
    private AccountStatus status;
}
