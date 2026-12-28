package com.jobtrack.system.oauth;

import com.jobtrack.system.config.AppProperties;
import com.jobtrack.system.pojo.po.OAuthClientApp;
import com.jobtrack.system.service.OAuthClientAppService;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configuration.OAuth2AuthorizationServerConfiguration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.context.AuthorizationServerContext;
import org.springframework.security.oauth2.server.authorization.context.AuthorizationServerContextHolder;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;
import org.springframework.security.oauth2.server.authorization.settings.TokenSettings;
import org.springframework.security.oauth2.server.authorization.token.DelegatingOAuth2TokenGenerator;
import org.springframework.security.oauth2.server.authorization.token.JwtGenerator;
import org.springframework.security.oauth2.server.authorization.token.OAuth2AccessTokenGenerator;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenGenerator;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.util.matcher.MediaTypeRequestMatcher;
import org.springframework.security.crypto.keygen.Base64StringKeyGenerator;
import org.springframework.security.crypto.keygen.StringKeyGenerator;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Spring Security OAuth 2.1 Authorization Server 配置。
 *
 * <p>按照官方文档（OAuth 2.1 Authorization Server - Getting Started）装配标准组件：</p>
 * <ul>
 *   <li>授权服务器独立 {@link SecurityFilterChain}：{@code oauth2AuthorizationServer} 协议端点；</li>
 *   <li>{@link RegisteredClientRepository}：浏览器扩展公共客户端（Authorization Code + PKCE + 授权确认）；</li>
 *   <li>{@link JWKSource} / {@link JwtEncoder} / {@link JwtDecoder}：标准 RSA JWT 签发与校验；</li>
 *   <li>{@link OAuth2TokenGenerator}：使用 Spring 的 {@link JwtGenerator}，
 *       通过 {@link OAuthSsoTokenCustomizer} 定制单点登录会话声明。</li>
 * </ul>
 *
 * <p>登录页与授权确认页由 React 前端（jobtrack-ui）实现，通过前后端分离接口完成。</p>
 */
