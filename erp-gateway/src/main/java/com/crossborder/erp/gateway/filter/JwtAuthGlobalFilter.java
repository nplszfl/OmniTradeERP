package com.crossborder.erp.gateway.filter;

import com.crossborder.erp.gateway.config.GatewaySecurityProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * 网关全局 JWT 鉴权过滤器 —— 默认拒绝（default-deny）
 *
 * <p>🔴 <b>修复前的严重缺陷</b>（2026-12-20 实测）：</p>
 * <ul>
 *   <li>全仓 23 个服务模块里只有 2 个引了 {@code spring-boot-starter-security}，
 *       其余 <b>21 个连认证框架都没有</b></li>
 *   <li>网关<b>没有任何全局鉴权 filter</b> —— 纯路由转发</li>
 *   <li>→ 任何能连到网关的人都能<b>匿名读写</b>订单 / 财务 / 客户 / 供应商 / 库存</li>
 * </ul>
 *
 * <p><b>为什么在网关做</b>：逐个服务引 security starter 会让它们退回 Spring Boot
 * 默认 basic auth → 全线 401（比现在更糟）。网关是<b>唯一能一次覆盖 21 个服务的点</b>。</p>
 *
 * <p><b>行为</b>：</p>
 * <ul>
 *   <li>白名单路径（登录/注册/刷新/健康检查/接口文档）→ 直接放行</li>
 *   <li>{@code OPTIONS} 预检 → 放行（否则浏览器 CORS 直接失败）</li>
 *   <li>其余路径：没带 token → 401；token 非法/过期/是 refresh → 401</li>
 *   <li>验签通过 → 把 userId 放进 {@code X-Auth-User-Id} 头透传给后端</li>
 * </ul>
 *
 * <p>📌 <b>默认拒绝是核心</b>：白名单是人工维护的，必然会漏。
 * 兜底必须是「拒绝」而不是「放行」—— 白名单漏写一个路径 = 该路径 401（看得见），
 * 而不是该路径裸奔（看不见）。</p>
 *
 * @author Huanghuixiang
 */
@Component
public class JwtAuthGlobalFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthGlobalFilter.class);

    private static final String BEARER_PREFIX = "Bearer ";
    /** 透传给后端的当前用户 ID 头 */
    public static final String HEADER_USER_ID = "X-Auth-User-Id";

    private final JwtTokenVerifier tokenVerifier;
    private final GatewaySecurityProperties properties;
    private final AntPathMatcher pathMatcher = new AntPathMatcher();
    private final ObjectMapper objectMapper = new ObjectMapper();

    public JwtAuthGlobalFilter(JwtTokenVerifier tokenVerifier, GatewaySecurityProperties properties) {
        this.tokenVerifier = tokenVerifier;
        this.properties = properties;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();

        if (!properties.isEnabled()) {
            return chain.filter(exchange);
        }

        String path = request.getPath().value();

        // 1) CORS 预检直接放行 —— 浏览器不会给预检带 Authorization 头
        if (HttpMethod.OPTIONS.equals(request.getMethod())) {
            return chain.filter(exchange);
        }

        // 2) 白名单放行
        if (isPublic(path)) {
            return chain.filter(exchange);
        }

        // 3) 取 token
        String header = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            return reject(exchange, path, "未登录或登录已过期");
        }
        String token = header.substring(BEARER_PREFIX.length()).trim();
        if (token.isEmpty()) {
            return reject(exchange, path, "未登录或登录已过期");
        }

        // 4) 验签 + 验期（网关不查库，保持无状态）
        Claims claims;
        try {
            claims = tokenVerifier.verify(token);
        } catch (JwtException | IllegalArgumentException e) {
            log.debug("网关 JWT 校验失败 path={} reason={}", path, e.getMessage());
            return reject(exchange, path, "登录已过期，请重新登录");
        }

        // 5) refresh token 不能当访问令牌用
        if (!tokenVerifier.isAccessToken(claims)) {
            log.debug("网关拒绝 refresh token path={}", path);
            return reject(exchange, path, "请使用访问令牌（refresh token 不能调用业务接口）");
        }

        // 6) 验签通过 → 把 userId 透传给后端
        String userId = resolveUserId(claims);
        ServerHttpRequest mutated = request.mutate()
            .header(HEADER_USER_ID, userId)
            .build();
        return chain.filter(exchange.mutate().request(mutated).build());
    }

    /** userId 可能在 userId claim（erp-user-service）或 subject（erp-tenant-service） */
    private String resolveUserId(Claims claims) {
        Object userId = claims.get("userId");
        if (userId != null) {
            return String.valueOf(userId);
        }
        String subject = claims.getSubject();
        return subject == null ? "" : subject;
    }

    private boolean isPublic(String path) {
        List<String> publicPaths = properties.distinctPublicPaths();
        for (String pattern : publicPaths) {
            if (pathMatcher.match(pattern, path)) {
                return true;
            }
        }
        return false;
    }

    private Mono<Void> reject(ServerWebExchange exchange, String path, String message) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        byte[] body;
        try {
            body = objectMapper.writeValueAsBytes(Map.of(
                "code", 401,
                "message", message
            ));
        } catch (Exception e) {
            body = ("{\"code\":401,\"message\":\"" + message + "\"}")
                .getBytes(StandardCharsets.UTF_8);
        }
        log.info("网关拒绝未认证请求 path={} reason={}", path, message);

        DataBuffer buffer = response.bufferFactory().wrap(body);
        return response.writeWith(Mono.just(buffer));
    }

    @Override
    public int getOrder() {
        // 排在 Sentinel / 限流之后、路由转发之前
        return Ordered.HIGHEST_PRECEDENCE + 100;
    }
}
