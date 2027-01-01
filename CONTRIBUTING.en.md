# 🤝 Contributing to OmniTrade ERP

> 📌 **中文版**：[CONTRIBUTING.md](CONTRIBUTING.md) · 本页是英文版，内容与中文版一致 —— 如果发现两边对不上，**提个 PR 指出来**，那本身就是贡献。

Thanks for looking at this project. Contributions of **every** kind are welcome — code,
docs, bug reports, and "this is confusing" feedback all count.

This page is written to be **honest about what this repo is and isn't**, so you don't
waste a weekend on something that isn't there. The short version:

- ✅ **Solid**: a 23-microservice Spring Cloud Alibaba backend, 1189 unit tests,
  93 automated quality gates that run on every push, a Vue 3 frontend, and SQL DDL
  for 21 database schemas.
- ⚠️ **Not yet**: receivables/payables & bad-debt write-off, standalone purchase/sales
  **return workflows**, POS/barcode scanning, and marketplace order sync for
  eBay / Lazada / TikTok. See [Known gaps](#-known-gaps-not-yet-implemented) below.

---

## 🚀 The short version (if you just want to send a PR)

```bash
# 1. Fork this repo on GitHub, then clone YOUR fork
git clone git@github.com:YOUR_USERNAME/OmniTradeERP.git
cd OmniTradeERP
git remote add upstream git@github.com:nplszfl/OmniTradeERP.git

# 2. Make your change on a branch
git checkout -b feature/your-change

# 3. Build + test (note the -am, see the gotcha below!)
mvn -pl erp-your-module -am test

# 4. Run the quality gates
for f in scripts/check-*.py; do python3 "$f" || echo "FAILED: $f"; done

# 5. Commit + push + open a PR
git add -A
git commit -m "feat(your-module): what was broken and why"
git push origin feature/your-change
```

Then open a PR against `master`. The PR template will walk you through the rest.

---

## 🛠️ Development environment

| Tool | Version | Notes |
|---|---|---|
| JDK | **21** | The root `pom.xml` sets `<java.version>21</java.version>`; CI uses JDK 21 |
| Maven | **3.9+** | CI caches Maven dependencies |
| Node.js | **18** | For the Vue 3 frontend in `erp-web/`; CI uses Node 18 |
| Docker + Docker Compose | any recent | Needed to bring up MySQL / Redis / Nacos |

---

## ▶️ Running it locally

```bash
git clone git@github.com:YOUR_USERNAME/OmniTradeERP.git
cd OmniTradeERP

# ⚠️ Generate your own local secret FIRST.
#    The repo ships **no default values** on purpose — a public default would mean
#    "everyone shares the same key", and anyone could forge an admin token.
cp .env.example .env
echo "JWT_SECRET=$(openssl rand -base64 32)" >> .env

# Minimal mode (the lightest bring-up that actually works)
docker compose -f docker-compose.minimal.yml up -d
```

| Access | Where |
|---|---|
| Frontend | http://localhost |
| API gateway | http://localhost:8080 |
| Nacos console | http://localhost:8848 (`nacos` / `nacos`) |

**Demo account**: `admin` / `admin123` (from the seed data in `database/seed-data.sql`).
> ⚠️ These seed credentials are a **known, documented risk**, not an accident —
> see the [安全策略（中文）](docs/SECURITY.md) doc. Don't deploy them anywhere real.

---

## 📐 The 8-step recipe for adding a feature

This repo is a **microservice** codebase — 23 service modules in the root `pom.xml`.
The house style for adding a capability is consistent, and following it saves you a
lot of time:

```
1. DDL        → add your table to database/<module>-service.sql
2. Entity     → mirror the DDL exactly (column names, types, nullability, defaults)
3. Mapper     → a MyBatis-Plus BaseMapper
4. Service    → a REAL write path (not an in-memory list!)
5. Controller → follow the response wrapper the other controllers in that module use
6. Test       → Mockito is allowed HERE (src/test) and nowhere else
7. Gate       → if you added/changed an endpoint, regenerate the dead-endpoint doc:
                 python3 scripts/check-dead-endpoints.py --markdown
8. Commit    → ONE atomic commit (code + gate + CI wiring + docs), then push
```

### ⚠️ The `-am` gotcha (this one bites everyone)

```bash
mvn -pl erp-your-module test          # ❌ FAILS: "package ... does not exist"
mvn -pl erp-your-module -am test      # ✅ works
```

Without `-am`, Maven can't resolve the new classes in `erp-common` → the build fails
with a confusing "package does not exist" error. Always use `-am` for a single module.

---

## 📏 Hard rules (these are enforced by gates, not by review comments)

| # | Rule | Why |
|---|---|---|
| 1 | **No mock / stub / hardcoded fake data in `src/main`** | A production endpoint that returns canned data is worse than one that errors — the caller can't tell the difference. `src/test` is the **only** place Mockito is allowed. |
| 2 | **Unimplemented must throw, not pretend** | An unimplemented marketplace throws `PlatformApiException` instead of returning an empty list. An empty collection and "genuinely no data" are indistinguishable downstream. |
| 3 | **A failed write must raise** | Never swallow an exception and return 200. |
| 4 | **Never put a placeholder domain in user-visible docs** | The repo once advertised `erp.demo.com` — a domain we don't even own. It's now a gate. |
| 5 | **Numbers in docs must be true** | If you can't compute a number, write "not measured" — don't guess. |
| 6 | **Every new gate must be wired into CI in the same commit** | A gate that doesn't run doesn't exist. `scripts/check-gates-wired.py` enforces this. |

### Quick self-check before you push

```bash
mvn -q -DskipTests compile
mvn -pl erp-your-module -am test
for f in scripts/check-*.py; do python3 "$f" >/dev/null 2>&1 || echo "RED: $f"; done
python3 scripts/check-gates-wired.py
grep -rn "mock-\|TODO M?\|FIXME" --include="*.java" */src/main | head
```

---

## 🧪 The quality gates

This repo runs **93 automated quality gates** on every push. Each one exists because a
real bug of that shape already happened here — the docstring of each script explains
which one.

```bash
for f in scripts/check-*.py; do python3 "$f" || echo "FAILED: $f"; done
```

A few you are most likely to trip while contributing:

| Gate | What it forbids |
|---|---|
| `check-doc-links.py` | Dead links / placeholder domains in user-visible docs |
| `check-doc-claim-counts.py` | README claiming a microservices / gates / test count that doesn't match reality |
| `check-ddl-write-path.py` | A table that exists in DDL but that **no code ever writes to** |
| `check-platform-claims.py` | Claiming a marketplace is "done" when the adapter throws `notImplemented(...)` |
| `check-doc-lang-parity.py` | Silently sending English readers to a Chinese-only document |
| `check-gates-wired.py` | A gate script that isn't referenced by any workflow |

**If you add a gate**, put it in `scripts/check-<name>.py`, wire it into
`.github/workflows/ci-cd.yml` (and `code-quality.yml`), and never reuse an existing
gate number — check `git log` for the highest number in use first.

---

## 📝 Commit and PR conventions

- **Commit messages** follow Conventional Commits, and say **what was broken and why** —
  not just a file list. Example from this repo's history:
  `fix(security): 合并外部 PR #17 —— 租户服务「整个服务全开」的鉴权缺陷`
- **Reference issues** with `(#12)` in the message, or `Fixes #12` in the PR body.
- **Keep it atomic** — one logical change per PR. A refactor PR that also renames
  files, adds a module and fixes a bug is unreviewable.
- The PR template has a pre-flight checklist; please fill it in honestly.

---

## 🐛 Reporting a bug

Use the issue templates — they're in English and they ask for the right details:

- [Report a bug](https://github.com/nplszfl/OmniTradeERP/issues/new?template=bug_report.yml)
- [Request a feature](https://github.com/nplszfl/OmniTradeERP/issues/new?template=feature_request.yml)
- [Ask a question](https://github.com/nplszfl/OmniTradeERP/issues/new?template=question.yml)

**Please include**: your JDK / Maven / MySQL / Node versions, the exact command you
ran, the full stack trace, and what you expected to happen instead. A reproduction
that someone else can run is worth ten paragraphs of description.

---

## 🔐 Reporting a security vulnerability

**Do not open a public issue.**

- ✅ **Preferred: GitHub Private Vulnerability Reporting** — repository **Security** tab →
  **Report a vulnerability** (enabled 2027-01-01; only the maintainer sees it, so an
  unpatched issue never becomes public).
- 📖 Process and credit policy: [安全策略 · 报告流程（中文）](docs/SECURITY.md), section 七.
  A short **bilingual** version is at the repository root: [SECURITY.md (English + 中文)](SECURITY.md).
- ⚠️ The **known, unfixed residual risks** are listed honestly in section 六 of that
  document — worth reading before you report, it saves both of us time.

> 📌 This section used to say "follow the disclosure process in `docs/SECURITY.md`",
> but that document **had no reporting process at all** (verified 2027-01-01) — the
> pointer led nowhere, which is why a security researcher had to open a public issue
> just to ask for a channel (issue #20). Fixed in both directions.

---

## 💬 Asking questions

- [GitHub Discussions](https://github.com/nplszfl/OmniTradeERP/discussions) — enabled,
  with the default categories (Announcements / General / Ideas / Polls / Q&A / Show and tell).
- [GitHub Issues](https://github.com/nplszfl/OmniTradeERP/issues) — for reproducible bugs.

> 📌 There is **no WeChat group**. Building one requires real-name verification and
> ongoing moderation; the time goes into the code instead. Both channels above are
> **public**, so the next person with your question can find the answer.

---

## 🌍 Marketplace support — the honest version

Two different capabilities, and they are **not** the same thing:

| Marketplace | Order sync | Competitor price scraping |
|---|---|---|
| Amazon | ✅ Real (SP-API signing) | ✅ Real |
| Shopee | ✅ Real (Open API signing) | ✅ Real |
| eBay | ⏳ Not implemented (throws) | ✅ Real |
| Lazada | ⏳ Not implemented (throws) | ✅ Real |
| TikTok Shop | ⏳ Not implemented (throws) | — |

`PlatformType` also enumerates Temu / AliExpress / SHEIN / Shopify / WooCommerce, but
those have **no adapter at all** yet. We say "not implemented" out loud on purpose:
a silent empty result would be read as "there were no orders today".

---

## ⚠️ Known gaps (not yet implemented)

Being upfront about this saves everyone time:

| Gap | State |
|---|---|
| Receivables / payables, current-account reconciliation, payment documents, bad-debt write-off | 🔴 Missing — `FinanceType` only has `INCOME` / `EXPENSE` / `REFUND`. This is a **business-model** gap, not a missing-endpoint gap. |
| Standalone purchase-return / sales-return workflows | 🔴 Missing — only `InboundType.RETURN` / `OutboundType.RETURN` enum values exist, no return documents |
| POS / barcode-scanner / phone scanning | 🔴 Missing |
| Marketplace order sync for eBay / Lazada / TikTok | ⏳ Adapter classes exist but throw `notImplemented(...)` |
| Logistics shipment tracking | ⏳ Channels and rates only — no tracking nodes, no waybill, no delivery status |
| Authentication on most services | ⚠️ Only `erp-user-service` and `erp-tenant-service` are hardened so far; the gateway does not authenticate. See [安全策略（中文）](docs/SECURITY.md). |
| Public demo deployment | ⏳ There is **no** public deployment — the README deliberately doesn't link a site that doesn't exist. |

The public work plan (in Chinese) lives in [增长计划（中文）](GROWTH-PLAN.md) and is
updated daily — you can watch what gets built next.

---

## 📚 Where things are

| Path | What's in it |
|---|---|
| `erp-*/` | The 23 service modules + the gateway (`erp-gateway`) |
| `erp-web/` | The Vue 3 + TypeScript frontend |
| `erp-common/`, `erp-platform-api/`, `erp-llm-common/`, `erp-assembly/` | Shared code (not services) |
| `database/` | Per-service DDL + seed SQL, one script per database |
| `docs/` | Documentation — start at [完整文档（中文）](docs/Home.md), architecture in [架构设计（中文）](docs/Architecture.md) |
| `scripts/check-*.py` | The 93 quality gates |
| `k8s/`, `docker/`, `docker-compose*.yml` | Deployment manifests |

The per-service port table lives in `docs/Architecture.md`.

---

## 📄 License

[MIT](LICENSE) — free for commercial use, modification and redistribution.

---

<div align="center">

**Made with ☕ by the OmniTrade ERP contributors**

⭐ If this project helps you, **star it** — it directly decides how much investment
this project gets next. And if you're actually using it, hit **👀 Watch** so you see
the releases.

</div>
