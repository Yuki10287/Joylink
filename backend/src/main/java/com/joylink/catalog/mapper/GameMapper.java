package com.joylink.catalog.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.joylink.catalog.dto.GameQuery;
import com.joylink.catalog.dto.GameWithCategory;
import com.joylink.catalog.entity.Game;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;
import com.joylink.catalog.dto.RentalGameView;
import java.util.List;

@Mapper
public interface GameMapper extends BaseMapper<Game> {
    List<RentalGameView> selectRentalGames(@Param("ids") List<Long> ids);

    IPage<GameWithCategory> selectCatalogPage(IPage<GameWithCategory> page,
                                            @Param("query") GameQuery query,
                                            @Param("publicOnly") boolean publicOnly);

    // 分类归属、上架状态和剩余库存须在同一 UPDATE 中校验并增加占用。
    @Update("""
            UPDATE game SET occupied_stock = occupied_stock + 1
            WHERE id = #{id} AND category_id = #{categoryId}
              AND published = TRUE AND occupied_stock < total_stock
            """)
    int reserve(@Param("id") long id, @Param("categoryId") long categoryId);
}
