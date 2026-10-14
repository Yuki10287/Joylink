package com.joylink;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

import javax.sql.DataSource;

import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@EnabledIfEnvironmentVariable(named = "JOYLINK_DB_PASSWORD", matches = ".+")
// AI 辅助：测试思路和初稿经 Codex 协助整理；断言由项目使用者参与实测确认。
class DatabaseConnectionIntegrationTests {

	@Autowired
	private DataSource dataSource;

	@Autowired
	private SqlSessionFactory sqlSessionFactory;

	@Value("${spring.datasource.username}")
	private String applicationUser;

	@Test
	void connectsWithApplicationAccountAndSeesExpectedSchema() throws Exception {
		assertThat(sqlSessionFactory).isNotNull();

		String sql = """
				SELECT DATABASE(), CURRENT_USER(),
				       (SELECT COUNT(*)
				        FROM information_schema.tables
				        WHERE table_schema = DATABASE()
				          AND table_type = 'BASE TABLE')
				""";

		try (Connection connection = dataSource.getConnection();
				PreparedStatement statement = connection.prepareStatement(sql);
				ResultSet result = statement.executeQuery()) {
			assertThat(result.next()).isTrue();
			assertThat(result.getString(1)).isEqualTo("joylink");
			// MySQL 容器创建的是 joylink_app@%，本机安装可使用 @localhost。
			assertThat(result.getString(2).split("@", 2)[0]).isEqualTo(applicationUser);
			assertThat(result.getInt(3)).isEqualTo(16);
			assertThat(result.next()).isFalse();
		}
	}
}
