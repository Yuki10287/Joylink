package com.joylink.order.payment.mapper;

import static org.assertj.core.api.Assertions.assertThat;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;

class PaymentMapperXmlTest {

    @Test
    void mapperXmlContainsLocksAndAtomicStateStatements() throws IOException {
        Configuration configuration = new Configuration();
        try (InputStream stream = Thread.currentThread().getContextClassLoader()
                .getResourceAsStream("mapper/order/payment/PaymentMapper.xml")) {
            assertThat(stream).isNotNull();
            new XMLMapperBuilder(stream, configuration, "mapper/order/payment/PaymentMapper.xml",
                    configuration.getSqlFragments()).parse();
        }

        String namespace = "com.joylink.order.payment.mapper.PaymentMapper.";
        assertThat(configuration.hasStatement(namespace + "findOrderByIdAndUserIdForUpdate")).isTrue();

        assertThat(configuration.hasStatement(namespace + "markOrderPaid")).isTrue();
        assertThat(configuration.hasStatement(namespace + "markPaymentFailed")).isTrue();
        String orderSql = configuration.getMappedStatement(namespace + "findOrderByIdAndUserIdForUpdate")
                .getBoundSql(Map.of("orderId", 9L, "userId", 7L)).getSql();
        assertThat(orderSql).contains("FOR UPDATE");
        try (InputStream stream = Thread.currentThread().getContextClassLoader().getResourceAsStream("mapper/catalog/InventoryMapper.xml")) {
            new XMLMapperBuilder(stream, configuration, "mapper/catalog/InventoryMapper.xml", configuration.getSqlFragments()).parse();
        }
        String inventorySql = configuration.getMappedStatement("com.joylink.catalog.mapper.InventoryMapper.findInventoryForUpdate")
                .getBoundSql(Map.of("gameIds", java.util.List.of(2L, 1L))).getSql();
        assertThat(inventorySql).contains("ORDER BY game_id ASC").contains("FOR UPDATE");
    }
}
