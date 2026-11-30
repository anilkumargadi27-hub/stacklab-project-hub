package com.stacklab.projecthub.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public class DatabaseUrlEnvironmentPostProcessor implements EnvironmentPostProcessor {

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        String existingSpringUrl = environment.getProperty("SPRING_DATASOURCE_URL");
        String rawDatabaseUrl = (existingSpringUrl != null && !existingSpringUrl.isBlank())
                ? existingSpringUrl
                : environment.getProperty("DATABASE_URL");

        if (rawDatabaseUrl == null || rawDatabaseUrl.isBlank()) {
            return;
        }
        if (rawDatabaseUrl.startsWith("jdbc:")) {
            return;
        }
        if (!rawDatabaseUrl.startsWith("postgres://") && !rawDatabaseUrl.startsWith("postgresql://")) {
            return;
        }

        URI uri = URI.create(rawDatabaseUrl);
        int port = uri.getPort() > 0 ? uri.getPort() : 5432;
        StringBuilder jdbc = new StringBuilder("jdbc:postgresql://")
                .append(uri.getHost())
                .append(':')
                .append(port)
                .append(uri.getRawPath());
        if (uri.getRawQuery() != null && !uri.getRawQuery().isBlank()) {
            jdbc.append('?').append(uri.getRawQuery());
        }

        Map<String, Object> overrides = new HashMap<>();
        overrides.put("spring.datasource.url", jdbc.toString());

        String userInfo = uri.getRawUserInfo();
        if (userInfo != null && !userInfo.isBlank()) {
            int colonIdx = userInfo.indexOf(':');
            if (colonIdx >= 0) {
                overrides.put("spring.datasource.username",
                        URLDecoder.decode(userInfo.substring(0, colonIdx), StandardCharsets.UTF_8));
                overrides.put("spring.datasource.password",
                        URLDecoder.decode(userInfo.substring(colonIdx + 1), StandardCharsets.UTF_8));
            } else {
                overrides.put("spring.datasource.username",
                        URLDecoder.decode(userInfo, StandardCharsets.UTF_8));
            }
        }

        environment.getPropertySources().addFirst(new MapPropertySource("databaseUrlOverrides", overrides));
    }
}
