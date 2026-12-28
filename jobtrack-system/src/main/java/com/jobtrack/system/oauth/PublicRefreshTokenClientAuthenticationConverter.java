package com.jobtrack.system.oauth;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2ClientAuthenticationToken;
import org.springframework.security.web.authentication.AuthenticationConverter;
import org.springframework.util.StringUtils;

import java.util.HashMap;
import java.util.Map;

/**
 * 公共客户端 refresh_token 授权请求的客户端身份转换器。
 *
 * <p>Spring Security Authorization Server 内置的 {@code PublicClientAuthenticationConverter}
 * 只识别 {@code grant_type=authorization_code} 且带 {@code code_verifier} 的 PKCE 请求，
 * 导致公共客户端刷新令牌时 {@code /oauth2/token} 请求无法完成客户端认证并返回 401。
 * 这里在不降低 PKCE 校验强度的前提下，仅针对 refresh_token 请求补齐公共客户端认证：
 * 必须为表单 POST、携带唯一 {@code client_id}，且不得同时提交客户端密钥或断言。</p>
 */
public final class PublicRefreshTokenClientAuthenticationConverter implements AuthenticationConverter {

    @Override
    public Authentication convert(HttpServletRequest request) {
        if (!"POST".equalsIgnoreCase(request.getMethod())) {
            return null;
        }
        String grantType = request.getParameter("grant_type");
        if (!AuthorizationGrantType.REFRESH_TOKEN.getValue().equals(grantType)) {
            return null;
        }
        // 携带 Basic 头、client_secret 或私有密钥断言时交给 Spring Security 内置转换器处理。
        if (StringUtils.hasText(request.getHeader(HttpHeaders.AUTHORIZATION))
                || StringUtils.hasText(request.getParameter("client_secret"))
                || StringUtils.hasText(request.getParameter("client_assertion"))) {
            return null;
        }
        String[] clientIds = request.getParameterValues("client_id");
        if (clientIds == null) {
            return null;
        }
        if (clientIds.length != 1 || !StringUtils.hasText(clientIds[0])) {
            throw new OAuth2AuthenticationException(OAuth2ErrorCodes.INVALID_REQUEST);
        }
        Map<String, Object> additionalParameters = new HashMap<>();
        request.getParameterMap().forEach((name, values) -> additionalParameters.put(name,
                values.length == 1 ? values[0] : values.clone()));
        additionalParameters.remove("client_id");
        return new OAuth2ClientAuthenticationToken(clientIds[0].trim(),
                ClientAuthenticationMethod.NONE, null, additionalParameters);
    }
}
