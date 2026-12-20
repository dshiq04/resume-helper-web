package com.jobtrack.system.oauth;

import com.jobtrack.system.config.AppProperties;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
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
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.authorization.InMemoryOAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.InMemoryOAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.context.AuthorizationServerContext;
import org.springframework.security.oauth2.server.authorization.context.AuthorizationServerContextHolder;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;
import org.springframework.security.oauth2.server.authorization.settings.TokenSettings;
import org.springframework.security.oauth2.server.authorization.token.DelegatingOAuth2TokenGenerator;
import org.springframework.security.oauth2.server.authorization.token.JwtGenerator;
import org.springframework.security.oauth2.server.authorization.token.OAuth2AccessTokenGenerator;
import org.springframework.security.oauth2.server.authorization.token.OAuth2RefreshTokenGenerator;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenGenerator;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.util.matcher.MediaTypeRequestMatcher;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.util.UUID;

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
            HttpSecurity http, OAuthFrontendSupport frontendSupport) throws Exception {
        http
                .oauth2AuthorizationServer((authorizationServer) -> {
                    http.securityMatcher(authorizationServer.getEndpointsMatcher());
                    authorizationServer
                            .authorizationEndpoint((authorizationEndpoint) -> authorizationEndpoint
                                    .consentPage("/oauth2/consent"))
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
    public RegisteredClientRepository registeredClientRepository() {
        AppProperties.OAuth oauth = appProperties.getOauth();
        RegisteredClient.Builder builder = RegisteredClient.withId(oauth.getClientId())
                .clientId(oauth.getClientId())
                .clientName(oauth.getClientName())
                .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .clientSettings(ClientSettings.builder()
                        .requireProofKey(true)
                        .requireAuthorizationConsent(true)
                        .build())
                .tokenSettings(TokenSettings.builder()
                        .authorizationCodeTimeToLive(oauth.getAuthorizationCodeTtl())
                        // OAuth 2.1 登录令牌有效期固定为 7 天（Redis 会话 TTL 与令牌一致）。
                        .accessTokenTimeToLive(oauth.getAccessTokenTtl())
                        .build());
        for (String redirectUri : oauth.getRedirectUris()) {
            if (redirectUri != null && !redirectUri.isBlank()) {
                builder.redirectUri(redirectUri.trim());
            }
        }
        for (String scope : oauth.getScopes()) {
            if (scope != null && !scope.isBlank()) {
                builder.scope(scope.trim());
            }
        }
        RegisteredClient baseClient = builder.build();
        // 扩展在用户主浏览器标签页中打开授权页，授权完成后回到当前授权服务器域下的回调地址，
        // 后端再跳转到 React 回调页通知扩展。回调地址按当前 issuer 动态加入，兼容不同部署域名/端口。
        return new RegisteredClientRepository() {
            @Override
            public void save(RegisteredClient registeredClient) {
                throw new UnsupportedOperationException("Static OAuth client registration");
            }

            @Override
            public RegisteredClient findById(String id) {
                if (!baseClient.getId().equals(id)) {
                    return null;
                }
                return currentClient();
            }

            @Override
            public RegisteredClient findByClientId(String clientId) {
                if (!baseClient.getClientId().equals(clientId)) {
                    return null;
                }
                return currentClient();
            }

            private RegisteredClient currentClient() {
                AuthorizationServerContext context = AuthorizationServerContextHolder.getContext();
                String issuer = context == null ? null : context.getIssuer();
                if (issuer == null || issuer.isBlank()) {
                    return baseClient;
                }
                String callback = issuer.replaceAll("/+$", "") + "/api/oauth/browser-callback";
                return RegisteredClient.from(baseClient)
                        .redirectUri(callback)
                        .build();
            }
        };
    }

    @Bean
    public JWKSource<SecurityContext> jwkSource() {
        KeyPair keyPair = generateRsaKey();
        RSAKey rsaKey = new RSAKey.Builder((RSAPublicKey) keyPair.getPublic())
                .privateKey((RSAPrivateKey) keyPair.getPrivate())
                .keyID(UUID.randomUUID().toString())
                .build();
        JWKSet jwkSet = new JWKSet(rsaKey);
        return new ImmutableJWKSet<>(jwkSet);
    }

    private static KeyPair generateRsaKey() {
        try {
            KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("RSA");
            keyPairGenerator.initialize(2048);
            return keyPairGenerator.generateKeyPair();
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    @Bean
    public JwtDecoder jwtDecoder(JWKSource<SecurityContext> jwkSource) {
        return OAuth2AuthorizationServerConfiguration.jwtDecoder(jwkSource);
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
        OAuth2RefreshTokenGenerator refreshTokenGenerator = new OAuth2RefreshTokenGenerator();
        return new DelegatingOAuth2TokenGenerator(
                jwtGenerator, accessTokenGenerator, refreshTokenGenerator);
    }

    @Bean
    public OAuth2AuthorizationService authorizationService() {
        return new InMemoryOAuth2AuthorizationService();
    }

    @Bean
    public OAuth2AuthorizationConsentService authorizationConsentService() {
        return new InMemoryOAuth2AuthorizationConsentService();
    }

    @Bean
    public AuthorizationServerSettings authorizationServerSettings() {
        return AuthorizationServerSettings.builder().build();
    }
}
