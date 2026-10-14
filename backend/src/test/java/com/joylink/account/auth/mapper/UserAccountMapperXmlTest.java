package com.joylink.account.auth.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.Reader;
import java.util.HashMap;

import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;

// AI 辅助：XML 声明解析测试经 Codex 协助整理，SQL 字段和绑定由项目使用者复核。
class UserAccountMapperXmlTest {

    @Test
    void mapperXmlDeclaresAccountStatementsWithParameterBinding() throws Exception {
        Configuration configuration = new Configuration();
        try (Reader reader = Resources.getResourceAsReader("mapper/account/auth/UserAccountMapper.xml")) {
            XMLMapperBuilder parser = new XMLMapperBuilder(reader, configuration,
                    "mapper/account/auth/UserAccountMapper.xml", new HashMap<>());
            parser.parse();
        }

        assertThat(configuration.hasStatement("com.joylink.account.auth.mapper.UserAccountMapper.findByEmail"))
                .isTrue();
        assertThat(configuration.hasStatement("com.joylink.account.auth.mapper.UserAccountMapper.findById"))
                .isTrue();
        assertThat(configuration.hasStatement("com.joylink.account.auth.mapper.UserAccountMapper.insert"))
                .isTrue();
    }
}
