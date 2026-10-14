package com.joylink.account.auth.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.joylink.account.auth.model.UserAccount;

/**
 * 账户持久化边界。
 *
 * AI 辅助：Mapper 接口经 Codex 协助整理，SQL 参数绑定和字段范围由项目使用者按
 * schema.sql 复核；查询不会返回给前端 password_hash。
 */
@Mapper
public interface UserAccountMapper {

    UserAccount findByEmail(@Param("email") String email);

    UserAccount findById(@Param("id") long id);

    int insert(UserAccount account);
}
