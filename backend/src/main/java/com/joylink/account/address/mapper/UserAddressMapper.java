package com.joylink.account.address.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.joylink.account.address.model.UserAddress;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface UserAddressMapper extends BaseMapper<UserAddress> {
    default List<UserAddress> findByUserId(long userId) {
        return selectList(Wrappers.<UserAddress>lambdaQuery().eq(UserAddress::getUserId, userId)
                .orderByDesc(UserAddress::getIsDefault, UserAddress::getCreatedAt, UserAddress::getId));
    }
    default UserAddress findByIdAndUserId(long id, long userId) {
        return selectOne(Wrappers.<UserAddress>lambdaQuery().eq(UserAddress::getId, id).eq(UserAddress::getUserId, userId));
    }
    int lockUserRow(@Param("userId") long userId);
    default int clearDefaultByUserId(long userId) {
        return update(null, Wrappers.<UserAddress>lambdaUpdate().eq(UserAddress::getUserId, userId)
                .eq(UserAddress::getIsDefault, true).set(UserAddress::getIsDefault, false));
    }
    default int setDefault(long id, long userId) {
        return update(null, Wrappers.<UserAddress>lambdaUpdate().eq(UserAddress::getId, id)
                .eq(UserAddress::getUserId, userId).set(UserAddress::getIsDefault, true));
    }
    default int update(UserAddress address) {
        return update(address, Wrappers.<UserAddress>lambdaUpdate().eq(UserAddress::getId, address.getId())
                .eq(UserAddress::getUserId, address.getUserId()));
    }
    default int deleteByIdAndUserId(long id, long userId) {
        return delete(Wrappers.<UserAddress>lambdaQuery().eq(UserAddress::getId, id).eq(UserAddress::getUserId, userId));
    }
}
