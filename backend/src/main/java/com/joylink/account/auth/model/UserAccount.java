package com.joylink.account.auth.model;

/**
 * 数据库中的账户记录。
 *
 * AI 辅助：字段映射骨架经 Codex 协助整理，字段含义和安全边界由项目使用者按
 * user_account 表复核；passwordHash 只在后端内部流转，不进入 API 响应。
 */
public class UserAccount {

    private Long id;
    private String email;
    private String passwordHash;
    private String nickname;
    private String role;
    private String status;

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

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}
