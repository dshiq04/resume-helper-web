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
 * 语言标识按前端请求携带的 {@code Accept-Language} 拼接
 * （zh-CN / zh-TW / en / ja / ko / ru，见 {@code I18nConfig}）。</p>
 *
 * <p>查找顺序：先按「中文原文」精确匹配（业务异常、参数校验与通用提示的
 * 具体文案），再按「错误码」匹配（带动态参数、无法按原文匹配的消息）；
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
     * @param code            错误码（BusinessException.code），可为 null
     * @param defaultMessage  后端中文原文，无对应翻译时原样返回
     */
    public static String get(String code, String defaultMessage) {
        if (messageSource == null) {
            return defaultMessage;
        }
        Locale locale = locale();
        if (defaultMessage != null) {
            String translated = lookup(defaultMessage, locale);
            if (translated != null) {
                return translated;
            }
        }
        if (code != null) {
            String translated = lookup(code, locale);
            if (translated != null) {
                return translated;
            }
        }
        return defaultMessage;
    }

    private static String lookup(String key, Locale locale) {
        try {
            // args 传 null：不经过 MessageFormat，文案中的特殊字符原样返回。
            return messageSource.getMessage(key, null, locale);
        } catch (NoSuchMessageException exception) {
            return null;
        }
    }

    @Autowired
    void setMessageSource(MessageSource source) {
        MessageUtils.messageSource = source;
    }
}
