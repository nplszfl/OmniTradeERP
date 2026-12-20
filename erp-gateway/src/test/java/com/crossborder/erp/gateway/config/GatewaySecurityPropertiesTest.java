package com.crossborder.erp.gateway.config;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 网关安全配置单元测试
 *
 * @author Huanghuixiang
 */
class GatewaySecurityPropertiesTest {

    @Test
    void shouldBeEnabledByDefault() {
        assertTrue(new GatewaySecurityProperties().isEnabled());
    }

    @Test
    void defaultWhitelistMustCoverLoginAndProbes() {
        List<String> paths = new GatewaySecurityProperties().getPublicPaths();

        assertTrue(paths.contains("/api/auth/login"), "登录必须匿名，否则没人能登录");
        assertTrue(paths.contains("/api/auth/register"));
        assertTrue(paths.contains("/api/v1/auth/login"));
        assertTrue(paths.contains("/actuator/**"), "k8s 探针不带 token");
    }

    @Test
    void defaultWhitelistMustNotContainBusinessPaths() {
        List<String> paths = new GatewaySecurityProperties().getPublicPaths();
        for (String p : paths) {
            assertFalse(p.startsWith("/api/order"), "订单接口不许匿名");
            assertFalse(p.startsWith("/api/finance"), "财务接口不许匿名");
            assertFalse(p.startsWith("/api/customer"), "客户接口不许匿名");
            assertFalse(p.startsWith("/api/supplier"), "供应商接口不许匿名");
            assertFalse(p.startsWith("/api/inventory"), "库存接口不许匿名");
        }
    }

    @Test
    void shouldDeduplicatePublicPaths() {
        GatewaySecurityProperties props = new GatewaySecurityProperties();
        props.setPublicPaths(new ArrayList<>(List.of("/api/auth/login", "/api/auth/login", "/actuator/**")));

        assertEquals(2, props.distinctPublicPaths().size());
    }

    @Test
    void shouldTolerateNullPublicPaths() {
        GatewaySecurityProperties props = new GatewaySecurityProperties();
        props.setPublicPaths(null);

        assertNotNull(props.getPublicPaths());
        assertTrue(props.distinctPublicPaths().isEmpty());
    }
}
