package com.joylink.shared.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class OpenApiConfiguration {
    @Bean
    OpenAPI joyLinkOpenApi() {
        return new OpenAPI().info(new Info()
                .title("JoyLink API")
                .version("1.0")
                .description("Switch 游戏卡带租赁平台业务接口"));
    }
}
