package com.crossborder.erp.gateway.filter;

import com.crossborder.erp.gateway.config.GatewaySecurityProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 网关全局鉴权过滤器单元测试
 *
 * <p>用<b>真实</b>的 JJWT 签发 token，不用 mock ——
 * 过滤器最容易被写错的地方就是「看起来在验签，实际没验」，
 * 把签名逻辑 mock 掉就等于把要测的东西假设掉了。</p>
 *
 * @author Huanghuixiang
 */
class JwtAuthGlobalFilterTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String SECRET = "gateway-unit-test-secret-at-least-32-bytes!!";
    private static final SecretKey KEY = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));

    private JwtAuthGlobalFilter filter;

    @BeforeEach
    void setUp() {
        GatewaySecurityProperties props = new GatewaySecurityProperties();
        props.setEnabled(true);
        props.setPublicPaths(new java.util.ArrayList<>(List.of(
            "/api/auth/login",
            "/api/auth/register",
            "/api/auth/refresh",
            "/api/v1/auth/login",
            "/api/v1/auth/register",
            "/actuator/**",
            "/v3/api-docs/**",
            "/swagger-ui/**"
        )));
        filter = new JwtAuthGlobalFilter(new JwtTokenVerifier(SECRET), props);
    }

    /** 记录 filter 是否放行 + 放行时后端看到的 userId 头 */
    private record Chain(AtomicBoolean called, AtomicReference<String> userIdHeader) implements GatewayFilterChain {
        @Override
        public Mono<Void> filter(ServerWebExchange exchange) {
            called.set(true);
            userIdHeader.set(exchange.getRequest().getHeaders()
                .getFirst(JwtAuthGlobalFilter.HEADER_USER_ID));
            return Mono.empty();
        }
    }

    private Chain chain() {
        return new Chain(new AtomicBoolean(false), new AtomicReference<>());
    }

    private String accessToken(String userId) {
        return Jwts.builder()
            .claim("userId", userId)
            .claim("username", "admin")
            .claim("type", "access")
            .issuedAt(new Date())
            .expiration(new Date(System.currentTimeMillis() + 3600_000L))
            .signWith(KEY)
            .compact();
    }

    private String refreshToken(String userId) {
        return Jwts.builder()
            .claim("userId", userId)
            .claim("type", "refresh")
            .issuedAt(new Date())
            .expiration(new Date(System.currentTimeMillis() + 3600_000L))
            .signWith(KEY)
            .compact();
    }

    private MockServerWebExchange exchange(MockServerHttpRequest request) {
        return MockServerWebExchange.from(request);
    }

    private JsonNode body(MockServerWebExchange ex) {
        try {
            String raw = ex.getResponse().getBodyAsString().block();
            return MAPPER.readTree(raw == null ? "" : raw);
        } catch (Exception e) {
            throw new AssertionError("响应体不是 JSON", e);
        }
    }

    // ============ 白名单 ============

    @Test
    void shouldAllowLoginWithoutToken() {
        MockServerWebExchange ex = exchange(MockServerHttpRequest.post("/api/auth/login").build());
        Chain chain = chain();

        filter.filter(ex, chain).block();

        assertTrue(chain.called().get(), "登录接口必须放行，否则没人能登录");
    }

    @Test
    void shouldAllowRegisterWithoutToken() {
        MockServerWebExchange ex = exchange(MockServerHttpRequest.post("/api/auth/register").build());
        Chain chain = chain();

        filter.filter(ex, chain).block();

        assertTrue(chain.called().get());
    }

    @Test
    void shouldAllowTenantLoginWithoutToken() {
        MockServerWebExchange ex = exchange(MockServerHttpRequest.post("/api/v1/auth/login").build());
        Chain chain = chain();

        filter.filter(ex, chain).block();

        assertTrue(chain.called().get());
    }

    @Test
    void shouldAllowActuatorHealthWithoutToken() {
        MockServerWebExchange ex = exchange(MockServerHttpRequest.get("/actuator/health").build());
        Chain chain = chain();

        filter.filter(ex, chain).block();

        assertTrue(chain.called().get(), "k8s 探针不带 token，健康检查必须放行");
    }

    @Test
    void shouldAllowApiDocsWithoutToken() {
        MockServerWebExchange ex = exchange(MockServerHttpRequest.get("/v3/api-docs/erp-order").build());
        Chain chain = chain();

        filter.filter(ex, chain).block();

        assertTrue(chain.called().get());
    }

    @Test
    void shouldAllowOptionsPreflightWithoutToken() {
        MockServerWebExchange ex = exchange(MockServerHttpRequest.method(HttpMethod.OPTIONS, "/api/order/list").build());
        Chain chain = chain();

        filter.filter(ex, chain).block();

        assertTrue(chain.called().get(), "CORS 预检不带 Authorization，必须放行");
    }

    // ============ 默认拒绝 ============

    @Test
    void shouldRejectBusinessPathWithoutToken() {
        MockServerWebExchange ex = exchange(MockServerHttpRequest.get("/api/order/list").build());
        Chain chain = chain();

        filter.filter(ex, chain).block();

        assertFalse(chain.called().get(), "业务路径没带 token 必须拦下");
        assertEquals(HttpStatus.UNAUTHORIZED, ex.getResponse().getStatusCode());
        assertEquals(401, body(ex).get("code").asInt());
    }

    @Test
    void shouldRejectFinanceWriteWithoutToken() {
        MockServerWebExchange ex = exchange(
            MockServerHttpRequest.post("/api/finance/account").build());
        Chain chain = chain();

        filter.filter(ex, chain).block();

        assertFalse(chain.called().get());
        assertEquals(HttpStatus.UNAUTHORIZED, ex.getResponse().getStatusCode());
    }

    @Test
    void shouldRejectCustomerDeleteWithoutToken() {
        MockServerWebExchange ex = exchange(
            MockServerHttpRequest.delete("/api/customer/1").build());
        Chain chain = chain();

        filter.filter(ex, chain).block();

        assertFalse(chain.called().get());
    }

    @Test
    void shouldRejectGarbageToken() {
        MockServerWebExchange ex = exchange(MockServerHttpRequest.get("/api/order/list")
            .header(HttpHeaders.AUTHORIZATION, "Bearer not-a-jwt").build());
        Chain chain = chain();

        filter.filter(ex, chain).block();

        assertFalse(chain.called().get());
        assertEquals(HttpStatus.UNAUTHORIZED, ex.getResponse().getStatusCode());
    }

    @Test
    void shouldRejectBlankBearerToken() {
        MockServerWebExchange ex = exchange(MockServerHttpRequest.get("/api/order/list")
            .header(HttpHeaders.AUTHORIZATION, "Bearer    ").build());
        Chain chain = chain();

        filter.filter(ex, chain).block();

        assertFalse(chain.called().get());
    }

    @Test
    void shouldRejectNonBearerScheme() {
        MockServerWebExchange ex = exchange(MockServerHttpRequest.get("/api/order/list")
            .header(HttpHeaders.AUTHORIZATION, "Basic dXNlcjpwYXNz").build());
        Chain chain = chain();

        filter.filter(ex, chain).block();

        assertFalse(chain.called().get(), "只认 Bearer，Basic 不得放行");
    }

    @Test
    void shouldRejectTamperedToken() {
        String token = accessToken("1");
        String[] parts = token.split("\\.");
        String tampered = parts[0] + "." + parts[1] + "x." + parts[2];
        MockServerWebExchange ex = exchange(MockServerHttpRequest.get("/api/order/list")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + tampered).build());
        Chain chain = chain();

        filter.filter(ex, chain).block();

        assertFalse(chain.called().get(), "篡改过 payload 的 token 必须被签名挡住");
    }

    @Test
    void shouldRejectTokenSignedWithAnotherSecret() {
        SecretKey other = Keys.hmacShaKeyFor(
            "another-secret-key-at-least-32-bytes-long!!!!".getBytes(StandardCharsets.UTF_8));
        String foreign = Jwts.builder()
            .claim("userId", "1")
            .claim("type", "access")
            .expiration(new Date(System.currentTimeMillis() + 3600_000L))
            .signWith(other)
            .compact();
        MockServerWebExchange ex = exchange(MockServerHttpRequest.get("/api/order/list")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + foreign).build());
        Chain chain = chain();

        filter.filter(ex, chain).block();

        assertFalse(chain.called().get(), "用别的密钥签的 token 必须被拒");
    }

    @Test
    void shouldRejectExpiredToken() {
        String expired = Jwts.builder()
            .claim("userId", "1")
            .claim("type", "access")
            .issuedAt(new Date(System.currentTimeMillis() - 7200_000L))
            .expiration(new Date(System.currentTimeMillis() - 3600_000L))
            .signWith(KEY)
            .compact();
        MockServerWebExchange ex = exchange(MockServerHttpRequest.get("/api/order/list")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + expired).build());
        Chain chain = chain();

        filter.filter(ex, chain).block();

        assertFalse(chain.called().get());
    }

    @Test
    void shouldRejectRefreshTokenOnBusinessPath() {
        MockServerWebExchange ex = exchange(MockServerHttpRequest.get("/api/order/list")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + refreshToken("1")).build());
        Chain chain = chain();

        filter.filter(ex, chain).block();

        assertFalse(chain.called().get(),
            "refresh token 有效期是 access 的 30 倍，拿它调业务接口等于绕过过期控制");
        assertEquals(HttpStatus.UNAUTHORIZED, ex.getResponse().getStatusCode());
    }

    // ============ 放行 + 透传 ============

    @Test
    void shouldPassAndForwardUserIdWithValidToken() {
        MockServerWebExchange ex = exchange(MockServerHttpRequest.get("/api/order/list")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken("42")).build());
        Chain chain = chain();

        filter.filter(ex, chain).block();

        assertTrue(chain.called().get());
        assertEquals("42", chain.userIdHeader().get(), "验签通过后必须把 userId 透传给后端");
    }

    @Test
    void shouldForwardSubjectWhenNoUserIdClaim() {
        // erp-tenant-service 签的 token 用 subject 而不是 userId claim
        String token = Jwts.builder()
            .subject("tenant-user-7")
            .claim("tenantId", "t1")
            .expiration(new Date(System.currentTimeMillis() + 3600_000L))
            .signWith(KEY)
            .compact();
        MockServerWebExchange ex = exchange(MockServerHttpRequest.get("/api/tenant/list")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).build());
        Chain chain = chain();

        filter.filter(ex, chain).block();

        assertTrue(chain.called().get(), "没有 type claim 的老 token 按 access 处理");
        assertEquals("tenant-user-7", chain.userIdHeader().get());
    }

    // ============ 开关 ============

    @Test
    void shouldPassEverythingWhenDisabled() {
        GatewaySecurityProperties props = new GatewaySecurityProperties();
        props.setEnabled(false);
        JwtAuthGlobalFilter disabled =
            new JwtAuthGlobalFilter(new JwtTokenVerifier(SECRET), props);

        MockServerWebExchange ex = exchange(MockServerHttpRequest.get("/api/order/list").build());
        Chain chain = chain();

        disabled.filter(ex, chain).block();

        assertTrue(chain.called().get());
    }

    // ============ 白名单匹配 ============

    @Test
    void shouldNotAllowPathThatMerelyStartsWithWhitelistedPrefix() {
        // /api/auth/login-history 不是 /api/auth/login —— 不能因为前缀像就放行
        MockServerWebExchange ex = exchange(MockServerHttpRequest.get("/api/auth/login-history").build());
        Chain chain = chain();

        filter.filter(ex, chain).block();

        assertFalse(chain.called().get(), "白名单是精确路径，不能被相似前缀骗过");
    }

    @Test
    void shouldAllowAntPatternWildcardInWhitelist() {
        MockServerWebExchange ex = exchange(MockServerHttpRequest.get("/swagger-ui/index.html").build());
        Chain chain = chain();

        filter.filter(ex, chain).block();

        assertTrue(chain.called().get());
    }
}
