# Security Policy

> 📌 **English + 中文** — this file is the one GitHub renders under the repository's
> **Security** tab. The full engineering write-up (fixed vulnerabilities, gates,
> and the honest list of *unfixed* residual risks) lives in
> **[docs/SECURITY.md](docs/SECURITY.md)** (Chinese).

## 🔐 Reporting a vulnerability — please do NOT open a public issue

**Preferred channel: GitHub Private Vulnerability Reporting** (enabled 2027-01-01).

| Step | What to do |
|---|---|
| 1 | Open the repository's **Security** tab → **Report a vulnerability** |
| 2 | Describe the issue: affected component, reproduction steps, impact |
| 3 | You get a private advisory thread; only the maintainer sees it until it's fixed |

📌 **The private channel is the only one that keeps an unpatched issue out of public view.**
A public issue is fine *after* a fix has shipped, or for hardening suggestions that
aren't exploitable — but not for a live vulnerability.

**What to expect**: this is a single-maintainer project. There is **no guaranteed
response SLA** — a report is read when the maintainer is next active. That is the
honest answer, not a policy with a number attached to it.

## 📋 Scope — what is already known

Before reporting, it saves both of us time to check **[docs/SECURITY.md](docs/SECURITY.md)**,
which lists the **residual risks that are documented and still unfixed**. Two examples
that are *known* and therefore not news:

- Seed data ships a demo account with a documented password, and there is no
  forced password change on first login.
- 23 of the services have no in-service authorization — the gateway blocks
  *unauthenticated* access, but **any logged-in user can still call every business
  endpoint** (no `@PreAuthorize` inside the services).

Those are tracked in the remediation table in that document rather than hidden.

## ✅ What has been fixed

Publicly documented, with reproduction commands and regression gates:

| Area | Status |
|---|---|
| Account service: unauthenticated password reset + privilege escalation | Fixed 2026-11-12 |
| Reset password accepted via URL query string (plaintext into access logs) | Fixed 2026-11-12 |
| Tenant service fully open (`anyRequest().permitAll()`) | Fixed 2026-12-06 — reported by **external security researcher Peter Wilfahrt via PR #17**, the repository's first external PR |
| Gateway had zero authentication (21 services anonymously readable/writable) | Fixed 2026-12-20 |

📌 **Credit**: reporters of real vulnerabilities are credited in `docs/SECURITY.md`
and in the release notes for the version that ships the fix.

---

## 中文摘要

**发现漏洞请不要直接开公开 issue。**

- **首选渠道：GitHub 私有漏洞报告**（2027-01-01 已开启）
  → 仓库 **Security** 标签页 → **Report a vulnerability** → 只有维护者能看到。
- 本仓库是**单人维护**，**没有承诺响应时限** —— 报告会在维护者下次活跃时被读到。
  这是实话，不是一个挂着数字的 SLA。
- **已知的未修复残余风险**（种子账号口令、23 个服务无服务内鉴权等）如实列在
  [docs/SECURITY.md](docs/SECURITY.md)，**不藏** —— 报告前先看一眼能省下双方的时间。
- 已修复的漏洞（含外部安全研究者 Peter Wilfahrt 通过 PR #17 报出的那条）见上表与
  [docs/SECURITY.md](docs/SECURITY.md)。
