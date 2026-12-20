package com.crossborder.erp.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * 网关安全配置
 *
 * <p>前缀 {@code erp.gateway.security}：</p>
 * <ul>
 *   <li>{@code enabled} —— 是否启用全局 JWT 鉴权（默认 true）</li>
 *   <li>{@code public-paths} —— 免鉴权路径（登录/注册/刷新/健康检查/接口文档）</li>
 * </ul>
 *
 * <p>🔴 <b>为什么网关必须鉴权</b>（2026-12-20 实测）：全仓 23 个服务模块里
 * <b>只有 2 个</b>（{@code erp-user-service} / {@code erp-tenant-service}）引了
 * {@code spring-boot-starter-security}，其余 21 个<b>连认证框架都没有</b>，
 * 而网关<b>没有任何全局鉴权 filter</b>（纯路由转发）。
 * → 任何能连到网关的人都能<b>匿名读写</b>订单 / 财务 / 客户 / 供应商 / 库存。
 * → 网关是<b>唯一能一次覆盖这 21 个服务的点</b>（逐个服务引 starter 会让它们
 * 全部退回 Spring Boot 默认 basic auth → 全线 401，比现在更糟）。</p>
 *
 * <p>📌 <b>白名单只允许收窄</b>：新增业务路径默认<b>必须认证</b>；
 * 确实需要匿名的（登录/注册/健康检查/接口文档）才登记进来。</p>
 *
 * @author Huanghuixiang
 */
@ConfigurationProperties(prefix = "erp.gateway.security")
public class GatewaySecurityProperties {

    /** 是否启用全局 JWT 鉴权（默认开） */
    private boolean enabled = true;

    /**
     * 免鉴权路径（Ant 风格）
     *
     * <p>📌 判据：路径是<b>网关收到的原始路径</b>（带 {@code /api} 前缀），
     * 不是后端 controller 的路径 —— 网关鉴权发生在路由改写<b>之前</b>。</p>
     */
    private List<String> publicPaths = new ArrayList<>(List.of(
        // 登录 / 注册 / 刷新 token（erp-user-service）
        "/api/auth/login",
        "/api/auth/register",
        "/api/auth/refresh",
        // 租户自助登录 / 注册（erp-tenant-service）
        "/api/v1/auth/login",
        "/api/v1/auth/register",
        // 健康检查 / 指标（k8s liveness + readiness 探针）
        "/actuator/**",
        // 接口文档（外部贡献者要先看的入口）
        "/v3/api-docs/**",
        "/swagger-ui/**",
        "/swagger-ui.html",
        "/doc.html"
    ));

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public List<String> getPublicPaths() {
        return publicPaths;
    }

    public void setPublicPaths(List<String> publicPaths) {
        this.publicPaths = publicPaths == null ? new ArrayList<>() : publicPaths;
    }

    /** 去重后的白名单（保持声明顺序） */
    public List<String> distinctPublicPaths() {
        return List.copyOf(new LinkedHashSet<>(publicPaths));
    }
}
