package com.jobtrack.config;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.Ordered;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.LocaleResolver;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.Locale;

/**
 * 报错消息多语言配置。
 *
 * <p>语言标识从请求中拿：前端每次请求通过 {@code Accept-Language} 头携带
 * 当前界面语言（zh-CN / zh-TW / en / ja / ko / ru），解析不到或不受支持时
 * 默认简体中文。翻译文件位于 {@code resources/i18n/messages_*.properties}，
 * 文件名语言标识按解析结果拼接。</p>
 */
@Configuration
public class I18nConfig {

    /** 前端携带语言用的请求头。 */
    public static final String LANGUAGE_HEADER = "Accept-Language";

    /** 默认语言：简体中文（后端错误消息原文即简体中文）。 */
    public static final Locale DEFAULT_LOCALE = Locale.SIMPLIFIED_CHINESE;

    /**
     * 从请求头解析语言：形如 zh-CN、zh-TW、en、ja、ko、ru；
     * 无法识别时返回默认简体中文。
     */
    public static Locale resolve(String header) {
        if (header == null || header.isBlank()) {
            return DEFAULT_LOCALE;
        }
        for (String part : header.split(",")) {
            // 每段形如 zh-TW;q=0.9，先去掉质量系数。
            String tag = part.split(";")[0].trim();
            Locale locale = fromTag(tag);
            if (locale != null) {
                return locale;
            }
        }
        return DEFAULT_LOCALE;
    }

    private static Locale fromTag(String tag) {
        if (tag == null || tag.isEmpty()) {
            return null;
        }
        // 语言标识按「语言-地区」拆分，例如 zh-CN → new Locale("zh", "CN")。
        String[] pieces = tag.toLowerCase().split("-", 2);
        if (pieces.length == 2 && !pieces[1].isBlank()) {
            return new Locale(pieces[0], pieces[1].toUpperCase());
        }
        return switch (pieces[0]) {
            case "zh" -> DEFAULT_LOCALE;
            case "en" -> Locale.ENGLISH;
            case "ja" -> Locale.JAPANESE;
            case "ko" -> Locale.KOREAN;
            case "ru" -> new Locale("ru");
            default -> null;
        };
    }

    /**
     * Spring MVC 使用的语言解析器：同样从 Accept-Language 请求头拿语言标识，
     * DispatcherServlet 每次请求都会用它刷新 LocaleContextHolder（ThreadLocal）。
     */
    @Bean
    public LocaleResolver localeResolver() {
        return new LocaleResolver() {
            @Override
            public Locale resolveLocale(HttpServletRequest request) {
                return resolve(request.getHeader(LANGUAGE_HEADER));
            }

            @Override
            public void setLocale(HttpServletRequest request, HttpServletResponse response,
                                  Locale locale) {
                // 语言完全跟随请求头，不接受服务端会话级修改。
            }
        };
    }

    /**
     * 语言过滤器：在安全过滤器链之前（最高优先级）把请求头解析出的语言写入
     * ThreadLocal，这样登录、权限等在 MVC 之外返回的错误也能翻译；
     * 请求结束必须清理，避免线程复用导致语言串号。
     */
    @Bean
    public FilterRegistrationBean<OncePerRequestFilter> languageFilter() {
        FilterRegistrationBean<OncePerRequestFilter> registration = new FilterRegistrationBean<>();
        registration.setFilter(new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest request,
                                            HttpServletResponse response,
                                            FilterChain chain) throws ServletException, IOException {
                LocaleContextHolder.setLocale(resolve(request.getHeader(LANGUAGE_HEADER)));
                try {
                    chain.doFilter(request, response);
                } finally {
                    LocaleContextHolder.resetLocaleContext();
                }
            }
        });
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }
}
