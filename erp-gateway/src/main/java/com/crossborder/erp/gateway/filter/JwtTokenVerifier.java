package com.crossborder.erp.gateway.filter;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;

/**
 * 网关侧 JWT 校验器 —— 只验签 + 验期，不查库
 *
 * <p>网关只做「<b>你有没有合法身份</b>」的判定；「<b>你能做什么</b>」（角色/权限）
 * 仍由后端服务自己负责（{@code erp-user-service} 按 {@code t_user_role} 实时查库）。
 * 这样网关保持无状态，不会在每个请求上打 DB。</p>
 *
 * <p>📌 <b>密钥与后端服务同源</b>：都读 {@code ${JWT_SECRET}}，
 * 网关不需要自己签发 token —— 它只验后端签的。</p>
 *
 * <p>🔴 <b>密钥不许有默认值</b>：{@code @Value("${jwt.secret}")} 不带默认值 →
 * 缺环境变量时<b>启动失败</b>，比「带着已知密钥上线」安全得多
 * （第 64 道闸门 {@code check-jwt-secret-runtime.py} 守着这条）。</p>
 *
 * @author Huanghuixiang
 */
@Component
public class JwtTokenVerifier {

    private final SecretKey signingKey;

    public JwtTokenVerifier(@Value("${jwt.secret}") String secret) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException(
                "JWT_SECRET 必须配置且长度 >= 32 字节（HMAC-SHA256 要求 256 位）");
        }
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 校验 token 签名与有效期
     *
     * @param token JWT 字符串（不含 "Bearer " 前缀）
     * @return 解析出的 claims
     * @throws JwtException 签名错误 / 过期 / 格式非法
     */
    public Claims verify(String token) {
        return Jwts.parser()
            .verifyWith(signingKey)
            .build()
            .parseSignedClaims(token)
            .getPayload();
    }

    /**
     * token 是不是<b>访问令牌</b>
     *
     * <p>📌 {@code erp-user-service} 签发的 refresh token 带 {@code type=refresh}，
     * 有效期是 access 的 30 倍。<b>网关必须拒掉它</b> ——
     * 否则一个 60 天的 refresh token 就等价于 60 天的会话令牌。</p>
     */
    public boolean isAccessToken(Claims claims) {
        Object type = claims.get("type");
        // 老 token 可能没有 type claim（erp-tenant-service 签的不带）→ 按 access 处理
        return type == null || "access".equals(String.valueOf(type));
    }
}
