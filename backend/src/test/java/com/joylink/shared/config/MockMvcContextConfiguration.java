package com.joylink.shared.config;

import org.springframework.boot.autoconfigure.web.ServerProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcBuilderCustomizer;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

@TestConfiguration(proxyBeanMethods = false)
public class MockMvcContextConfiguration {
    @Bean
    MockMvcBuilderCustomizer contextPath(ServerProperties properties) {
        String path = properties.getServlet().getContextPath();
        return builder -> builder.defaultRequest(MockMvcRequestBuilders.get(path).contextPath(path));
    }
}
