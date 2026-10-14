package com.joylink;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.joylink.account.address.mapper.UserAddressMapper;
import com.joylink.account.auth.mapper.UserAccountMapper;
import com.joylink.catalog.mapper.GameCatalogMapper;
import com.joylink.catalog.model.CatalogQuery;
import com.joylink.notification.mapper.ShipmentEmailMapper;
import com.joylink.order.cart.mapper.RentalCartMapper;
import com.joylink.order.mapper.RentalOrderMapper;
import com.joylink.order.payment.mapper.PaymentMapper;
import com.joylink.order.shipment.mapper.ShipmentMapper;
import com.joylink.shared.config.MybatisPlusConfiguration;
import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.builder.StaticSqlSource;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.session.RowBounds;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.io.ClassPathResource;

class MybatisPlusConfigurationTest {

    @Test
    void yamlConfiguresPlusAndLoadsAllMovedMappersWithoutConnectingToDatabase()
            throws IOException, SQLException {
        DataSource dataSource = mock(DataSource.class);
        contextRunner(dataSource)
                .run(context -> {
                    assertThat(context).hasNotFailed().hasSingleBean(SqlSessionFactory.class);
                    var configuration = context.getBean(SqlSessionFactory.class).getConfiguration();
                    assertThat(configuration).isInstanceOf(MybatisConfiguration.class);
                    assertThat(configuration.isMapUnderscoreToCamelCase()).isTrue();
                    assertThat(configuration.getInterceptors())
                            .containsExactly(context.getBean(MybatisPlusInterceptor.class));
                    for (Class<?> mapper : new Class<?>[] {UserAccountMapper.class,
                            UserAddressMapper.class, GameCatalogMapper.class, RentalCartMapper.class,
                            RentalOrderMapper.class, PaymentMapper.class,
                            ShipmentMapper.class, ShipmentEmailMapper.class}) {
                        assertThat(context).hasSingleBean(mapper);
                        assertThat(configuration.hasMapper(mapper)).isTrue();
                        for (var method : mapper.getDeclaredMethods()) {
                            if (method.isDefault() || method.isSynthetic() || java.lang.reflect.Modifier.isStatic(method.getModifiers())) continue;
                            assertThat(configuration.hasStatement(mapper.getName() + "." + method.getName()))
                                    .as("XML statement for %s.%s", mapper.getSimpleName(), method.getName())
                                    .isTrue();
                        }
                    }
                });

        verify(dataSource, never()).getConnection();
    }

    @Test
    void registeredPluginCountsAndAddsMysqlLimitForPageParameters() throws IOException {
        contextRunner(mock(DataSource.class)).run(context -> {
            var configuration = context.getBean(SqlSessionFactory.class).getConfiguration();
            var statement = new MappedStatement.Builder(configuration, "test.page",
                    new StaticSqlSource(configuration, "SELECT id FROM game ORDER BY id"),
                    SqlCommandType.SELECT).build();
            var page = new Page<Long>(3, 12);
            Executor delegate = mock(Executor.class);
            doReturn(List.of(100L), List.of()).when(delegate)
                    .query(any(), any(), any(), any(), any(), any());
            Executor executor = (Executor) context.getBean(MybatisPlusInterceptor.class).plugin(delegate);

            executor.query(statement, Map.of("page", page), RowBounds.DEFAULT, null);

            assertThat(page.getTotal()).isEqualTo(100);
            var sqlCaptor = ArgumentCaptor.forClass(BoundSql.class);
            verify(delegate, times(2)).query(any(), any(), any(), any(), any(), sqlCaptor.capture());
            List<BoundSql> queries = sqlCaptor.getAllValues();
            assertThat(queries.get(0).getSql()).containsIgnoringCase("COUNT(*)");
            BoundSql paginated = queries.get(1);
            assertThat(paginated.getSql()).endsWith("LIMIT ?,?");
            assertThat(paginated.getParameterMappings().stream()
                    .map(mapping -> paginated.getAdditionalParameter(mapping.getProperty())).toList())
                    .containsExactly(24L, 12L);
        });
    }

    @Test
    void registeredPluginPreservesExistingXmlPaginationWithoutPageParameter() throws IOException {
        contextRunner(mock(DataSource.class)).run(context -> {
            var configuration = context.getBean(SqlSessionFactory.class).getConfiguration();
            var statement = configuration.getMappedStatement(GameCatalogMapper.class.getName() + ".findGames");
            CatalogQuery query = CatalogQuery.defaults();
            String originalSql = statement.getBoundSql(query).getSql();
            Executor delegate = mock(Executor.class);
            Executor executor = (Executor) context.getBean(MybatisPlusInterceptor.class).plugin(delegate);

            executor.query(statement, query, RowBounds.DEFAULT, null);

            var sqlCaptor = ArgumentCaptor.forClass(BoundSql.class);
            verify(delegate).query(any(), any(), any(), any(), any(), sqlCaptor.capture());
            assertThat(sqlCaptor.getValue().getSql()).isEqualTo(originalSql).contains("LIMIT ?, ?");
        });
    }

    private ApplicationContextRunner contextRunner(DataSource dataSource) throws IOException {
        var properties = new YamlPropertySourceLoader()
                .load("application", new ClassPathResource("application.yml"));
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MybatisPlusAutoConfiguration.class))
                .withUserConfiguration(MapperConfiguration.class, MybatisPlusConfiguration.class)
                .withBean(DataSource.class, () -> dataSource)
                .withInitializer(context -> properties.forEach(source ->
                        context.getEnvironment().getPropertySources().addLast(source)));
    }

    @TestConfiguration(proxyBeanMethods = false)
    @MapperScan(basePackages = "com.joylink", annotationClass = Mapper.class)
    static class MapperConfiguration {
    }
}
