package com.joylink.order.mapper;

import static org.assertj.core.api.Assertions.assertThat;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;

class RentalOrderMapperXmlTest {

    @Test
    void mapperXmlContainsOrderCreateAndReadStatements() throws IOException {
        Configuration configuration = new Configuration();
        try (InputStream stream = Thread.currentThread().getContextClassLoader()
                .getResourceAsStream("mapper/order/RentalOrderMapper.xml")) {
            assertThat(stream).isNotNull();
            new XMLMapperBuilder(stream, configuration, "mapper/order/RentalOrderMapper.xml",
                    configuration.getSqlFragments()).parse();
        }

        String namespace = "com.joylink.order.mapper.RentalOrderMapper.";
        assertThat(configuration.hasStatement(namespace + "findCartByUserIdForUpdate")).isTrue();
        assertThat(configuration.hasStatement(namespace + "insertInitialStatusHistory")).isTrue();
        assertThat(configuration.hasStatement(namespace + "findOrderStatusHistory")).isTrue();
        String lockSql = configuration.getMappedStatement(namespace + "findCartByUserIdForUpdate")
                .getBoundSql(Map.of("userId", 7L)).getSql();
        assertThat(lockSql).contains("FOR UPDATE");
        String itemSql = configuration.getMappedStatement(namespace + "findCartItemsForOrder")
                .getBoundSql(Map.of("cartId", 1L, "userId", 7L)).getSql();
        assertThat(itemSql).contains("g.shelf_status").contains("g.deleted_at")
                .contains("c.is_enabled");
    }
}
