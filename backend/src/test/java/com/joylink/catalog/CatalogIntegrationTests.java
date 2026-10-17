package com.joylink.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.joylink.account.AccountRole;
import com.joylink.account.entity.Account;
import com.joylink.account.mapper.AccountMapper;
import com.joylink.account.security.AccountPrincipal;
import com.joylink.catalog.dto.CategoryRequest;
import com.joylink.catalog.dto.CreateGameRequest;
import com.joylink.catalog.dto.GameQuery;
import com.joylink.catalog.dto.GameView;
import com.joylink.catalog.dto.StockRequest;
import com.joylink.catalog.entity.Category;
import com.joylink.catalog.entity.Game;
import com.joylink.catalog.mapper.CategoryMapper;
import com.joylink.catalog.mapper.GameMapper;
import com.joylink.catalog.service.CatalogService;
import com.joylink.catalog.service.InventoryService;
import com.joylink.shared.audit.OperationLog;
import com.joylink.shared.audit.OperationLogMapper;
import com.joylink.shared.audit.enums.OperationAction;
import com.joylink.shared.config.MockMvcContextConfiguration;
import com.joylink.shared.error.BusinessException;
import com.joylink.shared.error.ErrorCode;
import jakarta.servlet.http.Cookie;
import jakarta.validation.ConstraintViolationException;
import java.math.BigDecimal;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@EnabledIfEnvironmentVariable(named = "JOYLINK_PERSISTENCE_TEST_DB_URL",
        matches = "jdbc:mysql://127\\.0\\.0\\.1:[0-9]+/joylink_persistence_test")
@SpringBootTest(properties = {
        "spring.config.import=",
        "spring.datasource.url=${JOYLINK_PERSISTENCE_TEST_DB_URL}?connectionTimeZone=Asia/Shanghai&sslMode=DISABLED&allowPublicKeyRetrieval=true",
        "spring.datasource.username=${JOYLINK_TEST_DB_USERNAME:root}",
        "spring.datasource.password=${JOYLINK_TEST_DB_PASSWORD:}"
})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(MockMvcContextConfiguration.class)
class CatalogIntegrationTests {
    @TempDir static Path coverDirectory;

    @DynamicPropertySource
    static void coverConfiguration(DynamicPropertyRegistry properties) {
        properties.add("joylink.catalog.cover-directory", () -> coverDirectory.toString());
    }

    @Autowired CatalogService catalog;
    @Autowired InventoryService inventory;
    @MockitoSpyBean GameMapper games;
    @Autowired CategoryMapper categories;
    @Autowired AccountMapper accounts;
    @Autowired OperationLogMapper logs;
    @Autowired PlatformTransactionManager transactions;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired SqlSessionTemplate sqlSession;
    private GameMapper realGames;
    private long actorId;
    private Account administrator;
    private MockHttpSession admin;
    private TransactionTemplate transaction;

    @BeforeEach
    void setup() throws IOException {
        for (String name : List.of("zelda-tears-of-the-kingdom.jpg", "mario-party-superstars.jpg")) {
            ImageIO.write(new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "jpeg", coverDirectory.resolve(name).toFile());
        }
        realGames = sqlSession.getMapper(GameMapper.class);
        transaction = new TransactionTemplate(transactions);
        var account = new Account();
        account.setUsername("c" + UUID.randomUUID().toString().replace("-", "").substring(0, 24));
        account.setPasswordHash("unused-in-catalog-tests");
        account.setAuthVersion(0L);
        account.setNickname("目录测试管理员");
        account.setEmail("catalog@example.invalid");
        account.setRole(AccountRole.ADMIN);
        accounts.insert(account);
        actorId = account.getId();
        administrator = account;
        useAdmin();
        admin = session(account);
    }

    @AfterEach
    void clearIdentity() {
        accounts.update(Wrappers.<Account>lambdaUpdate().eq(Account::getId, actorId)
                .set(Account::getRole, AccountRole.CUSTOMER));
        SecurityContextHolder.clearContext();
    }

    @Test
    void catalogSortsAllMatchesBeforePagingWithStablePriceTies() throws Exception {
        long category = category(true);
        var expensiveInput = input(category, 2, true);
        expensiveInput.setDailyRent(new BigDecimal("7.50"));
        expensiveInput.setDeposit(new BigDecimal("100.00"));
        var expensive = catalog.createGame(actorId, expensiveInput);
        var cheapInput = input(category, 2, true);
        cheapInput.setDailyRent(new BigDecimal("1.25"));
        cheapInput.setDeposit(new BigDecimal("200.00"));
        var cheap = catalog.createGame(actorId, cheapInput);
        cheapInput.setDeposit(new BigDecimal("40.00"));
        var cheapLater = catalog.createGame(actorId, cheapInput);
        var middleInput = input(category, 2, true);
        middleInput.setDailyRent(new BigDecimal("3.00"));
        middleInput.setDeposit(new BigDecimal("40.00"));
        var middle = catalog.createGame(actorId, middleInput);
        var excludedInput = input(category, 2, false);
        excludedInput.setDailyRent(new BigDecimal("0.10"));
        excludedInput.setDeposit(new BigDecimal("0.10"));
        var hidden = catalog.createGame(actorId, excludedInput);
        excludedInput.setPublished(true);
        excludedInput.setTotalStock(0);
        catalog.createGame(actorId, excludedInput);

        var expectedOrders = Map.of(
                CatalogSort.DEFAULT, List.of(expensive, cheap, cheapLater, middle),
                CatalogSort.DAILY_RENT_ASC, List.of(cheap, cheapLater, middle, expensive),
                CatalogSort.DAILY_RENT_DESC, List.of(expensive, middle, cheap, cheapLater),
                CatalogSort.DEPOSIT_ASC, List.of(cheapLater, middle, expensive, cheap),
                CatalogSort.DEPOSIT_DESC, List.of(cheap, expensive, cheapLater, middle));
        for (var entry : expectedOrders.entrySet()) {
            for (int page = 1; page <= 2; page++) {
                var expected = entry.getValue().subList((page - 1) * 2, page * 2)
                        .stream().map(game -> game.id().toString()).toArray(String[]::new);
                mvc.perform(get("/api/games").param("categoryIds", Long.toString(category))
                                .param("name", "测试").param("languages", "中文").param("playerRanges", "ONE_TO_TWO")
                                .param("available", "true").param("sort", entry.getKey().name())
                                .param("page", Integer.toString(page)).param("pageSize", "2"))
                        .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(4))
                        .andExpect(jsonPath("$.data.page").value(page))
                        .andExpect(jsonPath("$.data.list[*].id").value(org.hamcrest.Matchers.contains(expected)));
            }
        }
        mvc.perform(get("/api/admin/games").session(admin).param("categoryIds", Long.toString(category))
                        .param("sort", CatalogSort.DEPOSIT_ASC.name()).param("pageSize", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(6))
                .andExpect(jsonPath("$.data.list[0].id").value(hidden.id().toString()));
    }

