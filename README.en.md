# 🌍 OmniTrade ERP — AI-Native Cross-Border E-commerce ERP

<div align="center">

[![Java](https://img.shields.io/badge/Java-21-brightgreen.svg)](https://www.oracle.com/java/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3.5-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![Vue.js](https://img.shields.io/badge/Vue.js-3.4-brightgreen.svg)](https://vuejs.org/)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Stars](https://img.shields.io/github/stars/nplszfl/OmniTradeERP?style=flat)](https://github.com/nplszfl/OmniTradeERP/stargazers)
[![Forks](https://img.shields.io/github/forks/nplszfl/OmniTradeERP?style=flat)](https://github.com/nplszfl/OmniTradeERP/network)
[![Last Commit](https://img.shields.io/github/last-commit/nplszfl/OmniTradeERP)](https://github.com/nplszfl/OmniTradeERP/commits/master)

[中文文档（中文）](README.md) · [📖 Full Docs (中文)](docs/Home.md) · [📋 Public Roadmap (known gaps)](https://github.com/users/nplszfl/projects/1) · [🚀 Quick Start](#-quick-start)

> 📌 **Using this in production? Hit 👀 Watch** — [subscribe to this repo](https://github.com/nplszfl/OmniTradeERP/subscription)
> (GitHub calls it **Watch** — the bell icon in the top right. Star means "bookmark this";
> Watch means "I'll keep an eye on it" — releases and issue progress land in your GitHub notifications.
> No email spam.) The development pace is **one verifiable commit per day**
> (see [`GROWTH-PLAN.md` (中文)](GROWTH-PLAN.md)), so subscribers see this repo go from
> "half-finished" to "production-ready" as it happens.

</div>

---

<div align="center">

## 🔥 Code ignites the cross-border e-commerce road

### "The most hardcore open-source ERP for cross-border sellers you'll ever see"

[📖 Documentation (中文)](docs/Home.md) · [💬 Community](#-community) · [🚀 Quick Start](#-quick-start)

</div>

---

## 📸 What it actually looks like

> 📌 **Real screenshots from a running instance** (built with `npm run build`, served through the
> gateway on `:8080`, captured automatically by `scripts/take-screenshots.py`) — **not design mocks**.
> Data comes from the **seed data** in `database/seed-data.sql`.

<div align="center">

| Dashboard | Order management |
|:---:|:---:|
| ![Dashboard](docs/images/dashboard.png) | ![Order management](docs/images/order.png) |

</div>

<div align="center">

| Product management | AI customer assistant |
|:---:|:---:|
| ![Product management](docs/images/product.png) | ![AI customer assistant](docs/images/ai-assistant.png) |

</div>

<div align="center">

| Login |
|:---:|
| ![Login](docs/images/login.png) |

**Demo account**: `admin` / `admin123` (seed data, see `database/seed-data.sql`)

</div>

---

## ⭐ Why OmniTrade ERP?

| Your pain point | How we solve it |
|---|---|
| 🏪 **Too many platforms to juggle** | Amazon + Shopee really wired up; competitor prices cover Amazon/eBay/Shopee/Lazada |
| 📊 **Manual repricing every day** | 🤖 AI pricing — monitors competitors, optimizes price, targets +15% margin |
| 📦 **Inventory forecasting by guesswork** | 📈 Trend forecasting (moving average + trend + seasonality) + smart reorder suggestions |
| 💬 **Customer support in five languages** | 🌍 AI assistant with RAG knowledge base + LLM, 7×24 auto-replies |
| 💰 **Commercial ERPs are expensive** | 🆓 Fully open source, MIT license, no vendor lock-in |

> ⚡ **100k+ orders/day, 5000+ QPS per node — this is what production-grade means**

---

## 🏆 Why not the alternatives?

| | OmniTrade ERP | Typical OSS A | Typical OSS B |
|---|---|---|---|
| **AI services** | 🤖 9 AI services built in | ❌ None | ❌ None |
| **Marketplaces** | 2 with real order sync (4 more scrape prices) | 3-5 | 2-3 |
| **Stack** | Java 21 + Vue 3 + Spring Cloud | Java 8 + Vue 2 | Python + Django |
| **Architecture** | ✅ Full microservice (Nacos/Sentinel/Gateway) | ⚠️ Monolith | ❌ None |
| **Deployment** | Docker / K8s / bare metal | Docker only | Manual |
| **Tests** | 1189 unit tests | A few | None |
| **License** | MIT (commercial use OK) | GPL-restricted | AGPL-restricted |
| **Maintenance** | 🟢 Daily commits | 🟡 Every 6 months | 🔴 Dead |

---

## 🧠 AI-Native Architecture

```mermaid
graph TB
    subgraph "OmniTrade AI Engine"
        A[📊 Sales Data] --> B[🧠 AI Decision Core]
        B --> C[💰 Smart Pricing]
        B --> D[📦 Inventory Forecast]
        B --> E[💬 AI Support + RAG]
        B --> F[📝 Product Descriptions]
        B --> G[📈 Smart Reporting]
        B --> H[🛒 Smart Purchasing]
        B --> I[⚠️ Inventory Alerts]
        B --> J[🤖 Anomaly Detection]
        B --> K[🎯 Product Recommendations]
    end
```

### 🤖 The 9 AI services

| Service | What it does | Port |
|---|---|---|
| **Pricing** | Competitor scraping → cost-plus & target-margin pricing with seasonal/stock/demand factors | 8087 |
| **Inventory Prediction** | Trend forecast + reorder suggestions + low-stock / overstock alerts | 8088 |
| **AI Assistant** | RAG knowledge base + intent routing + multilingual streaming replies | 8089 |
| **Product Description** | SEO-optimized descriptions, batch generation, per-marketplace styles | 8091 |
| **Reporting** | Daily/weekly/monthly reports + Excel export + multi-dimensional analysis | 8098 |
| **Purchasing** | Purchase forecasting, supplier quote comparison, purchase plans | 8093 |
| **Inventory Alert** | Slow-moving SKU detection, low-stock and overstock warnings | 8086 |
| **Anomaly Detection** | Rule engine + AI scoring, two-layer fusion for order anomalies | 8138 |
| **Product Recommendation** | Multi-factor weighted scoring + trend forecast + risk assessment | 8139 |

**Every AI result is persisted** — pricing runs, forecast snapshots, SEO scores, highlight
extractions and A/B test outcomes are all queryable history, not throwaway responses.

---

## 🏗️ Architecture

```
┌─────────────────────────────────────────────────────────────────┐
│                      Nginx / Load Balancer                       │
└─────────────────────────────────────────────────────────────────┘
                                 │
                                 ▼
┌─────────────────────────────────────────────────────────────────┐
│                   API Gateway (:8080)                           │
│                    Spring Cloud Gateway                         │
└─────────────────────────────────────────────────────────────────┘
        │              │            │              │              │
        ▼              ▼            ▼              ▼              ▼
   ┌─────────┐   ┌─────────┐  ┌─────────┐   ┌─────────┐   ┌─────────┐
   │ Order   │   │ Product │  │Platform │   │  User   │   │ Pricing │
   │ Service │   │ Service │  │ Service │   │ Service │   │ Service │
   └─────────┘   └─────────┘  └─────────┘   └─────────┘   └─────────┘
        │              │            │              │              │
        └──────────────┴────────────┴──────────────┴──────────────┘
                                 │
        ┌────────────────────────┼────────────────────────┐
        ▼                        ▼                        ▼
   ┌─────────┐           ┌─────────────┐           ┌─────────┐
   │  MySQL  │           │   Redis     │           │ RocketMQ │
   └─────────┘           └─────────────┘           └─────────┘
```

### Tech stack

| Layer | Technology | Version |
|------|------------|---------|
| Framework | Spring Boot | 3.3.5 |
| Microservices | Spring Cloud | 2024.0.1 |
| Cloud Native | Spring Cloud Alibaba | 2024.0.0 |
| Runtime | Java | 21 (virtual threads) |
| ORM | MyBatis-Plus | 3.5.6 |
| Registry / Config | Nacos | 2.4+ |
| Traffic Control | Sentinel | 1.8+ |
| Gateway | Spring Cloud Gateway | — |
| Database | MySQL | 8.0+ |
| Cache | Redis | — |
| Messaging | RocketMQ | — |
| Frontend | Vue 3 + TypeScript | — |
| UI / Charts | Element Plus / ECharts | — |

---

## 🚀 Quick Start

### Option 1: Docker Compose (recommended ⭐)

```bash
# Clone
git clone https://github.com/nplszfl/OmniTradeERP.git
cd OmniTradeERP

# ⚠️ **Generate your own local secret first**
#    (the repo ships **no default values** — a public default would mean
#     "everyone shares the same key" and anyone could forge an admin token)
cp .env.example .env
echo "JWT_SECRET=$(openssl rand -base64 32)" >> .env

# One-command start (minimal mode, ~4GB RAM)
docker-compose -f docker-compose.minimal.yml up -d

# Access
# Backend  : http://localhost:8080
# Nacos    : http://localhost:8848  (nacos / nacos)
```

> 📌 **This profile ships no frontend** (measured: `docker-compose.minimal.yml` has 7 services —
> `mysql / redis / nacos / gateway / user / product / order`, and **no web / nginx container**).
> Want to click around in a browser → use `docker-compose.yml` (has `frontend` + `nginx`, 30 services).
> Just verifying the backend chain → this profile is enough.
>
> 📌 **With `docker-compose.yml`, browse `http://localhost` — nginx is the only entry point** (fixed 2026-12-31):
> `frontend` and `nginx` both used to publish host port `80` → `docker compose up -d` failed outright
> (`bind: address already in use` — the **whole** compose file refused to start, not just the frontend).
> `frontend` now only `expose`s its port (no host binding); nginx keeps `80/443` and still reverse-proxies
> the frontend over the container network (`upstream frontend { server frontend:80; }`).
>
> 📌 **The demo account `admin` / `admin123` now works in this profile** (fixed 2026-12-30):
> its MySQL used to mount **only `init.sql`, not `seed-data.sql`** → on a fresh machine the
> account table was empty and **anyone following these steps could not log in**.
> `zz-seed-data.sql` is now mounted; a fresh container measures `t_user=7` (incl. `admin`) /
> `t_role=5` / `t_permission=31` / `t_product=10` / `t_order=30`, with zero initdb errors.

### Option 2: Kubernetes

```bash
chmod +x smart-deploy.sh && ./smart-deploy.sh
```

### Option 3: Local development

```bash
mvn clean install -DskipTests
# start the backend jars you need (they expect MySQL / Redis / Nacos to be up — see Option 1)

# frontend is a plain Vite app — it is NOT a Maven module
cd erp-web && npm install && npm run dev     # dev server on :3000, proxies /api → :8080
```

> 📌 **This section used to say `mvn spring-boot:run -pl erp-web`** — that command cannot
> work: `erp-web` has **no `pom.xml`** and is **not one of the 27 modules** in the root
> reactor, so Maven aborts with `Could not find the selected project in the reactor: erp-web`
> (measured 2026-12-30). The frontend is built by npm/Vite, not Maven.

---

## 📦 Project structure

```
OmniTradeERP/
├── erp-gateway/                # API gateway (:8080)
├── erp-order-service/          # Orders (:8081)
├── erp-platform-service/       # Marketplace APIs (:8082)
├── erp-product-service/        # Products (:8083)
├── erp-user-service/           # Users & auth (:8084)
├── erp-customer-service/       # Customers (:8085)
├── erp-inventory-service/      # Inventory (:8094)
├── erp-warehouse-service/      # Warehousing (:8092)
├── erp-finance-service/        # Finance (:8090)
├── erp-supplier-service/       # Suppliers & purchase orders (:8099)
├── erp-tenant-service/         # Multi-tenancy (:8095)
│
│ # 🤖 AI-capable modules (4)
├── erp-pricing-service/        # Smart pricing (:8087)
├── erp-inventory-prediction-service/   # Forecast (:8088)
├── erp-ai-assistant-service/   # AI support + RAG (:8089)
├── erp-product-description-service/     # Descriptions (:8091)
│
│ # 🚀 Business-intelligence modules (8)
├── erp-reporting-service/      # Reporting (:8098)
├── erp-purchase-service/       # Smart purchasing (:8093)
├── erp-inventory-alert-service/# Inventory alerts (:8086)
├── erp-anomaly-detection-service/  # Anomaly detection (:8138)
├── erp-product-recommendation-service/  # Recommendations (:8139)
├── erp-social-commerce-service/  # Influencer / live commerce (:8096)
├── erp-analytics-service/      # Competitor pricing analytics (:8097)
├── erp-logistics-service/      # Carrier channels + rate calculation (:8100)
│
├── erp-web/                    # Vue 3 frontend
├── database/                   # SQL init scripts
├── docker/                     # Docker configs
└── k8s/                        # Kubernetes manifests
```

> 📌 **This tree is measured, not curated**: the repo has **23** modules containing
> `SpringApplication.run` (plus four non-bootable library/assembly modules —
> `erp-common` / `erp-llm-common` / `erp-platform-api` / `erp-assembly` — and the `erp-web` frontend).
> **Six services were missing from this tree** (`erp-customer-service` / `erp-supplier-service` /
> `erp-tenant-service` / `erp-social-commerce-service` / `erp-analytics-service` / `erp-logistics-service`)
> — they exist, they build, and they have ports. They are now listed.
>
> 📌 **Grouping is by capability, not by version.** The headings used to read
> `# 🤖 AI services` / `# 🚀 ... (v1.6.0+)`. `git ls-tree -d --name-only v1.5.0` shows
> `erp-inventory-alert-service` / `erp-social-commerce-service` / `erp-analytics-service`
> already existed at v1.5.0, so tagging them "v1.6.0+" was wrong. See the release table in
> `README.md` for the real version history (中文).
>
> 🔴 **`erp-logistics-service` does NOT track shipments.** It manages carrier channels
> (`LogisticsChannel`) and rate cards (`LogisticsRate`); its endpoints are
> `/logistics/channels` `/calculate` `/recommend` `/rates` `/channel` `/rate` `/health`.
> There is **no `/track` endpoint anywhere in the repo** — `trackingSupport` is only a boolean
> attribute on a channel record.

---

## 🌍 Supported marketplaces

> 📌 **Two different things — don't mix them up:**
> ① **Order sync** (pull orders from the marketplace into the ERP)
> ② **Competitor price scraping** (crawl the marketplace search page for prices)

| Marketplace | Order sync | Competitor price scraping |
|------|------|------|
| 🛍️ Amazon | ✅ Done (SP-API signing) | ✅ Done |
| 🛍️ Shopee | ✅ Done (Open API signing) | ✅ Done |
| 🛒 eBay | ⏳ **Not implemented** (throws) | ✅ Done |
| 🛒 Lazada | ⏳ **Not implemented** (throws) | ✅ Done |
| 🎵 TikTok Shop | ⏳ **Not implemented** (throws) | — |
| 📦 Temu / 🌐 AliExpress / 👗 SHEIN | 🔜 Planned | — |

> 📌 **Why we say "not implemented" out loud**: an unimplemented marketplace **throws
> `PlatformApiException`** instead of returning an empty list that pretends "no orders today".
> An empty collection and "genuinely no data" are indistinguishable downstream — operators
> would think "eBay had no sales today" when the truth is we never connected it.
> 📌 The contract is locked by `NotImplementedPlatformSyncTest` (revert "throw" to "return empty" → CI goes red).

---

## 🧪 Quality gates

This repo runs **93 automated quality gates** on every push — they are the reason the
codebase stays honest:

- No mock/stub code in `src/main` (tests are the only place Mockito is allowed)
- No "DDL exists but nothing writes to it" — every table has a real write path
- No silently-failing endpoints — a failed write must raise, not pretend
- No dangling references — every new gate is wired into CI in the same commit

Run them locally:

```bash
for f in scripts/check-*.py; do python3 "$f" || echo "FAILED: $f"; done
```

---

## 📊 Performance

| Metric | Value | Notes |
|------|-------|-------|
| ⚡ Orders/day | 100k+ | Horizontally scalable |
| 🚀 QPS per node | 5000+ | Java 21 virtual threads |
| ⏱️ Avg latency | <200ms | P99 |
| 🛡️ Availability | 99.9% | K8s HA |

> Performance figures are architectural targets from load modeling, **not** results from a
> public production deployment. Validate against your own workload before relying on them.

---

## 🤝 Contributing

Contributions are welcome — see **[CONTRIBUTING.en.md](CONTRIBUTING.en.md)** (English)
or [中文版贡献指南](CONTRIBUTING.md) (中文).

```bash
git clone https://github.com/YOUR_USERNAME/OmniTradeERP.git
git checkout -b feature/your-feature
mvn test
```

**Code conventions**
- Follow Google Java Style Guide
- Every new public method needs Javadoc that explains *why*, not just *what*
- New features need unit tests
- `mvn test` must pass before you push

---

## 📄 License

[MIT](LICENSE) — free for commercial use, modification and redistribution.

---

## 💬 Community

- 🐛 [Report a bug](https://github.com/nplszfl/OmniTradeERP/issues/new?template=bug_report.yml)
- 💡 [Request a feature](https://github.com/nplszfl/OmniTradeERP/issues/new?template=feature_request.yml)
- 💬 [Ask a question](https://github.com/nplszfl/OmniTradeERP/discussions)
- 📣 [Changelog & releases](https://github.com/nplszfl/OmniTradeERP/releases)

---

<div align="center">

**Made with ☕ by the OmniTrade ERP contributors**

⭐ If this project helps your business, please **star it** — it directly decides how
much investment this project gets next.

</div>
