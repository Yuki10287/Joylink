package com.joylink.catalog.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.joylink.catalog.dto.GameCatalogItem;
import com.joylink.catalog.dto.GameCatalogPage;
import com.joylink.catalog.model.CatalogQuery;
import com.joylink.catalog.service.GameCatalogService;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(GameCatalogController.class)
// AI 辅助：测试边界经 Codex 协助整理，由项目使用者确认；MockMvc 不连接真实数据库。
class GameCatalogControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private GameCatalogService service;

    @Test
    void listReturnsAnEmptyPageWhenCatalogHasNoData() throws Exception {
        when(service.list(any())).thenReturn(new GameCatalogPage(1, 12, 0, List.of()));

        mockMvc.perform(get("/api/catalog/games"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(12))
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    void listPassesSupportedFiltersToTheService() throws Exception {
        when(service.list(any())).thenReturn(new GameCatalogPage(2, 50, 0, List.of()));

        mockMvc.perform(get("/api/catalog/games")
                        .param("page", "2")
                        .param("size", "100")
                        .param("keyword", "  Mario ")
                        .param("categoryId", "7")
                        .param("languageCode", "zh-CN")
                        .param("players", "4")
                        .param("availableOnly", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(2))
                .andExpect(jsonPath("$.size").value(50));

        ArgumentCaptor<CatalogQuery> queryCaptor = ArgumentCaptor.forClass(CatalogQuery.class);
        verify(service).list(queryCaptor.capture());
        CatalogQuery query = queryCaptor.getValue();
        org.assertj.core.api.Assertions.assertThat(query.getPage()).isEqualTo(2);
        org.assertj.core.api.Assertions.assertThat(query.getSize()).isEqualTo(50);
        org.assertj.core.api.Assertions.assertThat(query.getKeyword()).isEqualTo("Mario");
        org.assertj.core.api.Assertions.assertThat(query.getCategoryId()).isEqualTo(7L);
        org.assertj.core.api.Assertions.assertThat(query.getLanguageCode()).isEqualTo("zh-CN");
        org.assertj.core.api.Assertions.assertThat(query.getPlayers()).isEqualTo(4);
        org.assertj.core.api.Assertions.assertThat(query.isAvailableOnly()).isTrue();
    }

    @Test
    void detailReturnsNotFoundForAnUnavailableGame() throws Exception {
        when(service.findById(999L)).thenReturn(java.util.Optional.empty());

        mockMvc.perform(get("/api/catalog/games/999"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("GAME_NOT_FOUND"));
    }

    @Test
    void detailReturnsThePublicGameFields() throws Exception {
        GameCatalogItem item = new GameCatalogItem(
                3L, 2L, "冒险", "示例游戏", "说明", "/cover.png", 1, 4,
                new BigDecimal("9.90"), new BigDecimal("100.00"), 2, 1,
                List.of("zh-CN"));
        when(service.findById(3L)).thenReturn(java.util.Optional.of(item));

        mockMvc.perform(get("/api/catalog/games/3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(3))
                .andExpect(jsonPath("$.name").value("示例游戏"))
                .andExpect(jsonPath("$.availableQuantity").value(1))
                .andExpect(jsonPath("$.languages[0]").value("zh-CN"));
    }
}
