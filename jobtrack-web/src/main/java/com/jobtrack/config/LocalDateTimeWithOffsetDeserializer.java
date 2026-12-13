package com.jobtrack.config;

import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * 把带时区偏移的 ISO-8601 时间转换为服务器时区的 {@link LocalDateTime}。
 *
 * <p>Jackson 3 默认的 {@code LocalDateTime} 反序列化器会直接丢弃字符串末尾的
 * {@code Z} 或偏移量：前端提交 {@code 2026-12-12T16:00:00.000Z} 会被保存成
 * 服务器时区的 {@code 2026-12-12T16:00}，导致分享链接有效期等时间整体偏移。
 * 这里显式按偏移量换算到服务器时区，再交给业务层按墙上时间处理；不带偏移的
 * 字符串仍按原来的本地时间解析，保持对已有调用方的兼容。</p>
 */
public class LocalDateTimeWithOffsetDeserializer extends ValueDeserializer<LocalDateTime> {

    private static final DateTimeFormatter SPACE_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Override
    public LocalDateTime deserialize(JsonParser parser, DeserializationContext context)
            throws JacksonException {
        if (parser.hasToken(JsonToken.VALUE_NULL)) {
            return null;
        }
        if (!parser.hasToken(JsonToken.VALUE_STRING)) {
            return (LocalDateTime) context.handleUnexpectedToken(LocalDateTime.class, parser);
        }
        String raw = parser.getString();
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        try {
            // 带 Z / +08:00 的输入：先落到同一时刻，再换成服务器时区的墙上时间。
            return OffsetDateTime.parse(value)
                    .atZoneSameInstant(ZoneId.systemDefault())
                    .toLocalDateTime();
        } catch (RuntimeException ignored) {
            // 没有偏移量，按本地日期时间继续解析。
        }
        try {
            return LocalDateTime.parse(value);
        } catch (RuntimeException ignored) {
            // 兼容空格分隔的本地时间，再尝试纯日期。
        }
        try {
            return LocalDateTime.parse(value, SPACE_FORMAT);
        } catch (RuntimeException ignored) {
            // 只传了日期时按当天零点处理。
        }
        try {
            return LocalDate.parse(value).atStartOfDay();
        } catch (RuntimeException exception) {
            throw context.weirdStringException(value, LocalDateTime.class,
                    "无法解析日期时间");
        }
    }
}
