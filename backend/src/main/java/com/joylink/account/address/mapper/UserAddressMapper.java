package com.joylink.account.address.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.joylink.account.address.model.UserAddress;

/** 顾客地址持久化边界。 */
@Mapper
public interface UserAddressMapper {

    List<UserAddress> findByUserId(@Param("userId") long userId);

    UserAddress findByIdAndUserId(@Param("id") long id, @Param("userId") long userId);

    /** 锁定账户行，使同一用户的默认地址变更串行化。 */
    int lockUserRow(@Param("userId") long userId);

    int clearDefaultByUserId(@Param("userId") long userId);

    int setDefault(@Param("id") long id, @Param("userId") long userId);

    int insert(UserAddress address);

    int update(UserAddress address);

    int deleteByIdAndUserId(@Param("id") long id, @Param("userId") long userId);
}
