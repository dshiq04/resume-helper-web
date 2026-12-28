package com.jobtrack.system.oauth;

import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2ClientAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.util.StringUtils;

import java.util.Map;

/**
 * 校验公共客户端 refresh_token 请求的客户端身份。
 *
 * <p>只对 {@link ClientAuthenticationMethod#NONE} 且 {@code grant_type=refresh_token}
 * 的客户端认证请求生效；确认客户端存在且允许公共客户端认证后返回已认证的
 * {@link OAuth2ClientAuthenticationToken}，后续由 Spring 标准的
 * {@code OAuth2RefreshTokenAuthenticationProvider} 校验 refresh_token 归属与轮换。</p>
 */
public final class PublicRefreshTokenClientAuthenticationProvider implements AuthenticationProvider {

    private final RegisteredClientRepository registeredClientRepository;

    public PublicRefreshTokenClientAuthenticationProvider(
            RegisteredClientRepository registeredClientRepository) {
        this.registeredClientRepository = registeredClientRepository;
    }

    @Override
    public Authentication authenticate(Authentication authentication) throws AuthenticationException {
        if (!(authentication instanceof OAuth2ClientAuthenticationToken clientAuthentication)) {
            return null;
        }
        if (!ClientAuthenticationMethod.NONE.equals(
                clientAuthentication.getClientAuthenticationMethod())) {
            return null;
        }
        Map<String, Object> additional = clientAuthentication.getAdditionalParameters();
        if (additional == null || !AuthorizationGrantType.REFRESH_TOKEN.getValue()
                .equals(additional.get("grant_type"))) {
            return null;
        }
        Object principal = clientAuthentication.getPrincipal();
        String clientId = principal == null ? null : principal.toString();
        if (!StringUtils.hasText(clientId)) {
            throw invalidClient("client_id");
        }
        RegisteredClient registeredClient = registeredClientRepository.findByClientId(clientId);
        if (registeredClient == null) {
            throw invalidClient("client_id");
        }
        if (!registeredClient.getClientAuthenticationMethods()
                .contains(ClientAuthenticationMethod.NONE)) {
            throw invalidClient("authentication_method");
        }
        return new OAuth2ClientAuthenticationToken(registeredClient,
                ClientAuthenticationMethod.NONE, null);
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return OAuth2ClientAuthenticationToken.class.isAssignableFrom(authentication);
    }

    private static OAuth2AuthenticationException invalidClient(String message) {
        OAuth2Error error = new OAuth2Error(OAuth2ErrorCodes.INVALID_CLIENT,
                "Invalid client: " + message,
                "https://datatracker.ietf.org/doc/html/rfc6749#section-3.2.1");
        return new OAuth2AuthenticationException(error);
    }
}
