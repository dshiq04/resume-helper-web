package com.jobtrack.system.i18n;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.MessageSource;
import org.springframework.context.NoSuchMessageException;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * 报错消息多语言工具。
 *
 * <p>翻译文件位于 {@code src/main/resources/i18n/messages_*.properties}，
 * 键为 {@link ErrorMessage} 中定义的大写英文常量；语言标识按前端请求携带的
 * {@code Accept-Language} 拼接（zh-CN / zh-TW / en / ja / ko / ru，
 * 见 jobtrack-web 的 {@code I18nConfig}）。</p>
 *
 * <p>通过常量找到对应的键，取出当前语言的文字；
 * 前端语言没有对应翻译或语言不受支持时，原样返回后端中文消息。</p>
 */
@Component
public class MessageUtils {

    private static MessageSource messageSource;

    private MessageUtils() {
    }

    /** 当前请求的语言（ThreadLocal，由过滤器从请求头写入）。 */
    public static Locale locale() {
        return LocaleContextHolder.getLocale();
    }

    /**
     * 取当前语言下的报错消息。
     *
     * @param key            ErrorMessage 常量（即 properties 文件中的键）
     * @param fallbackMessage 后端中文原文，键未命中任何翻译时原样返回
     */
    public static String get(String key, String fallbackMessage) {
        if (key == null || messageSource == null) {
            return fallbackMessage;
        }
        try {
            // args 传 null：不经过 MessageFormat，文案中的特殊字符原样返回。
            return messageSource.getMessage(key, null, locale());
        } catch (NoSuchMessageException exception) {
            return fallbackMessage;
        }
    }

    @Autowired
    void setMessageSource(MessageSource source) {
        MessageUtils.messageSource = source;
    }
}
