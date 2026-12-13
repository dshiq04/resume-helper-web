package com.jobtrack.config;

import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.module.SimpleModule;

import java.time.LocalDateTime;

/**
 * HTTP 请求体的时间反序列化约定：带偏移量的时间统一换算到服务器时区。
 *
 * <p>分享链接、招聘会公开链接、投递集等 DTO 使用 {@link LocalDateTime}，
 * 需要避免 Jackson 默认丢弃 {@code Z} 导致有效期整体偏移。</p>
 */
@Configuration
public class JacksonTimeConfig {

    @Bean
    public JsonMapperBuilderCustomizer localDateTimeWithOffsetCustomizer() {
        return builder -> {
            SimpleModule module = new SimpleModule("JobTrackLocalDateTime");
            module.addDeserializer(LocalDateTime.class, new LocalDateTimeWithOffsetDeserializer());
            builder.addModule(module);
        };
    }
}
