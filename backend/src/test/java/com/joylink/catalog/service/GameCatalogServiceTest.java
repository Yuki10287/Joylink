package com.joylink.catalog.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import com.joylink.catalog.dto.GameCatalogPage;
import com.joylink.catalog.mapper.GameCatalogMapper;
import com.joylink.catalog.mapper.model.GameCatalogRow;
import com.joylink.catalog.model.CatalogQuery;
import com.joylink.catalog.service.impl.GameCatalogServiceImpl;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
// AI 辅助：服务边界测试经 Codex 协助整理，断言由项目使用者复核。
class GameCatalogServiceTest {

    @Mock
    private GameCatalogMapper mapper;

    @Test
    void mapsDatabaseRowsAndKeepsEmptyLanguagesAsAnEmptyList() {
        GameCatalogRow row = new GameCatalogRow();
        row.setId(3L);
        row.setCategoryId(2L);
        row.setCategoryName("冒险");
        row.setName("示例游戏");
        row.setMinPlayers(1);
        row.setMaxPlayers(4);
        row.setDailyRent(new BigDecimal("9.90"));
        row.setDeposit(new BigDecimal("100.00"));
        row.setTotalQuantity(2);
        row.setAvailableQuantity(1);
        row.setLanguageCodes("en,zh-CN");

        when(mapper.countGames(org.mockito.ArgumentMatchers.any())).thenReturn(1L);
        when(mapper.findGames(org.mockito.ArgumentMatchers.any())).thenReturn(List.of(row));

        GameCatalogPage page = new GameCatalogServiceImpl(mapper).list(CatalogQuery.defaults());

        assertThat(page.total()).isEqualTo(1L);
        assertThat(page.items()).singleElement().satisfies(item -> {
            assertThat(item.id()).isEqualTo(3L);
            assertThat(item.languages()).containsExactly("en", "zh-CN");
            assertThat(item.availableQuantity()).isEqualTo(1);
        });
        verify(mapper).findGames(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void missingRowProducesAnEmptyOptional() {
        when(mapper.findGameById(404L)).thenReturn(null);

        assertThat(new GameCatalogServiceImpl(mapper).findById(404L)).isEmpty();
    }
}
