package com.joylink.catalog.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.joylink.catalog.entity.Category;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface CategoryMapper extends BaseMapper<Category> {
    // 创建、移动游戏和预扣库存共用共享锁，防止分类在事务中被停用或删除。
    @Select("SELECT id, name, enabled FROM category WHERE id = #{id} FOR SHARE")
    Category selectByIdForShare(@Param("id") long id);

    // 分类修改、删除使用排他锁，与游戏维护及库存预扣互斥。
    @Select("SELECT id, name, enabled FROM category WHERE id = #{id} FOR UPDATE")
    Category selectByIdForUpdate(@Param("id") long id);
}
