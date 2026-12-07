package com.crossborder.tenant.controller;

import com.crossborder.tenant.entity.Tenant;
import com.crossborder.tenant.entity.TenantPlan;
import com.crossborder.tenant.entity.TenantStatus;
import com.crossborder.tenant.repository.TenantRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 租户列表接口测试
 *
 * <p>⚠️ 这个接口之前不存在 —— 前端 erp-web/src/views/tenant/index.vue 调用
 * {@code GET /api/tenant/list} 直接 404，页面靠 catch 分支的 mock 数据撑着。</p>
 *
 * <p>注意：网关路由是 {@code Path=/api/tenant/**} + {@code StripPrefix=0}，
 * 所以服务收到的路径是 {@code /api/tenant/list}，控制器根路径必须是 /api/tenant。</p>
 *
 * @author 火球鼠
 * @since 2026-11-02
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TenantListControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TenantRepository tenantRepository;

    @BeforeEach
    void setUp() {
        tenantRepository.deleteAll();
        tenantRepository.save(tenant("深圳跨境电商有限公司", TenantPlan.ENTERPRISE, TenantStatus.ACTIVE));
        tenantRepository.save(tenant("ShopSmart Global", TenantPlan.PROFESSIONAL, TenantStatus.ACTIVE));
        tenantRepository.save(tenant("过期租户", TenantPlan.STARTER, TenantStatus.EXPIRED));
    }

    private Tenant tenant(String name, TenantPlan plan, TenantStatus status) {
        return Tenant.builder()
                .name(name)
                .domain(name.hashCode() + ".example.com")
                .plan(plan)
                .status(status)
                .region("cn-shenzhen")
                .expiresAt(LocalDateTime.now().plusDays(30))
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
    }

    @Test
    @DisplayName("GET /api/tenant/list 返回租户列表（裸数组）")
    void listReturnsTenants() throws Exception {
        mockMvc.perform(get("/api/tenant/list").with(user("admin")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].name").exists())
                .andExpect(jsonPath("$[0].plan").exists())
                .andExpect(jsonPath("$[0].status").exists());
    }

    @Test
    @DisplayName("按状态过滤")
    void listFiltersByStatus() throws Exception {
        mockMvc.perform(get("/api/tenant/list").param("status", "EXPIRED").with(user("admin")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("过期租户"));
    }

    @Test
    @DisplayName("非法状态过滤 → 空列表而不是 500")
    void listHandlesInvalidStatus() throws Exception {
        mockMvc.perform(get("/api/tenant/list").param("status", "NOT_A_STATUS").with(user("admin")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("管理端列表未带 token → 401（管理端租户数据不再裸奔）")
    void adminListRequiresAuthentication() throws Exception {
        // 📌 **2026-12-05 外部 PR #17 的修复**（本测试原来断言的是相反的行为）：
        //    修复前 SecurityConfig 写的是 `.requestMatchers("/api/tenant/**").permitAll()`
        //    → `GET /api/tenant/list` **不带任何 token 就返回 200 + 真实租户数据**
        //    （实测：`curl http://localhost:8095/api/tenant/list` 直接吐租户列表），
        //    而 POST /api/tenant（建租户）、PUT、DELETE 也同样不需要认证。
        //    → 现在 /api/tenant/** 改为 authenticated()，未带 token 必须 401。
        //
        // 📌 注意：这条断言**锁住的是安全属性**，不是「某次实现的样子」——
        //    任何人再把 /api/tenant/** 改回 permitAll，本测试立刻红。
        mockMvc.perform(get("/api/tenant/list"))
                .andExpect(status().isUnauthorized())
                // 📌 401 必须带 JSON 报文（不是空 body）→ 前端能提示「请先登录」
                .andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    @DisplayName("管理端列表带 token → 200（登录后照常能用）")
    void adminListWithTokenStillWorks() throws Exception {
        // 📌 反向验证：加了认证**不等于**把功能焊死了 ——
        //    前端 erp-web 用 erp-user-service 登录拿到的 token 必须能调管理端列表。
        mockMvc.perform(get("/api/tenant/list").with(user("admin")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    @DisplayName("管理端写操作未带 token → 401（建/改/删租户不再裸奔）")
    void adminWriteEndpointsRequireAuthentication() throws Exception {
        // 📌 **这条锁的是「写」** —— 只锁 GET 的话，将来有人把 POST 改回 permitAll
        //    就等于「任何人都能往生产库里造租户」，而测试还是绿的。
        // 📌 修复前实测：`POST /api/tenant` 不带 token 直接 **200 + 真的建出一条租户记录**。
        mockMvc.perform(post("/api/tenant")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"未授权创建的租户\",\"domain\":\"unauth-probe\","
                                + "\"plan\":\"STARTER\",\"status\":\"ACTIVE\",\"region\":\"cn\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(delete("/api/tenant/00000000-0000-0000-0000-000000000000"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("默认拒绝（default-deny）：白名单之外的路径一律要认证")
    void unmatchedPathsRequireAuthentication() throws Exception {
        // 📌 **这条锁的是「兜底规则」** —— 外部 PR #17 报出的真缺陷不是某一条业务路径，
        //    而是 `anyRequest().permitAll()` → **整个服务全开**，
        //    白名单漏写一个路径就全裸奔。
        // 📌 所以要锁的是「**没匹配到任何白名单的路径也不许放行**」这条属性本身。
        mockMvc.perform(get("/api/tenant/does-not-exist-yet"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("接口文档保持匿名可读（外部贡献者要先看这个入口）")
    void apiDocsRemainPublic() throws Exception {
        // 📌 加了 default-deny 之后，文档路径必须**显式**放行 ——
        //    否则 `/v3/api-docs` 与 `/swagger-ui/index.html` 变 401
        //    → **本服务的接口文档对访客彻底消失**（而这正是外部贡献者要先看的入口）。
        // 📌 注意：springdoc 没配路径 → 走默认路径。
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("租户自助接口未带 token → 401 + JSON 报文（不是空 body）")
    void selfServiceRequiresToken() throws Exception {
        mockMvc.perform(get("/api/v1/tenant"))
                .andExpect(status().isUnauthorized())
                // 📌 Spring Security 默认在未认证时返回 403 **空 body**，
                // 前端拿不到任何信息 → 显式配了 AuthenticationEntryPoint 返回 401 + JSON。
                .andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    @DisplayName("仓储层可按状态统计")
    void repositoryCountsByStatus() {
        assertEquals(2L, tenantRepository.countByStatus(TenantStatus.ACTIVE));
        assertEquals(1L, tenantRepository.countByStatus(TenantStatus.EXPIRED));
        assertTrue(tenantRepository.findAllByOrderByCreatedAtDesc().size() >= 3);
    }
}
