package com.joylink.shared.config;

import com.joylink.notification.service.ShipmentNoticeService;
import com.joylink.order.service.OrderStatisticsService;
import static org.assertj.core.api.Assertions.assertThat;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.joylink.account.mapper.AccountMapper;
import com.joylink.account.service.AddressService;
import com.joylink.catalog.service.CatalogService;
import com.joylink.catalog.service.InventoryService;
import com.joylink.order.service.CartService;
import com.joylink.order.service.OrderService;
import com.joylink.shared.audit.OperationLogService;
import java.sql.Connection;
import java.time.Duration;
import java.time.LocalDateTime;
import javax.sql.DataSource;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@EnabledIfEnvironmentVariable(named = "JOYLINK_TEST_DB_URL",
        matches = "jdbc:mysql://127\\.0\\.0\\.1:[0-9]+/joylink_config_test")
@SpringBootTest(properties = {
        "spring.config.import=",
        "spring.datasource.url=${JOYLINK_TEST_DB_URL}?connectionTimeZone=Asia/Shanghai&useAffectedRows=false&sslMode=DISABLED&allowPublicKeyRetrieval=true",
        "spring.datasource.username=${JOYLINK_TEST_DB_USERNAME:root}",
        "spring.datasource.password=${JOYLINK_TEST_DB_PASSWORD:}"
})
@Import(PersistenceConfigurationIntegrationTests.MapperConfiguration.class)
@MockitoBean(types = {ShipmentNoticeService.class,
        OrderStatisticsService.class, AddressService.class, CatalogService.class, InventoryService.class, OperationLogService.class,
        CartService.class, OrderService.class})
class PersistenceConfigurationIntegrationTests {
    @MockitoBean AccountMapper accounts;
    @Autowired DataSource dataSource;
    @Autowired PlatformTransactionManager transactions;
    @Autowired JdbcTemplate jdbc;
    @Autowired ProbeMapper mapper;

    @Test
    void realConnectionsUseReadCommittedAndBeijingTime() throws Exception {
        try (var connection = dataSource.getConnection()) {
            assertThat(connection.getTransactionIsolation()).isEqualTo(Connection.TRANSACTION_READ_COMMITTED);
        }
        assertThat(jdbc.queryForObject("SELECT @@session.transaction_isolation", String.class))
                .isEqualTo("READ-COMMITTED");
        assertThat(jdbc.queryForObject("SELECT TIMESTAMPDIFF(SECOND, UTC_TIMESTAMP(), NOW())", Integer.class))
                .isEqualTo(8 * 60 * 60);
        var databaseNow = jdbc.queryForObject("SELECT CURRENT_TIMESTAMP(6)", LocalDateTime.class);
        assertThat(Duration.between(databaseNow, LocalDateTime.now()).abs()).isLessThan(Duration.ofSeconds(2));
    }

    @Test
    void statisticsCanOverrideIsolationAndPoolRestoresDefaultAfterwards() {
        var snapshot = new TransactionTemplate(transactions);
        snapshot.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        snapshot.setReadOnly(true);
        snapshot.executeWithoutResult(status -> {
            assertThat(jdbc.queryForObject("SELECT @@session.transaction_isolation", String.class))
                    .isEqualTo("REPEATABLE-READ");
        });
        assertThat(jdbc.queryForObject("SELECT @@session.transaction_isolation", String.class))
                .isEqualTo("READ-COMMITTED");
    }

    @Test
    void paginationExecutesLimitAndCountAgainstMysql() {
        IPage<Integer> page = mapper.numbers(new Page<>(2, 2));
        assertThat(page.getRecords()).containsExactly(3, 4);
        assertThat(page.getTotal()).isEqualTo(5);
        assertThat(page.getPages()).isEqualTo(3);
    }

    @Mapper
    public interface ProbeMapper {
        @Select("SELECT n FROM (SELECT 1 AS n UNION ALL SELECT 2 UNION ALL SELECT 3 "
                + "UNION ALL SELECT 4 UNION ALL SELECT 5) numbers ORDER BY n")
        IPage<Integer> numbers(Page<Integer> page);
    }

    @TestConfiguration(proxyBeanMethods = false)
    @MapperScan(basePackageClasses = ProbeMapper.class, annotationClass = Mapper.class)
    static class MapperConfiguration {
    }
}