@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class OAuth2AuthorizationServerConfig {

    private final AppProperties appProperties;

    /**
     * 授权服务器协议端点过滤链（/oauth2/authorize、/oauth2/token、/oauth2/jwks 等）。
     * 登录认证沿用 React 登录页，通过 /oauth2/login 跳转到前端登录页。
     */
    @Bean
    @Order(2)
    public SecurityFilterChain authorizationServerSecurityFilterChain(
            HttpSecurity http, OAuthFrontendSupport frontendSupport,
            RegisteredClientRepository registeredClientRepository) throws Exception {
        http
                .oauth2AuthorizationServer((authorizationServer) -> {
                    http.securityMatcher(authorizationServer.getEndpointsMatcher());
                    authorizationServer
                            .authorizationEndpoint((authorizationEndpoint) -> authorizationEndpoint
                                    .consentPage("/oauth2/consent"))
                            // 公共客户端（如浏览器扩展）刷新令牌时只提交 client_id + refresh_token，
                            // Spring 内置转换器仅支持带 code_verifier 的 PKCE 授权码请求，
                            // 这里补齐 refresh_token 请求的公共客户端认证。
                            .clientAuthentication((clientAuthentication) -> clientAuthentication
                                    .authenticationConverters((converters) -> converters.add(
                                            new PublicRefreshTokenClientAuthenticationConverter()))
                                    .authenticationProviders((providers) -> providers.add(0,
                                            new PublicRefreshTokenClientAuthenticationProvider(
                                                    registeredClientRepository))))
                            .oidc(Customizer.withDefaults());
                })
                .cors(Customizer.withDefaults())
                .authorizeHttpRequests((authorize) -> authorize
                        .anyRequest().authenticated())
                .exceptionHandling((exceptions) -> exceptions
                        .defaultAuthenticationEntryPointFor(
                                new OAuthLoginUrlAuthenticationEntryPoint(frontendSupport),
                                new MediaTypeRequestMatcher(MediaType.TEXT_HTML)));
        return http.build();
    }

    @Bean
    public RegisteredClientRepository registeredClientRepository(OAuthClientAppService appService) {
        AppProperties.OAuth oauth = appProperties.getOauth();
        TokenSettings tokenSettings = TokenSettings.builder()
                .authorizationCodeTimeToLive(oauth.getAuthorizationCodeTtl())
                .accessTokenTimeToLive(oauth.getAccessTokenTtl())
                .refreshTokenTimeToLive(oauth.getRefreshTokenTtl())
                .reuseRefreshTokens(oauth.isReuseRefreshTokens())
                .build();
        String defaultExtensionClientId = oauth.getClientId();
        return new RegisteredClientRepository() {
            @Override
            public void save(RegisteredClient registeredClient) {
                throw new UnsupportedOperationException("Static OAuth client registration");
            }

            @Override
            public RegisteredClient findById(String id) {
                return currentClient(appService.findByBusinessId(id));
            }

            @Override
            public RegisteredClient findByClientId(String clientId) {
                return currentClient(appService.findByBusinessId(clientId));
            }

            private RegisteredClient currentClient(OAuthClientApp app) {
                if (app == null || !Boolean.TRUE.equals(app.getEnabled())) {
                    return null;
                }
                List<String> redirectUris = new ArrayList<>(appService.parseRedirectUris(app));
                if (redirectUris.isEmpty()) {
                    redirectUris.addAll(aigcBaseRedirectUris());
                }
                List<String> scopes = new ArrayList<>(appService.parseScopes(app));
                if (scopes.isEmpty()) {
                    scopes = new ArrayList<>(oauth.getScopes());
                }
                String clientName = appService.localizedName(app, null);
                RegisteredClient baseClient = buildRegisteredClient(
                        app.getBusinessId(), clientName, redirectUris, scopes,
                        true, true, tokenSettings);
                AuthorizationServerContext context = AuthorizationServerContextHolder.getContext();
                String issuer = context == null ? null : context.getIssuer();
                if (issuer == null || issuer.isBlank()) {
                    return baseClient;
                }
                String issuerBase = issuer.replaceAll("/+$", "");
                RegisteredClient.Builder builder = RegisteredClient.from(baseClient)
                        .redirectUri(issuerBase + "/oauth/callback");
                if (defaultExtensionClientId != null
                        && defaultExtensionClientId.equals(baseClient.getClientId())) {
                    builder.redirectUri(issuerBase + "/api/oauth/browser-callback");
                }
                for (String origin : appProperties.getCors().getAllowedOrigins()) {
                    if (origin == null) continue;
                    String trimmed = origin.trim().replaceAll("/+$", "");
                    if ((trimmed.startsWith("http://") || trimmed.startsWith("https://"))
                            && !trimmed.contains("*")) {
                        builder.redirectUri(trimmed + "/oauth/callback");
                    }
                }
                String configuredFrontend = appProperties.getOauth().getFrontendUrl();
                if (!org.springframework.util.StringUtils.hasText(configuredFrontend)) {
                    configuredFrontend = appProperties.getFrontendUrl();
                }
                if (org.springframework.util.StringUtils.hasText(configuredFrontend)) {
                    String frontend = configuredFrontend.trim().replaceAll("/+$", "");
                    if ((frontend.startsWith("http://") || frontend.startsWith("https://"))
                            && !frontend.contains("*")) {
                        builder.redirectUri(frontend + "/oauth/callback");
                    }
                }
                return builder.build();
            }
        };
    }

    /**
     * 织梦机客户端的初始 redirect_uri：RegisteredClient 构建时不允许为空，
     * 实际 issuer 对应的回调由 currentClient 在运行时动态追加。
     */
    private List<String> aigcBaseRedirectUris() {
        java.util.LinkedHashSet<String> uris = new java.util.LinkedHashSet<>();
        String configuredFrontend = appProperties.getOauth().getFrontendUrl();
        if (!org.springframework.util.StringUtils.hasText(configuredFrontend)) {
            configuredFrontend = appProperties.getFrontendUrl();
        }
        if (org.springframework.util.StringUtils.hasText(configuredFrontend)) {
            String frontend = configuredFrontend.trim().replaceAll("/+$", "");
            if ((frontend.startsWith("http://") || frontend.startsWith("https://"))
                    && !frontend.contains("*")) {
                uris.add(frontend + "/oauth/callback");
            }
        }
        for (String origin : appProperties.getCors().getAllowedOrigins()) {
            if (origin == null) {
                continue;
            }
            String trimmed = origin.trim().replaceAll("/+$", "");
            if ((trimmed.startsWith("http://") || trimmed.startsWith("https://"))
                    && !trimmed.contains("*")) {
                uris.add(trimmed + "/oauth/callback");
            }
        }
        if (uris.isEmpty()) {
            // 仅用于满足构造校验；运行时 currentClient 会按实际 issuer 追加回调地址。
            uris.add("http://127.0.0.1/oauth/callback");
        }
        return new ArrayList<>(uris);
    }

    private RegisteredClient buildRegisteredClient(String clientId, String clientName,
                                                   List<String> redirectUris, List<String> scopes,
                                                   boolean requireProofKey,
                                                   boolean requireConsent,
                                                   TokenSettings tokenSettings) {
        RegisteredClient.Builder builder = RegisteredClient.withId(clientId)
                .clientId(clientId)
                .clientName(clientName)
                .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .authorizationGrantType(AuthorizationGrantType.REFRESH_TOKEN)
                .clientSettings(ClientSettings.builder()
                        .requireProofKey(requireProofKey)
                        .requireAuthorizationConsent(requireConsent)
                        .build())
                .tokenSettings(tokenSettings);
        if (redirectUris != null) {
            for (String redirectUri : redirectUris) {
                if (redirectUri != null && !redirectUri.isBlank()) {
                    builder.redirectUri(redirectUri.trim());
                }
            }
        }
        if (scopes != null) {
            for (String scope : scopes) {
                if (scope != null && !scope.isBlank()) {
                    builder.scope(scope.trim());
                }
            }
        }
        return builder.build();
    }

    @Bean
    public JWKSource<SecurityContext> jwkSource(OAuthJwkKeyStore jwkKeyStore) {
        // 从持久化 JWK 密钥文件加载（首次启动生成），重启后继续复用同一 RSA 密钥。
        return jwkKeyStore.loadOrCreate();
    }

    @Bean
    public JwtDecoder jwtDecoder(OAuthJwkKeyStore jwkKeyStore) {
        // 验签时同时接受历史工作目录下生成的旧密钥，避免升级或切换启动目录后旧单点登录令牌失效。
        return OAuth2AuthorizationServerConfiguration.jwtDecoder(jwkKeyStore.loadForVerification());
    }

    @Bean
    public JwtEncoder jwtEncoder(JWKSource<SecurityContext> jwkSource) {
        return new NimbusJwtEncoder(jwkSource);
    }

    @Bean
    public OAuth2TokenGenerator<?> tokenGenerator(JwtEncoder jwtEncoder,
                                                  OAuthSsoTokenCustomizer tokenCustomizer) {
        JwtGenerator jwtGenerator = new JwtGenerator(jwtEncoder);
        jwtGenerator.setJwtCustomizer(tokenCustomizer);
        OAuth2AccessTokenGenerator accessTokenGenerator = new OAuth2AccessTokenGenerator();
        return new DelegatingOAuth2TokenGenerator(
                jwtGenerator, accessTokenGenerator, publicClientRefreshTokenGenerator());
    }

    /**
     * 默认的 {@code OAuth2RefreshTokenGenerator} 在 Spring Authorization Server 中会主动跳过
     * 公共客户端的 authorization_code 授权（返回 null），导致 PKCE 公共客户端拿不到
     * refresh_token。这里按 TokenSettings.refreshTokenTimeToLive 统一签发 refresh_token，
     * 让扩展和织梦机等公共客户端都支持刷新令牌与轮换。
     */
    private OAuth2TokenGenerator<OAuth2RefreshToken> publicClientRefreshTokenGenerator() {
        return new OAuth2TokenGenerator<>() {
            private final StringKeyGenerator keyGenerator =
                    new Base64StringKeyGenerator(Base64.getUrlEncoder().withoutPadding(), 96);

            @Override
            public OAuth2RefreshToken generate(OAuth2TokenContext context) {
                if (!OAuth2TokenType.REFRESH_TOKEN.equals(context.getTokenType())) {
                    return null;
                }
                Instant issuedAt = Instant.now();
                Instant expiresAt = issuedAt.plus(
                        context.getRegisteredClient().getTokenSettings().getRefreshTokenTimeToLive());
                return new OAuth2RefreshToken(keyGenerator.generateKey(), issuedAt, expiresAt);
            }
        };
    }

    @Bean
    public OAuth2AuthorizationService authorizationService(
            JdbcTemplate jdbcTemplate, RegisteredClientRepository registeredClientRepository) {
        // 授权记录持久化到数据库（oauth2_authorization），重启后不会丢失。
        return new JdbcOAuth2AuthorizationService(jdbcTemplate, registeredClientRepository);
    }

    @Bean
    public OAuth2AuthorizationConsentService authorizationConsentService(
            JdbcTemplate jdbcTemplate, RegisteredClientRepository registeredClientRepository) {
        // 授权确认记录持久化到数据库（oauth2_authorization_consent），重启后无需重复确认。
        return new JdbcOAuth2AuthorizationConsentService(jdbcTemplate, registeredClientRepository);
    }

    @Bean
    public AuthorizationServerSettings authorizationServerSettings() {
        return AuthorizationServerSettings.builder().build();
    }
}
