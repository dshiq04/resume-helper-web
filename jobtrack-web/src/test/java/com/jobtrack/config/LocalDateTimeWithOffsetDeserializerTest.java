package com.jobtrack.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LocalDateTimeWithOffsetDeserializerTest {

    private JsonMapper mapper() {
        JsonMapper.Builder builder = JsonMapper.builder();
        new JacksonTimeConfig().localDateTimeWithOffsetCustomizer().customize(builder);
        return builder.build();
    }

    @Test
    void utcOffsetIsConvertedToServerZone() {
        LocalDateTime value = mapper().readValue("\"2026-12-12T16:00:00.000Z\"", LocalDateTime.class);

        LocalDateTime expected = LocalDateTime.of(2026, 12, 12, 16, 0)
                .atZone(java.time.ZoneOffset.UTC)
                .withZoneSameInstant(ZoneId.systemDefault())
                .toLocalDateTime();
        assertEquals(expected, value);
    }

    @Test
    void localDateTimeWithoutOffsetIsKeptAsIs() {
        LocalDateTime value = mapper().readValue("\"2026-12-13T00:00:00\"", LocalDateTime.class);
        assertEquals(LocalDateTime.of(2026, 12, 13, 0, 0), value);
    }

    @Test
    void dateOnlyIsParsedAtStartOfDay() {
        LocalDateTime value = mapper().readValue("\"2026-12-13\"", LocalDateTime.class);
        assertEquals(LocalDateTime.of(2026, 12, 13, 0, 0), value);
    }

    @Test
    void springBootMapperAppliesTheCustomizer() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class))
                .withUserConfiguration(JacksonTimeConfig.class)
                .run(context -> {
                    JsonMapper mapper = context.getBean(JsonMapper.class);
                    LocalDateTime value = mapper.readValue(
                            "\"2026-12-12T16:00:00.000Z\"", LocalDateTime.class);
                    LocalDateTime expected = LocalDateTime.of(2026, 12, 12, 16, 0)
                            .atZone(java.time.ZoneOffset.UTC)
                            .withZoneSameInstant(ZoneId.systemDefault())
                            .toLocalDateTime();
                    assertEquals(expected, value);
                });
    }
}
