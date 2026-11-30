package com.stacklab.projecthub.config;

import com.stacklab.projecthub.domain.enums.TaskPriority;
import com.stacklab.projecthub.domain.enums.TaskStatus;
import com.stacklab.projecthub.domain.enums.UserRole;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.format.FormatterRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addFormatters(FormatterRegistry registry) {
        registry.addConverter(new Converter<String, TaskPriority>() {
            @Override
            public TaskPriority convert(String source) {
                return TaskPriority.fromValue(source);
            }
        });
        registry.addConverter(new Converter<String, TaskStatus>() {
            @Override
            public TaskStatus convert(String source) {
                return TaskStatus.fromValue(source);
            }
        });
        registry.addConverter(new Converter<String, UserRole>() {
            @Override
            public UserRole convert(String source) {
                return UserRole.fromValue(source);
            }
        });
    }
}
