package com.joylink.account.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.joylink.account.auth.model.UserAccount;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface UserAccountMapper extends BaseMapper<UserAccount> {
    default UserAccount findByEmail(String email) {
        return selectOne(Wrappers.<UserAccount>lambdaQuery().eq(UserAccount::getEmail, email));
    }
    default UserAccount findById(long id) { return selectById(id); }
}
