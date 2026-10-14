package com.joylink.order.cart.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;

import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;

/** 租赁车 XML 映射加载与关键过滤条件测试。 */
class RentalCartMapperXmlTest {

    @Test
    void mapperXmlDeclaresCartStatementsAndRentableGameFilters() throws IOException {
        Configuration configuration = new Configuration();
        try (InputStream stream = Thread.currentThread().getContextClassLoader()
                .getResourceAsStream("mapper/order/cart/RentalCartMapper.xml")) {
            assertThat(stream).isNotNull();
            new XMLMapperBuilder(
                    stream,
                    configuration,
                    "mapper/order/cart/RentalCartMapper.xml",
                    configuration.getSqlFragments()).parse();
        }

        String namespace = "com.joylink.order.cart.mapper.RentalCartMapper.";
        assertThat(configuration.hasStatement(namespace + "findCartByUserId")).isTrue();
        assertThat(configuration.hasStatement(namespace + "findCartItems")).isTrue();
        assertThat(configuration.hasStatement(namespace + "findRentableGameById")).isTrue();
        assertThat(configuration.hasStatement(namespace + "insertCartItem")).isTrue();

        String sql = configuration.getMappedStatement(namespace + "findRentableGameById")
                .getBoundSql(Map.of("gameId", 1L)).getSql();
        assertThat(sql).contains("g.shelf_status = 'ON_SHELF'")
                .contains("g.deleted_at IS NULL")
                .contains("c.is_enabled = TRUE");
    }
}
