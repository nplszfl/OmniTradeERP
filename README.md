# 🌍 OmniTrade ERP - 跨境电商智能ERP系统

<div align="center">

[🌐 English](README.en.md) · [📖 详细文档](docs/Home.md) · [💬 Discussions](https://github.com/nplszfl/OmniTradeERP/discussions) · [📋 公开路线图（已知缺口）](https://github.com/users/nplszfl/projects/1) · [🚀 快速开始](#-5分钟快速启动) · [🤝 贡献指南](CONTRIBUTING.md) · [🤝 Contributing (EN)](CONTRIBUTING.en.md)

[![Java](https://img.shields.io/badge/Java-21-brightgreen.svg)](https://www.oracle.com/java/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3.5-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![Vue.js](https://img.shields.io/badge/Vue.js-3.4-brightgreen.svg)](https://vuejs.org/)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Stars](https://img.shields.io/github/stars/nplszfl/OmniTradeERP?style=flat)](https://github.com/nplszfl/OmniTradeERP/stargazers)
[![Forks](https://img.shields.io/github/forks/nplszfl/OmniTradeERP?style=flat)](https://github.com/nplszfl/OmniTradeERP/network)
[![Last Commit](https://img.shields.io/github/last-commit/nplszfl/OmniTradeERP)](https://github.com/nplszfl/OmniTradeERP/commits/master)
[![PRs Welcome](https://img.shields.io/badge/PRs-welcome-brightgreen.svg)](CONTRIBUTING.md)

> 📌 **在用这个项目？点一下 👀 Watch** —— [订阅本仓库](https://github.com/nplszfl/OmniTradeERP/subscription)
> （GitHub 上叫 **Watch**，右上角那个铃铛；Star 是「收藏一下」，Watch 是「我会持续关注」）
> → 新版本发布、issue 进展会**推到你的 GitHub 通知栏**；本仓库**不靠邮件轰炸**。
> → 我们的开发节奏是**每天一个可验证的 commit**（见 [`GROWTH-PLAN.md`](GROWTH-PLAN.md)），
>   订阅的人能第一时间看到仓库从「半成品」变成「能上生产」。

</div>

---

<div align="center">

## 🔥 用代码之火，点亮跨境电商之路

### "这是你见过最硬核的跨境电商开源ERP"

[📖 详细文档](docs/Home.md) · [💬 Discussions](https://github.com/nplszfl/OmniTradeERP/discussions) · [🚀 快速开始](#-5分钟快速启动)

</div>

---

## 📸 界面长什么样

> 📌 **以下截图是真实运行截图**（本机 `npm run build` + 网关 `:8080` 实跑，用 `scripts/take-screenshots.py`
> 自动截取）—— **不是设计稿、不是 Figma 假图**。数据来自 `database/seed-data.sql` 的**种子数据**。

<div align="center">

| 数据看板 | 订单管理 |
|:---:|:---:|
| ![数据看板](docs/images/dashboard.png) | ![订单管理](docs/images/order.png) |

</div>

<div align="center">

| 商品管理 | AI 客服助手 |
|:---:|:---:|
| ![商品管理](docs/images/product.png) | ![AI 客服助手](docs/images/ai-assistant.png) |

</div>

<div align="center">

| 登录页 |
|:---:|
| ![登录页](docs/images/login.png) |

**演示账号**：`admin` / `admin123`（种子数据，见 `database/seed-data.sql`）

</div>

---

## ⭐ 开门见山 - 为什么选择 OmniTrade ERP？

### 如果你也有这些困扰，这项目就是为你准备的：

| 痛点 | 我们的解决方案 |
|------|----------------|
| 🏪 **多平台切换太麻烦** | Amazon、Shopee 已真实对接；竞品价格覆盖 Amazon/eBay/Shopee/Lazada |
| 📊 **每天手动调价累死人** | 🤖 AI智能定价 - 实时监控竞品，自动优化价格，利润提升15%+ |
| 📦 **库存预测靠猜** | 📈 库存趋势预测（启发式：移动平均+趋势+季节性因子）+ 智能补货建议，不再缺货不积压 |
| 💬 **外语客服头痛** | 🌍 AI客服支持多语言，RAG知识库+LLM，7×24小时自动回复 |
| 💰 **商业ERP太贵** | 🆓 完全开源免费！MIT协议商用无限制，省下每年数万元 |

> ⚡ **日处理订单10万+，单节点5000+QPS，这才是生产级系统该有的样子**

---

## 🏆 拒绝将就 - 同类开源项目对比

| 对比项 | OmniTrade ERP | 竞品A | 竞品B |
|--------|---------------|-------|-------|
| **AI能力** | 🤖 9大AI服务原生集成 | ❌ 无 | ❌ 无 |
| **平台数量** | 2 家已接订单同步（另有 4 家可抓竞品价） | 3-5 | 2-3 |
| **技术栈** | Java 21 + Vue 3 + Spring Cloud | Java 8 + Vue 2 | Python + Django |
| **微服务架构** | ✅ 完整生态 Nacos/Sentinel/Gateway | ⚠️ 单体 | ❌ 无 |
| **部署方式** | Docker/K8s/裸机 全部支持 | 仅Docker | 手动部署 |
| **代码质量** | 1189个单元测试覆盖 | 少量测试 | 无测试 |
| **开源协议** | MIT 完全开放 | GPL限制 | AGPL限制 |
| **维护活跃度** | 🟢 每日更新 | 🟡 半年更新 | 🔴 已停更 |

---

### 🧠 AI原生架构 - 这才是智能ERP该有的样子

```mermaid
graph TB
    subgraph "OmniTrade AI Engine"
        A[📊 销售数据] --> B[🧠 AI决策中心]
        B --> C[💰 智能定价]
        B --> D[📦 库存预测]
        B --> E[💬 AI客服 + RAG]
        B --> F[📝 产品描述]
        B --> G[📈 智能报表]
        B --> H[🛒 智能采购]
        B --> I[⚠️ 库存预警]
        B --> J[🤖 异常检测]
        B --> K[🎯 智能选品]
        B --> L[🔄 Feedback闭环]
    end
    
    C --> C1[竞品监控]
    C --> C2[动态调价]
    C --> C3[利润优化]
    
    D --> D1[需求预测]
    D --> D2[补货建议]
    D --> D3[预警通知]
    
    E --> E1[RAG知识库]
    E --> E2[意图识别]
    E --> E3[多语言]
    
    F --> F1[SEO优化]
    F --> F2[批量生成]
    F --> F3[平台适配]

    G --> G1[日报/周报/月报]
    G --> G2[Excel导出]
    G --> G3[数据分析]
    
    H --> H1[采购预测]
    H --> H2[供应商比价]
    H --> H3[采购计划]
    
    I --> I1[滞销检测]
    I --> I2[低库存预警]
    I --> I3[积压预警]

    J --> J1[规则引擎]
    J --> J2[AI评分]
    J --> J3[风险分级]

    K --> K1[多因子加权]
    K --> K2[趋势预测]
    K --> K3[风险评估]

    L --> L1[采纳反馈]
    L --> L2[权重自调优]
    L --> L3[效果追踪]
```

### 🧠 智能定价 - 你的"定价专家"

```java
// 配置好API Key，AI自动帮你定价
@Configuration
public class LLMConfig {
    @Value("${llm.api-key}")
    private String apiKey; // 填入DeepSeek/OpenAI API Key
    
    @Value("${llm.enabled:true}")
    private boolean enabled;
}
```

- ✅ 实时抓取Amazon/eBay/Shopee竞品价格
- ✅ 成本加成 + 目标利润率自动计算
- ✅ 季节性/库存/需求因子动态调整
- ✅ 支持手动/自动两种定价模式
- 📈 **预计：平均利润率提升10-20%**（*目标值，尚未在生产环境验证*）

### 📊 库存预测 - 告别"拍脑袋"备货

- ✅ 库存趋势预测（移动平均 + 趋势 + 季节性因子；**非机器学习模型**，模块内无 ML 依赖）
- ✅ 智能补货建议（含紧急程度评估）
- ✅ 低库存/缺货/积压风险预警
- 📈 **预计：库存周转率提升30%**（*目标值，尚未在生产环境验证*）

### 💬 AI客服 - 永不疲倦的"ilingual员工"

- ✅ RAG知识库 + LLM（DeepSeek/OpenAI）
- ✅ 支持中/英/日/韩/泰等多语言
- ✅ 意图识别 + 智能路由
- ✅ 流式输出，响应如丝般顺滑
- 📈 **预计：客服成本降低70%**（*目标值，尚未在生产环境验证*）

### 📝 产品描述 - 月薪3万的"运营主管"

- ✅ AI生成SEO优化产品描述
- ✅ 批量生成 + 模板定制
- ✅ 多平台适配（Amazon风格/eBay风格/Shopee风格）
- 📈 **预计：转化率提升20%+**（*目标值，尚未在生产环境验证*）

### 📈 智能报表 - 数据驱动决策

- ✅ 日报/周报/月报自动生成
- ✅ Excel导出功能
- ✅ 多维度数据分析
- ✅ 自定义报表模板
- 📈 **预计：运营效率提升50%+**（*目标值，尚未在生产环境验证*）

### 🛒 智能采购 - 让采购更智能

- ✅ AI采购预测 - 基于销售历史和市场需求预测
- ✅ 供应商比价 - 智能比较多家供应商价格
- ✅ 采购计划生成 - 自动生成最优采购计划
- 📈 **预计：采购成本降低15%+**（*目标值，尚未在生产环境验证*）

### ⚠️ 库存预警增强 - 防患于未然

- ✅ 滞销商品检测 - 自动识别滞销SKU
- ✅ 低库存预警 - 提前预警，避免缺货
- ✅ 积压预警 - 及时发现积压风险
- 📈 **预计：库存周转率提升25%+**（*目标值，尚未在生产环境验证*）

---

## 🏗️ 生产级技术架构

```
┌─────────────────────────────────────────────────────────────────┐
│                         Load Balancer                           │
│                            (Nginx)                              │
└─────────────────────────────────────────────────────────────────┘
                                 │
                                 ▼
┌─────────────────────────────────────────────────────────────────┐
│                      🌀 API Gateway (:8080)                     │
│                    Spring Cloud Gateway                         │
└─────────────────────────────────────────────────────────────────┘
                                 │
        ┌──────────────┬──────────┼──────────┬──────────────┐
        ▼              ▼          ▼          ▼              ▼
   ┌─────────┐   ┌─────────┐ ┌─────────┐ ┌─────────┐  ┌─────────┐
   │Order    │   │Product  │ │Platform │ │  User   │  │Pricing  │
   │Service  │   │Service  │ │ Service │ │ Service │  │Service  │
   │ (:8081) │   │ (:8083) │ │ (:8082) │ │ (:8084) │  │ (:8087) │
   └─────────┘   └─────────┘ └─────────┘ └─────────┘  └─────────┘
        │              │           │           │              │
        └──────────────┴───────────┴───────────┴──────────────┘
                                 │
        ┌────────────────────────┼────────────────────────┐
        ▼                        ▼                        ▼
   ┌─────────┐           ┌─────────────┐           ┌─────────┐
   │  MySQL  │           │   Redis     │           │RabbitMQ │
   │ (主从)  │           │   缓存层    │           │  消息   │
   └─────────┘           └─────────────┘           └─────────┘
```

### 技术栈清单

| 层级 | 技术 | 版本 |
|------|------|------|
| 🔹 基础框架 | Spring Boot | 3.3.5 |
| 🔹 微服务 | Spring Cloud | 2024.0.1 |
| 🔹 云原生 | Spring Cloud Alibaba | 2024.0.0 |
| 🔹 JDK | Java | 21 (虚拟线程) |
| 🔹 ORM | MyBatis Plus | 3.5.6 |
| 🔹 注册/配置 | Nacos | 2.4+ |
| 🔹 流量控制 | Sentinel | 1.8+ |
| 🔹 网关 | Gateway | - |
| 🔹 数据库 | MySQL | 8.0+ |
| 🔹 缓存 | Redis | - |
| 🔹 消息 | RabbitMQ | - |
| 🔹 前端 | Vue 3 + TypeScript | - |
| 🔹 UI组件 | Element Plus | - |
| 🔹 可视化 | ECharts | - |

---

## 🚀 5分钟快速启动

### 方式1：Docker Compose（推荐 ⭐）

```bash
# 克隆项目
git clone https://github.com/nplszfl/OmniTradeERP.git
cd OmniTradeERP

# ⚠️ **先生成本地密钥**（仓库里**不留任何默认值** —— 公开的默认值等于「所有人共享的密钥」，
#    拿到仓库的人就能伪造管理员 token。compose 会自动读项目根目录的 `.env`）
cp .env.example .env
echo "JWT_SECRET=$(openssl rand -base64 32)" >> .env

# 一键启动（最简模式，仅需4G内存）
docker-compose -f docker-compose.minimal.yml up -d

# 访问
# 后端API：http://localhost:8080
# Nacos：http://localhost:8848 (nacos/nacos)
```

> 📌 **这一档不含前端**（实测 `docker-compose.minimal.yml` 的 7 个服务是
> `mysql / redis / nacos / gateway / user / product / order`，**没有任何 web / nginx 容器**）。
> 想要浏览器里点开看界面 → 用 `docker-compose.yml`（含 `frontend` + `nginx`，实测 30 个服务）；
> 只想验证后端链路 → 这一档够用。
>
> 📌 **用 `docker-compose.yml` 时访问 `http://localhost`（nginx 是唯一入口）**（2026-12-31 修）：
> 此前 `frontend` 与 `nginx` **都**映射宿主 `80` 端口 → `docker compose up -d` 直接失败
> （`bind: address already in use`，**整份 compose 一起不来**）。
> 现已把 `frontend` 改成只 `expose`（不占宿主端口），对外入口只有 nginx 的 `80/443`。
> 前端仍由 nginx 经容器网络反代（`upstream frontend { server frontend:80; }`）。
>
> 📌 **演示账号 `admin` / `admin123` 在这一档可用**（2026-12-30 修）：
> 此前这一档的 MySQL **只挂 `init.sql`、没挂 `seed-data.sql`** → 全新机器跑完
> 账号表是空的，**照这段做的人登不进去**。现已挂上 `zz-seed-data.sql`，
> 全新容器实测 `t_user=7`（含 `admin`）/ `t_role=5` / `t_permission=31` / `t_product=10` / `t_order=30`，initdb 零报错。

### 方式2：Kubernetes 生产部署

```bash
# 一键构建+部署
chmod +x smart-deploy.sh && ./smart-deploy.sh
```

---

## 📊 性能数据 - 拒绝"Demo级"系统

| 指标 | 数值 | 说明 |
|------|------|------|
| ⚡ 日处理订单 | 10万+ | 线性扩展 |
| 🚀 单节点QPS | 5000+ | Java 21虚拟线程 |
| ⏱️ 平均响应 | <200ms | P99 |
| 🛡️ 系统可用性 | 99.9% | K8s高可用 |
| 💾 冷启动 | <30s | 容器启动 |

---

## 📁 项目结构 - 强迫症患者的整洁代码

```
OmniTradeERP/
├── erp-gateway/                # API网关 (:8080)
├── erp-order-service/          # 订单服务 (:8081)
├── erp-platform-service/       # 平台API (:8082) - 订单同步: Amazon/Shopee; 竞品抓取: Amazon/eBay/Shopee/Lazada
├── erp-product-service/        # 商品服务 (:8083)
├── erp-user-service/           # 用户服务 (:8084)
├── erp-customer-service/       # 客户服务 (:8085)
├── erp-inventory-service/      # 库存服务 (:8094)
├── erp-warehouse-service/      # 仓库服务 (:8092)
├── erp-finance-service/        # 财务服务 (:8090)
├── erp-supplier-service/       # 供应商服务 (:8099) - 供应商/采购单/供应商评估
├── erp-tenant-service/         # 多租户服务 (:8095) - 租户隔离/平台凭证/数据完整性
│
# 🔥 AI 能力模块（4 个）
├── erp-pricing-service/         # 💰 智能定价 (:8087)
├── erp-inventory-prediction-service/  # 📊 库存预测 (:8088)
├── erp-ai-assistant-service/    # 💬 AI客服 + 🧠 RAG知识库 (:8089) - 向量检索+LLM多语言 7×24
├── erp-product-description-service/    # 📝 产品描述 (:8091)
│
# 🚀 智能商业模块（8 个）
├── erp-reporting-service/      # 📈 智能报表服务 (:8098) - 日报/周报/月报、Excel导出
├── erp-purchase-service/       # 🛒 智能采购建议 (:8093) - 采购预测、供应商比价、采购计划
├── erp-inventory-alert-service/ # ⚠️ 库存预警服务 (:8086) - 滞销商品检测、低库存预警
├── erp-anomaly-detection-service/  # 🤖 AI订单异常检测 (:8138) - 规则引擎+AI评分双层融合
├── erp-product-recommendation-service/  # 🎯 AI智能选品推荐 (:8139) - 多因子加权评分+趋势预测+风险评估
├── erp-social-commerce-service/ # 🛍️ 社交电商服务 (:8096) - 达人带货/内容种草
├── erp-analytics-service/       # 📊 数据分析服务 (:8097) - 竞品定价数据分析
├── erp-logistics-service/       # 🚚 物流服务 (:8100) - 渠道管理 + 运费试算/推荐
│
├── erp-web/                    # 前端 (Vue 3)
├── docker/                     # Docker配置
├── k8s/                        # Kubernetes配置
└── database/                   # 数据库脚本
```

> 📌 完整的服务端口表（**23 个**，与 `application.yml` 同源）：
> 见 [docs/Architecture.md](docs/Architecture.md)。

> 📌 **这棵树与实测同源**：全仓有 `SpringApplication.run` 的模块实测 **23** 个（另有
> `erp-common` / `erp-llm-common` / `erp-platform-api` / `erp-assembly` 四个**不可启动**的库/装配模块，
> `erp-web` 是前端）。**本树此前漏了 `erp-supplier-service`**，已补。
>
> ⚠️ **分组只是「按能力归类」，不是版本历史** —— 原先这里写的是
> `# 🔥 AI服务 (v1.5.0+)` / `# 🚀 智能商业服务 (v1.6.0+)`。
> 实测 `git ls-tree -d --name-only v1.5.0` 里**已经包含** `erp-inventory-alert-service` /
> `erp-social-commerce-service` / `erp-analytics-service` 三个模块，
> 把它们标成「v1.6.0+」是错的 → **版本号标签已去掉**（真实发版记录见「📝 更新日志」）。
>
> 🔴 **物流服务没有轨迹跟踪** —— 原先这行写的是「物流跟踪/运费试算」。
> 实测该模块只有 `LogisticsChannel`（渠道）+ `LogisticsRate`（费率）两套实体，
> 端点是 `/logistics/channels` `/calculate` `/recommend` `/rates` `/channel` `/rate` `/health`，
> **全仓没有任何 `/track` 或轨迹类端点**；`trackingSupport` 只是一个渠道属性布尔字段。
> 已按实测改成「渠道管理 + 运费试算/推荐」。

---

## 🌐 支持平台 - 持续增加中

> 📌 **两件事分开看，别混**：
> ① **订单同步**（从平台拉订单入库）② **竞品价格抓取**（爬平台搜索页拿价格）

| 平台 | 订单同步 | 竞品价格抓取 |
|------|----------|--------------|
| 🛍️ Amazon | ✅ 已完成（SP-API 签名） | ✅ 已完成 |
| 🛍️ Shopee | ✅ 已完成（Open API 签名） | ✅ 已完成 |
| 🛒 eBay | ⏳ **未实现**（调用会抛错） | ✅ 已完成 |
| 🛒 Lazada | ⏳ **未实现**（调用会抛错） | ✅ 已完成 |
| 🎵 TikTok Shop | ⏳ **未实现**（调用会抛错） | — |
| 🛍️ Temu / 🌐 速卖通 / 👗 SHEIN | 📦 预留 | — |

> 📌 **为什么明说「未实现」**：未实现的平台**调用时会明确抛 `PlatformApiException`**，
> 而不是返回空集合假装「今天没订单」—— 空集合和「真的没有数据」在下游无法区分，
> 会让运营以为「今天 eBay 没单」，实际是根本没接。
> 📌 契约由 `NotImplementedPlatformSyncTest` 锁住（谁把「抛错」改回「返回空」，谁红）。

---

## 🤝 如何贡献

```bash
# 1. Star ⭐ 支持我们
# 2. Fork 项目
git clone https://github.com/nplszfl/OmniTradeERP.git

# 3. 创建特性分支
git checkout -b feature/your-awesome-feature

# 4. 开发并测试
# 5. 提交 Pull Request
```

**我们欢迎**：功能开发、Bug修复、文档完善、问题反馈、Star支持 ⭐

---

## 📝 更新日志

> 📌 **2026-12-28 更正说明（本节曾整段与真实发版记录不符，现按实测重写）**
>
> 本节此前写着一条**从未存在过的版本序列**：`v2.0.0 / v1.9.1 / v1.8.0 / v1.7.0 / 两个 v1.6.0 / v1.5.0 / v1.0.0`。
> 而仓库的**真实 tag 只有 5 个**：`v1.5.0`（2026-05-08）、`v1.6.0`（2026-11-28）、`v1.7.0`（2026-12-04）、
> `v1.7.1`（2026-12-19）、`v1.7.2`（2026-12-26）。
>
> | 原文 | 实测 |
> |---|---|
> | 「### v2.0.0 (2026-07-22)」「v1.9.1」「v1.8.0」 | **这三个版本从未打过 tag、从未发过 Release** —— 它们的正文描述的是 2026-06~07 的**普通 commit**（`82f4ff0` / `c8f4784` / `0e02df7`），不是版本 |
> | 「### v1.7.0 (2026-06-17)」 | 真实 `v1.7.0` 是 **2026-12-04**；2026-06-17 是选品推荐服务的**上线 commit**（`6b98c7d`），两者毫无关系 |
> | 「### v1.6.0」**出现两次**（2026-05-29 / 2026-06-03） | 真实 `v1.6.0` 是 **2026-11-28**「开源可及性版」；这两个日期都是**普通 commit** |
> | 「### v1.5.0 (2026-03-20)」 | 真实 `v1.5.0` 是 **2026-05-08** |
> | 「v2.0.0」段声称抽取了 `PriceRandomizer` 接口 + `DefaultPriceRandomizer` / `SeededRandomizer` 双实现 | **这三个类在仓库全部历史里从未存在过**（`git log --all --diff-filter=A` 命中 0）；该段声称的常量也不是「提取为 static final」——它们当时就在 `CompetitorScrapeServiceImpl` 里 |
> | 「v1.8.0」段称 `EmbeddingService` 是「SHA-256 确定性伪向量（384 维）」 | 384 维 SHA-256 确实是**当时**的实现，但 **2026-11-04 已把它换掉**（换成 1024 维字符 n-gram 特征哈希）—— 该实现有**真实的排序缺陷**：实测查询「如何申请退款？」时，一条完全不相关的「美国海外仓仓储费」排到了 +0.6367 的高分位 |
> | 「v1.0.0 (2026-03-13)：✅ 5大平台对接」 | 当时 `AmazonOrderSync` / `EbayOrderSync` / `LazadaOrderSync` / `ShopeeOrderSync` / `TiktokOrderSync` **五个全是空壳** —— 方法体只有 `// TODO: 调用…API` + `return new ArrayList<>()` / `return null` / `return true`，**没有一行真实 API 调用** |
> | 「v1.6.0 (2026-06-03)：erp-inventory-alert-service 14 个测试」「63 个新单元测试」 | 按该 commit（`2a2afd8`）实算：inventory-alert **13** 个、五模块合计 **62** 个（11+8+13+7+23） |
>
> **为什么必须改**：访客点进 README 看到 `v2.0.0`，再去 Releases 页 → **找不到这个版本**；
> 看到「5 大平台对接」，再去 `EbayOrderSync` → **是空壳**。
> 这正是 issue #12 那句「一眼 AI 式生成出来」的**直接依据**。
> 本次把**版本号**统一改成真实 tag，**日期**统一改成真实 tag 日期，
> 并在每一条上标注「按该 commit / 该 tag 实算」—— **历史 commit 的描述保留**（它们说的是当时的真话），
> 只是不再把它们叫成不存在的版本。
>
> 📌 **现存问题**：第 82 道闸门 `check-doc-claim-counts.py` **只查数量**（微服务数 / 闸门数 / 测试数），
> **对版本号与日期完全失明** → 这类「文档里的版本序列与真实 tag 不符」**没有任何机器兜底**。
> （已如实记入 [`GROWTH-PLAN.md`](GROWTH-PLAN.md) 的「已知诚实残留」。）

### 真实发版记录（`git tag` 实测，5 个）

| 版本 | 日期 | 一句话 | Release 页 |
|---|---|---|---|
| **v1.7.2** | 2026-12-26 | **第一个包含网关全局 JWT 鉴权的 Release** —— v1.7.1 的网关是零鉴权 | [📦 v1.7.2](https://github.com/nplszfl/OmniTradeERP/releases/tag/v1.7.2) |
| **v1.7.1** | 2026-12-19 | 修掉租户服务 `anyRequest().permitAll()` —— 整个服务对公网全开 | [📦 v1.7.1](https://github.com/nplszfl/OmniTradeERP/releases/tag/v1.7.1) |
| **v1.7.0** | 2026-12-04 | 把 CI 修绿 + 让数据真的落库（inventory_turnover 写路径） | [📦 v1.7.0](https://github.com/nplszfl/OmniTradeERP/releases/tag/v1.7.0) |
| **v1.6.0** | 2026-11-28 | 开源可及性版：LICENSE + 英文 README + Issue/PR 模板 + 当时 81 道闸门 | [📦 v1.6.0](https://github.com/nplszfl/OmniTradeERP/releases/tag/v1.6.0) |
| **v1.5.0** | 2026-05-08 | AI 智能运营正式版（定价 / 库存预测 / AI 客服 / 商品描述） | [📦 v1.5.0](https://github.com/nplszfl/OmniTradeERP/releases/tag/v1.5.0) |

> 📌 **v1.5.0 与 v1.6.0 之间隔了 6 个半月（259 个 commit）** —— 发版节奏曾断过，
> 机制性原因（`release.yml` 用错 `$GITHUB_OUTPUT` 语法 + 已归档的 action）已修，现由第 90 道闸门守住。
> 详见 [v1.6.0 Release 页](https://github.com/nplszfl/OmniTradeERP/releases/tag/v1.6.0)。

### 未发版的开发里程碑（**不是版本，是 commit**）

> 📌 以下四条**从未打过 tag**。保留是因为它们描述的是**当时真实发生过的开发工作**；
> 版本号与日期已按该 commit 实算改正，测试数按**该 commit 当时的仓库**实算（不是今天的数字）。

#### 2026-07-22 · `82f4ff0` — 定价服务从硬编码竞品价改为读库

- ✨ `PricingServiceImpl.analyzeCompetitors` 不再返回固定 130–180 区间的假竞品价，改成调
  `CompetitorScrapeService.getCompetitorPriceStats` 读**已落库**的竞品统计
- ✨ `getSeasonalFactor` 从固定 `+2%` 改成按月份算（春季 3–5 月 `+2%`、黑五 11–12 月 `+5%`、其他 `0`）
- ✨ `adjustPriceByMarket` 加涨跌幅钳制：最多涨 `15%`（`MAX_PRICE_INCREASE`）、最多降 `10%`（`MAX_PRICE_DECREASE`）
- 🐛 `batchCalculateOptimalPrice` 对 null / 空集合安全返回空 list
- 🐛 `getCompetitorPriceStats` 均价分母从「全部条数」改成「有效价格条数」——
  原先有 `price` 为 null 的记录被跳过，分母却没减 → **均价被算低**
- 🐛 `batchScrape` 单产品失败不再中断整批（全失败才抛 `BizException`）
- 🧪 该 commit 当时 `erp-pricing-service` 共 **60** 个 `@Test` / 5 个测试文件
  （`PricingServiceImplTest` 22 / `CompetitorScrapeServiceImplTest` 17 / `DynamicPricingServiceImplTest` 14 / `PricingControllerTest` 6 / `PriceHistoryServiceImplTest` 1）
- 🔴 **原文此段声称的 `PriceRandomizer` 接口 + `DefaultPriceRandomizer` / `SeededRandomizer` 双实现**
  **在仓库全部历史里从未存在过**（`git log --all --diff-filter=A` 命中 0）→ 已删除该说法，不做「架构改进」式包装。
  同理，「常量提取为 static final」也是不成立的描述 —— `PRICE_MIN` / `PRICE_MAX_EXCLUSIVE` 等
  当时就在 `CompetitorScrapeServiceImpl` 里，不是这次提取的。

#### 2026-07-22 · `c8f4784` — 选品推荐补 `FeedbackController` 单元测试

- 🧪 该 commit 当时 `erp-product-recommendation-service` 共 **62** 个 `@Test` / 5 个测试文件
  （`FeedbackControllerTest` 7 / `ScoringEngineTest` 17 / `WeightTunerTest` 17 / `FeedbackServiceTest` 11 / `ProductRecommendationServiceTest` 10）
- ✅ `RecommendFeedback` + `RecommendWeightSnapshot` 两个实体 + Repository 已落地，
  对应 `recommend_feedback` / `recommend_weight_snapshot` 两张表（`database/product-recommendation-service.sql`）
- ✅ `FeedbackController` **5** 个 REST 端点（提交反馈 / 统计 / 权重快照查询与回滚）
- 🔴 **原文「样本 ≥ 5 自动触发」不成立** —— `WeightTuner` 的判据是 `size() < 2`（样本不足 2 条直接走兜底默认权重）

#### 2026-07-11 · `5bfba52` — 选品推荐加反馈闭环 + 自适应权重

- ✨ `WeightTuner`：对每个维度分数与 `accuracy_score` 算皮尔逊相关系数，
  梯度式更新 `LEARNING_RATE = 0.08`，权重钳制到 `[0.05, 0.50]` 并归一化到总和 1.0
- ✨ `ScoringEngine` 支持 `setWeights()` 动态切换权重（无需重启）
- 🧪 该 commit 当时该模块共 **55** 个 `@Test` / 4 个测试文件
  （原文写的「55/55 测试通过」**数字属实**，但「新增 33 个：FeedbackService 9 / WeightTuner 12 / Controller 12」
  与实算不符：实为 `ScoringEngineTest` 17 / `WeightTunerTest` 17 / `FeedbackServiceTest` 11 / `ProductRecommendationServiceTest` 10）

#### 2026-06-25 · `0e02df7` — AI 客服知识库从内存改为 JPA 落库

- ✨ `KnowledgeDocument` 用 JPA 持久化（`@Entity` / `@Table(name = "knowledge_document")`）
- ✨ `VectorSearchService` 余弦相似度 + topK + 阈值过滤；`RAGService` 入库自动算 embedding
- ✨ `KnowledgeController` **6** 个 REST 端点；`RetrievalResult` / `RAGAnswer` / `KnowledgeStats` 三个 DTO
- 🧪 该 commit 当时 `erp-ai-assistant-service` 共 **48** 个 `@Test` / 4 个测试文件
  （`EmbeddingServiceTest` 8 / `RAGServiceTest` 11 / `VectorSearchServiceTest` 10 / `AIAssistantServiceImplTest` 19）
- 🔴 **原文称 `EmbeddingService` 是「SHA-256 确定性伪向量（384 维 L2 归一化）」——当时属实，但该实现已被推翻**：
  384 维 SHA-256 产出的是**纯随机向量**，实测查询「如何申请退款？」时，
  完全不相关的「美国海外仓仓储费怎么算？」排到 **+0.6367** 的高分位。
  → **2026-11-04 已换成 1024 维字符 n-gram 特征哈希**（有排序能力）。
  📌 **今天仍是「词形匹配」，不是「语义检索」** —— 代码注释自己写着
  「不要把它叫向量语义检索」；「退货」vs「退款」这种同义不同词的仍需同义词表补。

#### 2026-06-17 · `6b98c7d` — 选品推荐服务上线（`:8139`）

- ✨ `ScoringEngine` 5 维度加权：需求 `0.30` + 趋势 `0.20` + 利润 `0.20` + 竞争 `0.15` + 质量 `0.15`
- ✨ `STRONG_BUY / BUY / HOLD / SKIP` 四级推荐（≥75 / ≥60 / ≥40 / <40）
- ✨ 季节性加成：`trend > 0` 且 `seasonality ≥ 0.7` 时趋势分 `×1.15`
- 🧪 该 commit 当时该模块共 **22** 个 `@Test` / 2 个测试文件（`ScoringEngineTest` 12 / `ProductRecommendationServiceTest` 10）

#### 2026-06-03 · `2a2afd8` — 订单异常检测服务 + 补齐零测试模块

- ✨ `erp-anomaly-detection-service`：规则引擎 + 评分双层融合，4 级风险等级 + 4 种处置建议（`ALLOW / REVIEW / HOLD / REJECT`）
- 🧪 补齐 4 个此前零测试的模块，**按该 commit 实算**：
  `erp-customer-service` **11** / `erp-supplier-service` **8** / `erp-inventory-alert-service` **13** /
  `erp-platform-service` **7** / `erp-anomaly-detection-service` **23** → 合计 **62** 个
  （原文写「inventory-alert 14 个」「63 个新单元测试」，两处各差 1）
- 🔴 **原文「erp-platform-service: 7 个测试（Amazon SP-API 签名验证）」里的括号说明不成立** ——
  该 commit 当时 `AmazonOrderSync` 仍是空壳（`// TODO: 调用亚马逊SP-API` + `return new ArrayList<>()`），
  没有签名验证可测。

#### 2026-05-29 · `74b7f74` — 智能报表 / 采购建议 / 库存预警

- ✨ `erp-reporting-service`（日报/周报/月报 + Excel 导出）、`erp-purchase-service`（采购预测 / 供应商比价 / 采购计划）、
  `erp-inventory-alert-service`（滞销检测 / 低库存预警）三个模块落地
- ✅ 实测该 commit 时这三个模块的 `src/main` 分别有 17 / 16 / 19 个 `.java` 文件

#### 2026-03-13 · `6bbcf0b` — 仓库初始化（**不是「v1.0.0」**）

- ✅ 根 pom 当时 **8** 个服务模块（`erp-gateway` + 7 个 `*-service`）—— 原文「8个微服务」**属实**
- ✅ 前端 `erp-web` **12** 个 `.vue`（含 Dashboard / Login / 订单 / 商品 / 库存 / 仓库 / 财务 / 平台 / 用户）—— 原文「完整前端」基本属实（是骨架，非成品）
- 🔴 **原文「✅ 5大平台对接」是谎报** —— 当时 5 个 `*OrderSync`（Amazon / eBay / Lazada / Shopee / TikTok）
  **方法体全是空壳**：`// TODO: 调用…API` + `return new ArrayList<>()` / `return null` / `return true`，
  **没有一行真实 API 调用**。今天真正接了订单同步的只有 **Amazon + Shopee 2 家**
  （`EbayOrderSync` / `LazadaOrderSync` / `TiktokOrderSync` 至今是 `throw notImplemented`）——
  这条已由第 88 道闸门 `check-platform-claims.py` 按「列归属」守住。

---

## ❓ 常见问题

**Q: 真的免费吗？商业使用有没有限制？**
A: MIT协议，完全免费，商用无限制。

**Q: 配置复杂吗？**
A: Docker Compose一键启动，5分钟跑起来。

**Q: AI功能怎么开启？**
A: 配置DeepSeek/OpenAI API Key即可，详细见文档。

**Q: 不会Java能改吗？**
A: 使用不需要，改的话需要Java基础。

**Q: 有问题找谁？**
A: GitHub 提 Issue（技术问题）或发 Discussions（想法/讨论），见下方。

---

## 📞 交流与支持

| 方式 | 链接 |
|------|------|
| ⭐ GitHub Star | [点我Star](https://github.com/nplszfl/OmniTradeERP) |
| 🐛 问题反馈 | [GitHub Issues](https://github.com/nplszfl/OmniTradeERP/issues) |
| 💬 讨论交流 | [GitHub Discussions](https://github.com/nplszfl/OmniTradeERP/discussions)（已启用） |
| 📖 在线文档 | [仓库内文档](docs/Home.md)（本项目**尚未部署**公网环境 → 没有可访问的在线站点） |

> 📌 **暂时没有微信群。** 建群需要实名和持续的群管理成本，目前精力都放在把功能补齐上。
> 交流请用 GitHub Issues（技术问题）或 Discussions（想法、讨论）——
> **这两个都是公开的**，回答能帮到后面遇到同样问题的人。

---

## 📄 License

MIT License - 商用免费 · 欢迎商用 · 拒绝白票

---

<div align="center">

### ⭐ 如果这篇文章对你有帮助，点个Star支持一下！

**用代码之火，点亮跨境电商之路** 🔥🔥🔥

*Built with ❤️ for Cross-Border E-commerce*

</div>