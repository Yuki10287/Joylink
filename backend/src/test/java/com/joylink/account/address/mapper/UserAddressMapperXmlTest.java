package com.joylink.account.address.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;

import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;

/** 地址 XML 映射加载和默认地址锁定条件测试。 */
class UserAddressMapperXmlTest {

    @Test
    void mapperXmlDeclaresAddressStatementsAndOwnerLock() throws IOException {
        Configuration configuration = new Configuration();
        try (InputStream stream = Thread.currentThread().getContextClassLoader()
                .getResourceAsStream("mapper/account/address/UserAddressMapper.xml")) {
            assertThat(stream).isNotNull();
            new XMLMapperBuilder(stream, configuration, "mapper/account/address/UserAddressMapper.xml",
                    configuration.getSqlFragments()).parse();
        }

        String namespace = "com.joylink.account.address.mapper.UserAddressMapper.";
        assertThat(configuration.hasStatement(namespace + "findByUserId")).isTrue();
        assertThat(configuration.hasStatement(namespace + "insert")).isTrue();
        assertThat(configuration.hasStatement(namespace + "update")).isTrue();
        assertThat(configuration.hasStatement(namespace + "deleteByIdAndUserId")).isTrue();

        String lockSql = configuration.getMappedStatement(namespace + "lockUserRow")
                .getBoundSql(Map.of("userId", 7L)).getSql();
        assertThat(lockSql).contains("FROM user_account")
                .contains("WHERE id = ?")
                .contains("FOR UPDATE");
    }
}
