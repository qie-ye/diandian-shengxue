package com.fkw.common.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/**
 * JWT 工具类
 *
 * 使用 HMAC-SHA256 签名，secret 从环境变量 JWT_SECRET 注入。
 * Token 有效期 24 小时。
 */
@Slf4j
public final class JwtUtils {

    private JwtUtils() {}

    /** Token 有效期：24小时 */
    private static final long EXPIRATION_MS = 24 * 60 * 60 * 1000L;

    /** 默认 dev 密钥（生产环境必须通过 JWT_SECRET 覆盖） */
    private static final String DEFAULT_SECRET = "diandian-jwt-secret-dev-only";

    /**
     * 生成 JWT Token
     *
     * @param userId   用户 ID
     * @param username 用户名
     * @return JWT 字符串
     */
    public static String generateToken(Long userId, String username) {
        SecretKey key = getKey();
        Date now = new Date();
        Date expiration = new Date(now.getTime() + EXPIRATION_MS);

        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("username", username)
                .issuedAt(now)
                .expiration(expiration)
                .signWith(key)
                .compact();
    }

    /**
     * 校验并解析 Token
     *
     * @param token JWT 字符串
     * @return Claims，校验失败返回 null
     */
    public static Claims parseToken(String token) {
        try {
            SecretKey key = getKey();
            return Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (ExpiredJwtException e) {
            log.debug("[JwtUtils] Token已过期: {}", e.getMessage());
            return null;
        } catch (JwtException e) {
            log.debug("[JwtUtils] Token无效: {}", e.getMessage());
            return null;
        }
    }

    /**
     * 检查 Token 是否过期
     */
    public static boolean isExpired(String token) {
        try {
            Claims claims = parseToken(token);
            if (claims == null) return true;
            return claims.getExpiration().before(new Date());
        } catch (Exception e) {
            return true;
        }
    }

    /** Token 有效期（毫秒） */
    public static long getExpirationMs() {
        return EXPIRATION_MS;
    }

    private static SecretKey getKey() {
        String secret = System.getenv().getOrDefault("JWT_SECRET", DEFAULT_SECRET);
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }
}
