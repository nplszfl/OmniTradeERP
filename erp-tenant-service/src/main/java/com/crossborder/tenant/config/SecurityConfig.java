package com.crossborder.tenant.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.access.AccessDeniedHandler;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 租户服务安全配置
 *
 * <p>🔴 <b>历史缺陷一（已修）</b>：规则是 {@code anyRequest().authenticated()}，
 * 但项目里<b>没有任何认证 provider / JWT 过滤器</b>往 SecurityContext 放 Authentication
 * （TenantFilter 只填 TenantContext，不是 Security 的认证入口）。
 * → 结果：除 /api/v1/auth/** 和 /actuator/** 外的<b>所有接口一律 403 空 body</b>，
 * 连管理端的 {@code GET /api/tenant/list} 都进不去 → 前端租户页面整页空白。</p>
 *
 * <p>🔴 <b>历史缺陷二（2026-12-06 修，外部 PR #17）</b>：为了让上面那个页面能打开，
 * 管理端整组 {@code /api/tenant/**} 被改成了 {@code permitAll}，兜底也还是
 * {@code anyRequest().permitAll()} → <b>整个服务全开</b>。
 * → 实测（合并前，本机 8095 端口）：
 * <pre>
 *   $ curl -s http://localhost:8095/api/tenant/list
 *   200  [{"id":"77777777-...","name":"杭州极客智造","domain":"hz-geek",...}]
 * </pre>
 * → **不带任何 token 就能读到真实租户数据**，
 * {@code POST /api/tenant}（建租户）、{@code PUT /api/tenant/{id}}、
 * {@code DELETE /api/tenant/{id}}（软删）同样裸奔。</p>
 *
 * <p><b>现在</b>（默认拒绝 default-deny）：</p>
 * <ul>
 *   <li>{@code /api/v1/auth/**} —— 租户自己的登录/注册，permitAll</li>
 *   <li>{@code /actuator/**} —— 健康检查，permitAll</li>
 *   <li>{@code /v3/api-docs/**}、{@code /swagger-ui/**} —— 接口文档，permitAll
 *       （本服务引了 springdoc 但没配路径 → 走默认路径；不放行的话文档对访客消失）</li>
 *   <li>{@code /api/tenant/**} —— 管理端租户管理，<b>authenticated</b>
 *       （前端用 erp-user-service 登录拿到的 token 就能调：
 *        两个服务读<b>同一个</b> {@code ${JWT_SECRET}}，
 *        且 user-service 的 token 缺 {@code tenantId} claim 时
 *        {@code getTenantIdFromToken} 返回 null 而<b>不抛异常</b> → 认证照样成立）</li>
 *   <li>{@code /api/v1/tenant/**}、{@code /api/v1/platforms/**} —— 租户自助，
 *       需要 tenant JWT（由 {@link TenantJwtAuthenticationFilter} 校验）</li>
 *   <li>其余一律 {@code anyRequest().authenticated()}</li>
 * </ul>
 *
 * <p>📌 显式配 {@link AuthenticationEntryPoint}：Spring Security 默认在未认证时返回
 * <b>403</b>（因为没配 httpBasic/formLogin），前端拿到的是<b>空 body</b>，
 * 完全不知道发生了什么。改成 401 + JSON 报文后前端能提示「请先登录」。</p>
 */
@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final TenantJwtAuthenticationFilter tenantJwtAuthenticationFilter;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint(authEntryPoint())
                .accessDeniedHandler(accessDeniedHandler()))
            .authorizeHttpRequests(auth -> auth
                // 租户自助的登录/注册
                .requestMatchers("/api/v1/auth/**").permitAll()
                .requestMatchers("/actuator/**").permitAll()
                // 📌 **API 文档必须保持匿名可读**（2026-12-06 补）：
                //    本服务引了 springdoc-openapi-starter-webmvc-ui，但 application.yml
                //    **没配 springdoc.* 路径** → 走默认路径 /v3/api-docs 与 /swagger-ui/index.html。
                //    → 加上 `anyRequest().authenticated()` 之后这两个路径被当成「需要认证」
                //    → 实测 /v3/api-docs 与 /swagger-ui/index.html 都会变 **401**
                //    → **本服务的接口文档对访客彻底消失**（而这正是外部贡献者要先看的入口）。
                //    ✅ 白名单只放**文档路径**，不放任何业务路径。
                .requestMatchers("/v3/api-docs/**").permitAll()
                .requestMatchers("/v3/api-docs").permitAll()
                .requestMatchers("/swagger-ui/**").permitAll()
                .requestMatchers("/swagger-ui.html").permitAll()
                // 管理端租户管理（列表/看板/账单/用量/套餐）—— **必须认证**
                // 📌 这一行是外部 PR #17 的修复（2026-12-06 合并）：
                //    修复前是 permitAll → `GET /api/tenant/list` **不带任何 token 就返回 200
                //    + 真实租户数据**（实测），且 POST/PUT/DELETE /api/tenant* 同样裸奔。
                .requestMatchers("/api/tenant/**").authenticated()
                // 租户自助接口：必须带 tenant JWT
                .requestMatchers("/api/v1/tenant/**").authenticated()
                .requestMatchers("/api/v1/platforms/**").authenticated()
                // 📌 **默认拒绝**（default-deny）：未匹配到任何白名单的路径一律要认证。
                //    修复前是 `anyRequest().permitAll()` → **整个服务全开**。
                .anyRequest().authenticated())
            .addFilterBefore(tenantJwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    /**
     * 未认证 → 401 + JSON（默认是 403 空 body，前端拿不到任何信息）
     */
    private AuthenticationEntryPoint authEntryPoint() {
        return (request, response, authException) -> {
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write(objectMapper.writeValueAsString(new java.util.HashMap<String, Object>() {{
                put("code", 401);
                put("message", "未登录或登录已过期，请重新登录");
                put("data", null);
            }}));
        };
    }

    /**
     * 已认证但权限不足 → 403 + JSON
     */
    private AccessDeniedHandler accessDeniedHandler() {
        return (request, response, deniedException) -> {
            response.setStatus(HttpStatus.FORBIDDEN.value());
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write(objectMapper.writeValueAsString(new java.util.HashMap<String, Object>() {{
                put("code", 403);
                put("message", "没有访问权限");
                put("data", null);
            }}));
        };
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
