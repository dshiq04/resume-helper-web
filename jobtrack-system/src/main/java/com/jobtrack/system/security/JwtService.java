package com.jobtrack.system.security;

import com.jobtrack.system.config.AppProperties;
import com.jobtrack.system.pojo.po.SysUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;

@Component
public class JwtService {

    private final SecretKey key;
    private final int ttlHours;

    public JwtService(AppProperties properties) {
        this.key = Keys.hmacShaKeyFor(properties.getJwt().getSecret().getBytes(StandardCharsets.UTF_8));
        this.ttlHours = properties.getJwt().getTtlHours();
    }

    public IssuedToken issue(SysUser user, String sessionId) {
        LocalDateTime expiresAt = LocalDateTime.now().plusHours(ttlHours);
        Date issued = new Date();
        String token = Jwts.builder()
                .subject(String.valueOf(user.getId()))
                .claim("tenantId", user.getTenantId())
                .claim("username", user.getUsername())
                .claim("displayName", user.getDisplayName())
                .claim("role", user.getRole())
                .claim("sid", sessionId)
                .issuedAt(issued)
                .expiration(Date.from(expiresAt.atZone(ZoneId.systemDefault()).toInstant()))
                .signWith(key)
                .compact();
        return new IssuedToken(token, expiresAt);
    }

    public AuthPrincipal parse(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        // mfaTicket 只是登录第二步的短期票据，不能当作访问令牌使用。
        if (Boolean.TRUE.equals(claims.get("mfa"))) {
            throw new IllegalArgumentException("MFA ticket cannot be used as an access token");
        }
        String userId = claims.getSubject();
        String tenantId = String.valueOf(claims.get("tenantId"));
        String role = String.valueOf(claims.getOrDefault("role", "USER"));
        String displayName = claims.get("displayName") == null
                ? "" : String.valueOf(claims.get("displayName"));
        String sessionId = claims.get("sid") == null ? "" : String.valueOf(claims.get("sid"));
        return new AuthPrincipal(userId, tenantId, String.valueOf(claims.get("username")),
                displayName, role, sessionId);
    }

    /**
     * 密码校验通过后、TOTP 验证完成前签发的短期票据。
     * 票据只证明“第一因子已通过”，不代表登录成功，也不会写入会话。
     */
    public MfaTicket issueMfaTicket(SysUser user) {
        LocalDateTime expiresAt = LocalDateTime.now().plusMinutes(MFA_TICKET_MINUTES);
        String ticketId = java.util.UUID.randomUUID().toString().replace("-", "");
        String token = Jwts.builder()
                .subject(String.valueOf(user.getId()))
                .claim("mfa", true)
                .claim("jti", ticketId)
                .issuedAt(new Date())
                .expiration(Date.from(expiresAt.atZone(ZoneId.systemDefault()).toInstant()))
                .signWith(key)
                .compact();
        return new MfaTicket(token, ticketId, user.getId(), expiresAt);
    }

    public ParsedMfaTicket parseMfaTicket(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            if (!Boolean.TRUE.equals(claims.get("mfa"))) {
                throw new IllegalArgumentException("not an MFA ticket");
            }
            if (claims.getId() == null || claims.getSubject() == null) {
                throw new IllegalArgumentException("incomplete MFA ticket");
            }
            return new ParsedMfaTicket(claims.getSubject(), claims.getId());
        } catch (io.jsonwebtoken.ExpiredJwtException exception) {
            throw new MfaTicketExpiredException();
        } catch (io.jsonwebtoken.JwtException | IllegalArgumentException exception) {
            throw new IllegalArgumentException("invalid MFA ticket", exception);
        }
    }

    public int mfaTicketMinutes() {
        return MFA_TICKET_MINUTES;
    }

    public int ttlHours() {
        return ttlHours;
    }

    private static final int MFA_TICKET_MINUTES = 5;

    public record IssuedToken(String token, LocalDateTime expiresAt) {
    }

    public record MfaTicket(String token, String ticketId, String userId, LocalDateTime expiresAt) {
    }

    public record ParsedMfaTicket(String userId, String ticketId) {
    }

    /** 票据过期与签名错误分开处理，便于前端提示“重新登录”。 */
    public static class MfaTicketExpiredException extends IllegalArgumentException {
    }
}