    @Test
    void catalogRejectsUnsupportedSortsAndPublishesSortChoices() throws Exception {
        for (String invalid : List.of("UNKNOWN", "daily_rent DESC", "")) {
            mvc.perform(get("/api/games").param("sort", invalid)).andExpect(status().isBadRequest());
        }
        var document = json.readTree(mvc.perform(get("/api/v3/api-docs"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        var parameters = document.at("/paths/~1games/get/parameters");
        var sort = java.util.stream.StreamSupport.stream(parameters.spliterator(), false)
                .filter(parameter -> parameter.path("name").asText().equals("sort")).findFirst().orElseThrow();
        assertThat(sort.path("required").asBoolean()).isFalse();
        assertThat(sort.at("/schema/default").asText()).isEqualTo("DEFAULT");
        assertThat(json.convertValue(sort.at("/schema/enum"), String[].class))
                .containsExactly("DEFAULT", "DAILY_RENT_ASC", "DAILY_RENT_DESC", "DEPOSIT_ASC", "DEPOSIT_DESC");
    }

    @Test
    void catalogCombinesMultiSelectGroupsAndMatchesCompletePlayerRangesBeforePaging() throws Exception {
        long firstCategory = category(true);
        long secondCategory = category(true);
        long otherCategory = category(true);
        var request = input(firstCategory, 2, true);
        request.setLanguages(List.of("zh-CN"));
        request.setMinPlayers(1);
        request.setMaxPlayers(2);
        var twoPlayers = catalog.createGame(actorId, request);
        request.setCategoryId(secondCategory);
        request.setLanguages(List.of("ja-JP"));
        request.setMinPlayers(1);
        request.setMaxPlayers(4);
        request.setDeposit(new BigDecimal("20.00"));
        var fourPlayers = catalog.createGame(actorId, request);
        request.setCategoryId(firstCategory);
        request.setLanguages(List.of("zh-CN"));
        request.setMinPlayers(1);
        request.setMaxPlayers(1);
        var singlePlayer = catalog.createGame(actorId, request);
        request.setMinPlayers(1);
        request.setMaxPlayers(8);
        var eightPlayers = catalog.createGame(actorId, request);
        request.setMinPlayers(2);
        request.setMaxPlayers(2);
        var exactlyTwoPlayers = catalog.createGame(actorId, request);
        request.setMaxPlayers(8);
        var twoToEightPlayers = catalog.createGame(actorId, request);
        request.setMinPlayers(1);
        request.setMaxPlayers(2);
        request.setLanguages(List.of("fr-FR"));
        catalog.createGame(actorId, request);
        request.setLanguages(List.of("zh-CN"));
        request.setCategoryId(otherCategory);
        catalog.createGame(actorId, request);
        request.setCategoryId(firstCategory);
        request.setPublished(false);
        catalog.createGame(actorId, request);
        request.setPublished(true);
        request.setTotalStock(0);
        catalog.createGame(actorId, request);

        var expected = List.of(fourPlayers, twoPlayers);
        for (int page = 1; page <= 2; page++) {
            mvc.perform(get("/api/games")
                            .param("categoryIds", Long.toString(firstCategory), Long.toString(secondCategory), Long.toString(firstCategory))
                            .param("languages", "zh-CN", "ja-JP", "zh-CN")
                            .param("playerRanges", "ONE_TO_TWO", "ONE_TO_FOUR")
                            .param("available", "true").param("sort", "DEPOSIT_ASC")
                            .param("pageSize", "1").param("page", Integer.toString(page)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(2))
                    .andExpect(jsonPath("$.data.list[0].id").value(expected.get(page - 1).id().toString()));
        }
        var rangeMatches = Map.of(
                CatalogPlayerRange.SINGLE, singlePlayer,
                CatalogPlayerRange.ONE_TO_TWO, twoPlayers,
                CatalogPlayerRange.ONE_TO_FOUR, fourPlayers,
                CatalogPlayerRange.ONE_TO_EIGHT, eightPlayers,
                CatalogPlayerRange.TWO, exactlyTwoPlayers,
                CatalogPlayerRange.TWO_TO_EIGHT, twoToEightPlayers);
        for (var entry : rangeMatches.entrySet()) {
            mvc.perform(get("/api/games")
                            .param("categoryIds", Long.toString(firstCategory), Long.toString(secondCategory))
                            .param("languages", "zh-CN", "ja-JP").param("available", "true")
                            .param("playerRanges", entry.getKey().name()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1))
                    .andExpect(jsonPath("$.data.list[0].id").value(entry.getValue().id().toString()));
        }
    }

    @Test
    void catalogValidatesMultiSelectValuesAndPublishesArrayParameters() throws Exception {
        for (String path : List.of("/api/games", "/api/admin/games")) {
            for (String invalid : List.of("0", "-1", "abc")) {
                mvc.perform(get(path).session(admin).param("categoryIds", "1", invalid))
                        .andExpect(status().isBadRequest());
            }
            mvc.perform(get(path).session(admin).param("languages", "zh-CN", " "))
                    .andExpect(status().isBadRequest());
            mvc.perform(get(path).session(admin).param("playerRanges", "ONE_TO_TWO", "UNKNOWN"))
                    .andExpect(status().isBadRequest());
        }
        var document = json.readTree(mvc.perform(get("/api/v3/api-docs"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        var parameters = document.at("/paths/~1games/get/parameters");
        for (String name : List.of("categoryIds", "languages", "playerRanges")) {
            var parameter = java.util.stream.StreamSupport.stream(parameters.spliterator(), false)
                    .filter(value -> value.path("name").asText().equals(name)).findFirst().orElseThrow();
            assertThat(parameter.at("/schema/type").asText()).isEqualTo("array");
            assertThat(parameter.path("required").asBoolean()).isFalse();
            assertThat(parameter.at("/schema/items/type").asText()).isEqualTo("string");
            if (name.equals("playerRanges")) {
                assertThat(json.convertValue(parameter.at("/schema/items/enum"), String[].class))
                        .containsExactly("SINGLE", "ONE_TO_TWO", "ONE_TO_FOUR", "ONE_TO_EIGHT", "TWO", "TWO_TO_EIGHT");
            }
        }
    }

    @Test
    void publicCatalogFiltersAndPaginatesWithStringIdsAndAmounts() throws Exception {
        long category = category(true);
        var first = game(category, 2, true);
        var second = game(category, 0, true);
        var hidden = game(category, 2, false);
        long disabled = category(false);
        game(disabled, 3, true);
        mvc.perform(get("/api/games").param("categoryIds", Long.toString(category))
                        .param("pageSize", "1").param("name", "测试").param("languages", "中文").param("playerRanges", "ONE_TO_TWO"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.pageSize").value(1))
                .andExpect(jsonPath("$.data.list[0].id").value(first.id().toString()))
                .andExpect(jsonPath("$.data.list[0].categoryId").value(Long.toString(category)))
                .andExpect(jsonPath("$.data.list[0].categoryName").value("目录测试分类"))
                .andExpect(jsonPath("$.data.list[0].languages").value(org.hamcrest.Matchers.contains("中文", "English")))
                .andExpect(jsonPath("$.data.list[0].minPlayers").value(1))
                .andExpect(jsonPath("$.data.list[0].maxPlayers").value(2))
                .andExpect(jsonPath("$.data.list[0].playerCounts").doesNotExist())
                .andExpect(jsonPath("$.data.list[0].dailyRent").value("2.50"))
                .andExpect(jsonPath("$.data.list[0].deposit").value("80.00"))
                .andExpect(jsonPath("$.data.list[0].availableStock").value(2))
                .andExpect(jsonPath("$.data.list[0].totalStock").doesNotExist())
                .andExpect(jsonPath("$.data.list[0].occupiedStock").doesNotExist());
        mvc.perform(get("/api/games").param("categoryIds", Long.toString(category)).param("available", "false"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list[0].id").value(second.id().toString()));
        mvc.perform(get("/api/games").param("categoryIds", Long.toString(category)).param("available", "true"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1));
        mvc.perform(get("/api/games").param("languages", "中文\" OR 1=1 --"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(0));
        mvc.perform(get("/api/games").param("categoryIds", Long.toString(disabled)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(0));
        mvc.perform(get("/api/games/" + hidden.id())).andExpect(status().isNotFound());
        mvc.perform(get("/api/admin/games/" + hidden.id()).session(admin)).andExpect(status().isOk());
        mvc.perform(get("/api/games/" + first.id())).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.availableStock").value(2))
                .andExpect(jsonPath("$.data.totalStock").doesNotExist())
                .andExpect(jsonPath("$.data.occupiedStock").doesNotExist());
        mvc.perform(get("/api/admin/games/" + first.id()).session(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalStock").value(2))
                .andExpect(jsonPath("$.data.occupiedStock").value(0));
        assertThat(catalog.listCategories(true)).noneMatch(item -> item.id() == disabled);
        useAdmin();
        assertThat(catalog.listCategories(false)).anyMatch(item -> item.id() == disabled);
    }

    @Test
    void catalogKeepsEveryGameWhenCategoryNamesRepeat() throws Exception {
        long firstCategory = category(true);
        long secondCategory = category(true);
        var first = game(firstCategory, 2, true);
        var second = game(firstCategory, 0, true);
        var third = game(secondCategory, 3, true);
        String name = "分页重复分类-" + UUID.randomUUID();
        jdbc.update("UPDATE game SET name = ? WHERE id IN (?, ?, ?)",
                name, first.id(), second.id(), third.id());

        for (String path : List.of("/api/games", "/api/admin/games")) {
            mvc.perform(get(path).session(admin).param("name", name).param("pageSize", "2"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(3))
                    .andExpect(jsonPath("$.data.list[*].id").value(org.hamcrest.Matchers.contains(
                            first.id().toString(), second.id().toString())));
            mvc.perform(get(path).session(admin).param("name", name).param("pageSize", "2").param("page", "2"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(3))
                    .andExpect(jsonPath("$.data.list[*].id").value(org.hamcrest.Matchers.contains(third.id().toString())));
            mvc.perform(get(path).session(admin).param("name", name).param("pageSize", "10"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.list[*].id").value(
                            org.hamcrest.Matchers.contains(first.id().toString(), second.id().toString(), third.id().toString())));
        }
    }

    @Test
    void catalogPaginationPreservesTotalsAndAdminVisibility() throws Exception {
        long category = category(true);
        game(category, 2, true);
        var second = game(category, 0, true);
        var hidden = game(category, 2, false);
        long disabled = catalog.createCategory(actorId, new CategoryRequest("停用分类", false)).id();
        var disabledGame = game(disabled, 1, true);
        mvc.perform(get("/api/games").param("categoryIds", Long.toString(category))
                        .param("page", "2").param("pageSize", "1").param("name", " "))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.page").value(2)).andExpect(jsonPath("$.data.pageSize").value(1))
                .andExpect(jsonPath("$.data.list.length()").value(1))
                .andExpect(jsonPath("$.data.list[0].id").value(second.id().toString()));
        mvc.perform(get("/api/games").param("categoryIds", Long.toString(category))
                        .param("page", "3").param("pageSize", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.page").value(3)).andExpect(jsonPath("$.data.list").isEmpty());
        mvc.perform(get("/api/admin/games").session(admin).param("categoryIds", Long.toString(category))
                        .param("page", "3").param("pageSize", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.list[0].id").value(hidden.id().toString()));
        mvc.perform(get("/api/admin/games").session(admin).param("categoryIds", Long.toString(disabled)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list[0].id").value(disabledGame.id().toString()))
                .andExpect(jsonPath("$.data.list[0].categoryName").value("停用分类"));
    }

    @Test
    void onlyAdminsCanManageCatalogAndWritesRequireCsrf() throws Exception {
        long category = category(true);
        mvc.perform(get("/api/admin/games")).andExpect(status().isUnauthorized());
        var customer = accounts.selectById(actorId);
        customer.setRole(AccountRole.CUSTOMER);
        mvc.perform(get("/api/admin/categories").session(session(customer))).andExpect(status().isForbidden());
        write(put("/api/admin/categories/" + category).session(session(customer)),
                Map.of("name", "越权", "enabled", false)).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/categories").session(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"缺少 CSRF\",\"enabled\":true}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_TOKEN_INVALID"));
        write(post("/api/admin/categories").session(admin), Map.of("name", "合法分类", "enabled", true))
                .andExpect(status().isCreated());
        mvc.perform(delete("/api/games/1").session(admin)).andExpect(status().isForbidden());
    }

    @Test
    void playerRangesValidateBothBoundsAndRoundTripInPublicAndAdminViews() throws Exception {
        var request = input(category(true), 2, true);
        request.setMinPlayers(2);
        request.setMaxPlayers(8);
        var created = write(post("/api/admin/games").session(admin), request)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.minPlayers").value(2))
                .andExpect(jsonPath("$.data.maxPlayers").value(8))
                .andExpect(jsonPath("$.data.playerCounts").doesNotExist()).andReturn();
        String id = json.readTree(created.getResponse().getContentAsString()).at("/data/id").asText();
        mvc.perform(get("/api/games/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.minPlayers").value(2))
                .andExpect(jsonPath("$.data.maxPlayers").value(8));
        request.setMaxPlayers(2);
        write(put("/api/admin/games/" + id).session(admin), request)
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.maxPlayers").value(2));
        mvc.perform(get("/api/admin/games/" + id).session(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.minPlayers").value(2))
                .andExpect(jsonPath("$.data.maxPlayers").value(2));
        for (String field : List.of("minPlayers", "maxPlayers")) {
            var body = json.valueToTree(request);
            ((com.fasterxml.jackson.databind.node.ObjectNode) body).remove(field);
            write(post("/api/admin/games").session(admin), body).andExpect(status().isBadRequest());
            ((com.fasterxml.jackson.databind.node.ObjectNode) body).put(field, 0);
            write(post("/api/admin/games").session(admin), body).andExpect(status().isBadRequest());
        }
        request.setMinPlayers(3);
        write(put("/api/admin/games/" + id).session(admin), request)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        useAdmin();
        assertThatThrownBy(() -> catalog.createGame(actorId, request)).isInstanceOf(ConstraintViolationException.class);
    }

    @Test
    void validationRejectsInvalidMoneyCollectionsAndPagination() throws Exception {
        long category = category(true);
        var input = input(category, 2, true);
        input.setDailyRent(new BigDecimal("1.234"));
        input.setDeposit(new BigDecimal("-1"));
        input.setLanguages(List.of("中文", "中文"));
        input.setMinPlayers(0);
        input.setMaxPlayers(0);
        write(post("/api/admin/games").session(admin), input).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.length()").value(5));
        input.setDailyRent(new BigDecimal("10000000000"));
        var invalid = input;
        useAdmin();
        assertThatThrownBy(() -> catalog.createGame(actorId, invalid)).isInstanceOf(ConstraintViolationException.class);
        input = input(category, 2, true);
        input.setLanguages(List.of());
        input.setMinPlayers(1);
        input.setMaxPlayers(1);
        write(post("/api/admin/games").session(admin), input).andExpect(status().isBadRequest());
        write(put("/api/admin/games/1/stock").session(admin), Map.of("totalStock", -1))
                .andExpect(status().isBadRequest());
        write(put("/api/admin/games/1/stock").session(admin), Map.of("totalStock", 1.5))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        var fractionalPlayers = json.valueToTree(input(category, 2, true));
        ((com.fasterxml.jackson.databind.node.ObjectNode) fractionalPlayers).put("minPlayers", 1.5);
        write(post("/api/admin/games").session(admin), fractionalPlayers)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        mvc.perform(get("/api/games").param("page", "0").param("pageSize", "101"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mvc.perform(get("/api/games").param("page", "9007199254740992"))
                .andExpect(status().isBadRequest());
        var zero = input(category, 0, false);
        zero.setDailyRent(BigDecimal.ZERO);
        zero.setDeposit(BigDecimal.ZERO);
        write(post("/api/admin/games").session(admin), zero).andExpect(status().isCreated());
    }

    @Test
    void nonemptyCategoryCannotBeDeletedEvenWhenAllGamesUnpublished() {
        long category = category(true);
        game(category, 2, false);
        assertBusiness(() -> catalog.deleteCategory(actorId, category), ErrorCode.CATEGORY_NOT_EMPTY);
        catalog.updateCategory(actorId, category, new CategoryRequest("已停用", false));
        assertThat(categories.selectById(category).getEnabled()).isFalse();
        long empty = category(true);
        catalog.deleteCategory(actorId, empty);
        assertThat(categories.selectById(empty)).isNull();
        assertThat(logs.selectList(Wrappers.<OperationLog>lambdaQuery()
                .eq(OperationLog::getEntityId, empty).eq(OperationLog::getAction, OperationAction.CATEGORY_DELETED)))
                .hasSize(1);
    }

    @Test
    void stockChangesPreserveOccupationsAndRecordTargetTotalAndLockedOccupation() {
        var game = game(category(true), 10, true);
        transaction.executeWithoutResult(status -> inventory.reserve(List.of(game.id())));
        catalog.changeStock(actorId, game.id(), new StockRequest(1));
        assertBusiness(() -> catalog.changeStock(actorId, game.id(), new StockRequest(0)), ErrorCode.STOCK_BELOW_OCCUPIED);
        catalog.changeStock(actorId, game.id(), new StockRequest(1));
        assertStock(game.id(), 1, 1);
        var records = logs.selectList(Wrappers.<OperationLog>lambdaQuery().eq(OperationLog::getEntityId, game.id())
                .eq(OperationLog::getAction, OperationAction.GAME_STOCK_CHANGED).orderByAsc(OperationLog::getId));
        assertThat(records).hasSize(2);
        assertThat(records.get(0).getDetail().path("totalStock").asInt()).isEqualTo(1);
        assertThat(records.get(0).getDetail().path("occupiedStock").asInt()).isEqualTo(1);
        assertThat(records.get(1).getDetail().path("totalStock").asInt()).isEqualTo(1);
    }

    @Test
    void parallelReservationsForLastCopyHaveOnlyOneWinner() throws Exception {
        var game = game(category(true), 1, true);
        var executor = Executors.newFixedThreadPool(2);
        var barrier = new CyclicBarrier(2);
        Callable<String> task = () -> {
            barrier.await(10, TimeUnit.SECONDS);
            return reserveResult(game.id());
        };
        try {
            var first = submit(executor, task);
            var second = submit(executor, task);
            assertThat(List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder("SUCCESS", "INSUFFICIENT_STOCK");
            assertStock(game.id(), 1, 1);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void stockDecreaseBeforeReservationRejectsReservationAfterWaitingForTheRow() throws Exception {
        var game = game(category(true), 2, true);
        transaction.executeWithoutResult(status -> inventory.reserve(List.of(game.id())));
        var executor = Executors.newSingleThreadExecutor();
        try {
            Future<String> pending = transaction.execute(status -> {
                catalog.changeStock(actorId, game.id(), new StockRequest(1));
                var future = submit(executor, () -> reserveResult(game.id()));
                awaitDatabaseLockWait();
                return future;
            });
            assertThat(pending.get(10, TimeUnit.SECONDS)).isEqualTo("INSUFFICIENT_STOCK");
            assertStock(game.id(), 1, 1);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void reservationBeforeStockDecreaseRejectsDecreaseAfterWaitingForTheRow() throws Exception {
        var game = game(category(true), 2, true);
        transaction.executeWithoutResult(status -> inventory.reserve(List.of(game.id())));
        var executor = Executors.newSingleThreadExecutor();
        try {
            Future<String> pending = transaction.execute(status -> {
                inventory.reserve(List.of(game.id()));
                var future = submit(executor, () -> {
                    try {
                        catalog.changeStock(actorId, game.id(), new StockRequest(1));
                        return "SUCCESS";
                    } catch (BusinessException exception) {
                        return exception.getCode().name();
                    }
                });
                awaitDatabaseLockWait();
                return future;
            });
            assertThat(pending.get(10, TimeUnit.SECONDS)).isEqualTo("STOCK_BELOW_OCCUPIED");
            assertStock(game.id(), 2, 2);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void batchFailureRollsBackEarlierOccupationAndSnapshotsUseCurrentPrice() {
        long category = category(true);
        var first = game(category, 1, true);
        var empty = game(category, 0, true);
        assertBusiness(() -> transaction.executeWithoutResult(status -> inventory.reserve(List.of(first.id(), empty.id()))),
                ErrorCode.INSUFFICIENT_STOCK);
        assertStock(first.id(), 1, 0);
        var edit = input(category, 1, true);
        edit.setDailyRent(new BigDecimal("4.30"));
        catalog.updateGame(actorId, first.id(), edit);
        var snapshots = transaction.execute(status -> inventory.reserve(List.of(first.id())));
        assertThat(snapshots.get(0).dailyRent()).isEqualByComparingTo("4.30");
        assertThatThrownBy(() -> inventory.reserve(List.of(first.id())))
                .isInstanceOf(IllegalTransactionStateException.class);
        assertBusiness(() -> transaction.executeWithoutResult(status -> inventory.reserve(List.of(first.id(), first.id()))),
                ErrorCode.INVALID_REQUEST);
    }

    @Test
    void releaseWorksAfterUnpublishingAndDisablingButCannotUnderflow() {
        long category = category(true);
        var game = game(category, 1, true);
        transaction.executeWithoutResult(status -> inventory.reserve(List.of(game.id())));
        catalog.updateGame(actorId, game.id(), input(category, 1, false));
        catalog.updateCategory(actorId, category, new CategoryRequest("停用", false));
        assertBusiness(() -> transaction.executeWithoutResult(status -> inventory.reserve(List.of(game.id()))),
                ErrorCode.GAME_NOT_RENTABLE);
        transaction.executeWithoutResult(status -> inventory.release(List.of(game.id())));
        assertStock(game.id(), 1, 0);
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> inventory.release(List.of(game.id()))))
                .isInstanceOf(IllegalStateException.class);
        assertStock(game.id(), 1, 0);
    }

    @Test
    void releaseFailureRollsBackEarlierReleaseInTheSameTransaction() {
        long category = category(true);
        var occupied = game(category, 1, true);
        var empty = game(category, 1, true);
        transaction.executeWithoutResult(status -> inventory.reserve(List.of(occupied.id())));
        assertThatThrownBy(() -> transaction.executeWithoutResult(status ->
                inventory.release(List.of(occupied.id(), empty.id())))).isInstanceOf(IllegalStateException.class);
        assertStock(occupied.id(), 1, 1);
        assertStock(empty.id(), 1, 0);
    }

    @Test
    void serviceRejectsCustomerManagementAndNestedRetryTransactions() {
        var customer = accounts.selectById(actorId);
        customer.setRole(AccountRole.CUSTOMER);
        var principal = new AccountPrincipal(customer);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()));
        assertThatThrownBy(() -> catalog.createCategory(actorId, new CategoryRequest("越权", true)))
                .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
        assertThatThrownBy(() -> catalog.listCategories(false))
                .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
        useAdmin();
        long category = category(true);
        var game = game(category, 1, true);
        assertThatThrownBy(() -> transaction.executeWithoutResult(status ->
                catalog.updateGame(actorId, game.id(), input(category, 1, true))))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void detailUsesOneSnapshotWhileGameMovesAndItsOldCategoryIsDeleted() throws Exception {
        long original = category(true);
        long target = category(true);
        var game = game(original, 1, true);
        var read = new CountDownLatch(1);
        var resume = new CountDownLatch(1);
        var pauseOnce = new AtomicBoolean(true);
        doAnswer(invocation -> {
            Object result = realGames.selectById((java.io.Serializable) invocation.getArgument(0));
            if (pauseOnce.compareAndSet(true, false)) {
                read.countDown();
                if (!resume.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Catalog read timed out");
            }
            return result;
        }).when(games).selectById(game.id());
        var executor = Executors.newSingleThreadExecutor();
        try {
            var pending = submit(executor, () -> catalog.getGame(game.id(), true));
            awaitRead(read, pending);
            catalog.updateGame(actorId, game.id(), input(target, 1, true));
            catalog.deleteCategory(actorId, original);
            resume.countDown();
            var view = pending.get(10, TimeUnit.SECONDS);
            assertThat(view.categoryId()).isEqualTo(original);
            assertThat(view.categoryName()).isEqualTo("目录测试分类");
            assertThat(catalog.getGame(game.id(), true).categoryId()).isEqualTo(target);
        } finally {
            resume.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void reservationCategoryChangeRollsBackAllEarlierOccupations() throws Exception {
        long original = category(true);
        long target = category(true);
        var first = game(original, 1, true);
        var moving = game(original, 1, true);
        var ids = List.of(first.id(), moving.id());
        var read = new CountDownLatch(1);
        var resume = new CountDownLatch(1);
        var pauseOnce = new AtomicBoolean(true);
        doAnswer(invocation -> {
            Object result = realGames.selectByIds(invocation.getArgument(0));
            if (pauseOnce.compareAndSet(true, false)) {
                read.countDown();
                if (!resume.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Reservation test timed out");
            }
            return result;
        }).when(games).selectByIds(ids);
        var executor = Executors.newSingleThreadExecutor();
        try {
            var pending = submit(executor, () -> transaction.execute(status -> inventory.reserve(ids)));
            awaitRead(read, pending);
            catalog.updateGame(actorId, moving.id(), input(target, 1, true));
            resume.countDown();
            assertThatThrownBy(() -> pending.get(10, TimeUnit.SECONDS))
                    .hasCauseInstanceOf(CategoryChangedException.class);
            assertStock(first.id(), 1, 0);
            assertStock(moving.id(), 1, 0);
        } finally {
            resume.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void pagedListKeepsCategoryNamesFromTheSameSnapshot() throws Exception {
        long original = category(true);
        long target = category(true);
        var game = game(original, 1, true);
        var read = new CountDownLatch(1);
        var resume = new CountDownLatch(1);
        var pauseOnce = new AtomicBoolean(true);
        doAnswer(invocation -> {
            Object result = realGames.selectCatalogPage(invocation.getArgument(0),
                    invocation.getArgument(1), invocation.getArgument(2));
            if (pauseOnce.compareAndSet(true, false)) {
                read.countDown();
                if (!resume.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Catalog page read timed out");
            }
            return result;
        }).when(games).selectCatalogPage(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyBoolean());
        var query = new GameQuery();
        query.setCategoryIds(List.of(original));
        var executor = Executors.newSingleThreadExecutor();
        try {
            var pending = submit(executor, () -> catalog.listGames(query, true));
            awaitRead(read, pending);
            catalog.updateGame(actorId, game.id(), input(target, 1, true));
            catalog.deleteCategory(actorId, original);
            resume.countDown();
            var page = pending.get(10, TimeUnit.SECONDS);
            assertThat(page.total()).isEqualTo(1);
            assertThat(page.list().get(0).categoryId()).isEqualTo(original);
            assertThat(page.list().get(0).categoryName()).isEqualTo("目录测试分类");
        } finally {
            resume.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void operationLogFailureRollsBackGameAndStockChanges() {
        long category = category(true);
        long nonexistentActor = Long.MAX_VALUE;
        long before = games.selectCount(null);
        assertThatThrownBy(() -> catalog.createGame(nonexistentActor, input(category, 2, true)))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThat(games.selectCount(null)).isEqualTo(before);
        var game = game(category, 2, true);
        assertThatThrownBy(() -> catalog.changeStock(nonexistentActor, game.id(), new StockRequest(4)))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertStock(game.id(), 2, 0);
    }

    @Test
    void movingGameIntoCategoryMakesConcurrentDeletionFailAfterItAcquiresTheLock() throws Exception {
        long source = category(true);
        long target = category(true);
        var game = game(source, 1, true);
        var updated = new CountDownLatch(1);
        var commit = new CountDownLatch(1);
        doAnswer(invocation -> {
            Object result = realGames.updateById((Game) invocation.getArgument(0));
            updated.countDown();
            if (!commit.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Category move timed out");
            return result;
        }).when(games).updateById(org.mockito.ArgumentMatchers.<Game>argThat(value -> value.getId().equals(game.id())));
        var executor = Executors.newFixedThreadPool(2);
        try {
            var moving = submit(executor, () -> catalog.updateGame(actorId, game.id(), input(target, 1, true)));
            awaitRead(updated, moving);
            var pending = submit(executor, () -> {
                try {
                    catalog.deleteCategory(actorId, target);
                    return "SUCCESS";
                } catch (BusinessException exception) {
                    return exception.getCode().name();
                }
            });
            awaitDatabaseLockWait();
            commit.countDown();
            moving.get(10, TimeUnit.SECONDS);
            assertThat(pending.get(10, TimeUnit.SECONDS)).isEqualTo("CATEGORY_NOT_EMPTY");
            assertThat(games.selectById(game.id()).getCategoryId()).isEqualTo(target);
        } finally {
            commit.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void deletingEmptyCategoryBeforeMoveRejectsMoveWithoutChangingGame() throws Exception {
        long source = category(true);
        long target = category(true);
        var game = game(source, 1, true);
        var executor = Executors.newSingleThreadExecutor();
        try {
            Future<String> pending = transaction.execute(status -> {
                catalog.deleteCategory(actorId, target);
                var future = submit(executor, () -> {
                    try {
                        catalog.updateGame(actorId, game.id(), input(target, 1, true));
                        return "SUCCESS";
                    } catch (BusinessException exception) {
                        return exception.getCode().name();
                    }
                });
                awaitDatabaseLockWait();
                return future;
            });
            assertThat(pending.get(10, TimeUnit.SECONDS)).isEqualTo("RESOURCE_NOT_FOUND");
            assertThat(games.selectById(game.id()).getCategoryId()).isEqualTo(source);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void gameUpdateRetriesWhenObservedCategoryChangesBeforeCategoryLocks() throws Exception {
        long original = category(true);
        long target = category(true);
        long intervening = category(true);
        var game = game(original, 1, true);
        var observed = new CountDownLatch(1);
        var resume = new CountDownLatch(1);
        var pauseOnce = new AtomicBoolean(true);
        doAnswer(invocation -> {
            Object result = realGames.selectById((java.io.Serializable) invocation.getArgument(0));
            if (pauseOnce.compareAndSet(true, false)) {
                observed.countDown();
                if (!resume.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Category test timed out");
            }
            return result;
        }).when(games).selectById(game.id());
        var executor = Executors.newSingleThreadExecutor();
        try {
            var pending = submit(executor, () -> catalog.updateGame(actorId, game.id(), input(target, 1, true)));
            awaitRead(observed, pending);
            catalog.updateGame(actorId, game.id(), input(intervening, 1, true));
            resume.countDown();
            assertThat(pending.get(10, TimeUnit.SECONDS).categoryId()).isEqualTo(target);
            assertThat(logs.selectCount(Wrappers.<OperationLog>lambdaQuery()
                    .eq(OperationLog::getEntityId, game.id()).eq(OperationLog::getAction, OperationAction.GAME_UPDATED)))
                    .isEqualTo(2);
        } finally {
            resume.countDown();
            executor.shutdownNow();
        }
    }

    private long category(boolean enabled) {
        useAdmin();
        return catalog.createCategory(actorId, new CategoryRequest("目录测试分类", enabled)).id();
    }

    private GameView game(long category, int stock, boolean published) {
        return catalog.createGame(actorId, input(category, stock, published));
    }

    @Test
    void uploadedCoverIsPublicAndGameDetailsRequireStoredCoverAndDescription() throws Exception {
        var bytes = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(2, 2, java.awt.image.BufferedImage.TYPE_INT_RGB), "png", bytes);
        var csrf = mvc.perform(get("/api/auth/csrf")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        var file = new org.springframework.mock.web.MockMultipartFile("file", "../cover.jpg", "image/jpeg", bytes.toByteArray());
        var uploaded = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/api/admin/game-covers")
                .file(file).session(admin).cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue()))
                .andExpect(status().isCreated()).andReturn();
        String coverUrl = json.readTree(uploaded.getResponse().getContentAsByteArray()).at("/data/coverUrl").asText();
        assertThat(coverUrl).matches("/api/media/covers/[a-f0-9-]+\\.png");
        mvc.perform(get(coverUrl)).andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().contentType("image/png"));
        useAdmin();
        var request = input(category(true), 2, true);
        request.setCoverUrl(coverUrl);
        request.setDescription("第一行简介\n第二行简介");
        var saved = catalog.createGame(actorId, request);
        mvc.perform(get("/api/games/" + saved.id())).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.coverUrl").value(coverUrl))
                .andExpect(jsonPath("$.data.description").value(request.getDescription()));
        mvc.perform(get("/api/games").param("categoryIds", saved.categoryId().toString())).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list[0].coverUrl").value(coverUrl));
        for (String invalid : List.of("", " ", "/api/media/covers/missing.png", "https://example.test/image.png", "/api/media/covers/../secrets.png")) {
            request.setCoverUrl(invalid);
            write(put("/api/admin/games/" + saved.id()).session(admin), request).andExpect(status().isBadRequest());
        }
        request.setCoverUrl(coverUrl);
        for (String invalid : List.of("", " ", "文".repeat(2001))) {
            request.setDescription(invalid);
            write(post("/api/admin/games").session(admin), request).andExpect(status().isBadRequest());
        }
        request.setDescription("更新后的完整简介");
        request.setCoverUrl("/api/media/covers/mario-party-superstars.jpg");
        write(put("/api/admin/games/" + saved.id()).session(admin), request).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.coverUrl").value(request.getCoverUrl()));
        assertThat(games.selectById(saved.id()).getDescription()).isEqualTo(request.getDescription());
        // 上传新文件不替换旧文件，保存失败或其他游戏引用原封面时仍可访问。
        mvc.perform(get(coverUrl)).andExpect(status().isOk());
    }

    @Test
    void coverUploadRejectsInvalidImagesAndRequiresAdminAndCsrf() throws Exception {
        var csrf = mvc.perform(get("/api/auth/csrf")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        var file = new org.springframework.mock.web.MockMultipartFile("file", "fake.png", "image/png", "not an image".getBytes());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/api/admin/game-covers")
                .file(file).session(admin).cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue()))
                .andExpect(status().isBadRequest());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/api/admin/game-covers")
                .file(file).session(admin)).andExpect(status().isForbidden());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/api/admin/game-covers")
                .file(file).cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue())).andExpect(status().isUnauthorized());
        accounts.update(Wrappers.<Account>lambdaUpdate().eq(Account::getId, actorId).set(Account::getRole, AccountRole.CUSTOMER));
        administrator.setRole(AccountRole.CUSTOMER);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/api/admin/game-covers")
                .file(file).session(session(administrator)).cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue()))
                .andExpect(status().isForbidden());
    }

    private CreateGameRequest input(long category, int stock, boolean published) {
        var input = new CreateGameRequest();
        input.setCategoryId(category);
        input.setName("测试游戏");
        input.setCoverUrl("/api/media/covers/zelda-tears-of-the-kingdom.jpg");
        input.setDescription("用于目录接口测试的游戏简介。");
        input.setLanguages(List.of("中文", "English"));
        input.setMinPlayers(1);
        input.setMaxPlayers(2);
        input.setDailyRent(new BigDecimal("2.50"));
        input.setDeposit(new BigDecimal("80.00"));
        input.setPublished(published);
        input.setTotalStock(stock);
        return input;
    }

    private MockHttpSession session(Account account) {
        var principal = new AccountPrincipal(account);
        principal.eraseCredentials();
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities()));
        var session = new MockHttpSession();
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
        return session;
    }

    private void useAdmin() {
        var principal = new AccountPrincipal(administrator);
        principal.eraseCredentials();
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()));
        SecurityContextHolder.setContext(context);
    }

    private <T> Future<T> submit(ExecutorService executor, Callable<T> action) {
        return executor.submit(() -> {
            useAdmin();
            try {
                return action.call();
            } finally {
                SecurityContextHolder.clearContext();
            }
        });
    }

    private ResultActions write(MockHttpServletRequestBuilder request, Object body) throws Exception {
        Cookie csrf = mvc.perform(get("/api/auth/csrf")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        return mvc.perform(request.cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body)));
    }

    private void assertStock(long id, int total, int occupied) {
        var game = games.selectById(id);
        assertThat(game.getTotalStock()).isEqualTo(total);
        assertThat(game.getOccupiedStock()).isEqualTo(occupied);
    }

    private void assertBusiness(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(BusinessException.class,
                exception -> assertThat(exception.getCode()).isEqualTo(code));
    }

    private String reserveResult(long id) {
        try {
            transaction.executeWithoutResult(status -> inventory.reserve(List.of(id)));
            return "SUCCESS";
        } catch (BusinessException exception) {
            return exception.getCode().name();
        }
    }

    private void awaitDatabaseLockWait() {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (jdbc.queryForObject("SELECT COUNT(*) FROM performance_schema.data_lock_waits", Integer.class) > 0) return;
            try {
                Thread.sleep(10);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new AssertionError(exception);
            }
        }
        throw new AssertionError("Expected a real MySQL row-lock wait");
    }

    private void awaitRead(CountDownLatch read, Future<?> pending) throws Exception {
        if (!read.await(5, TimeUnit.SECONDS)) {
            if (pending.isDone()) pending.get();
            throw new AssertionError("Expected the database read to reach the test pause");
        }
    }
}
