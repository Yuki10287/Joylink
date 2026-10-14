package com.joylink.account.auth.model;

import com.baomidou.mybatisplus.annotation.*;

/**
 * 数据库中的账户记录。
 *
 * AI 辅助：字段映射骨架经 Codex 协助整理，字段含义和安全边界由项目使用者按
 * user_account 表复核；passwordHash 只在后端内部流转，不进入 API 响应。
 */
@TableName(value = "user_account", autoResultMap = true)
public class UserAccount {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String email;
    private String passwordHash;
    private String nickname;
    private AccountRole role;
    private AccountStatus status;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public String getNickname() {
        return nickname;
    }

    public void setNickname(String nickname) {
        this.nickname = nickname;
    }

    public AccountRole getRole() {
        return role;
    }

    public void setRole(AccountRole role) {
        this.role = role;
    }

    public AccountStatus getStatus() {
        return status;
    }

    public void setStatus(AccountStatus status) {
        this.status = status;
    }
}
