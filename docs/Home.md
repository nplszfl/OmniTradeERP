# 🏠 文档首页

> 📌 本页是**仓库内**的文档首页（`docs/` 目录）—— 打开就一定能看，**不会 404**。
> 📌 **仓库的 GitHub Wiki 开关是关的**（2026-12-22 关掉）→ 侧边栏不再显示一个点进去是空的 Wiki，
> 文档**只放这里**。
> 📌 仓库侧边栏的 **Website** 一栏指向本页（`homepage` 字段）—— 访客点进 README 之前就能看到。

## 📚 文档导航

### 入门

- [快速开始](Quick-Start.md) —— 5 分钟本地跑起来
- [安装指南](Installation.md) —— 完整安装教程（生产环境要求也在里面）

### 了解系统

- [架构设计](Architecture.md) —— 23 个服务、端口表、数据流
- [AI 功能介绍](AI-Features.md) —— AI 能力到底做到了什么程度
- [API 文档](API-Documentation.md) —— 接口说明
- [部署文档](Deployment.md) —— Docker / K8s 部署指南
- [常见问题](FAQ.md) —— 常见问题解答
- [安全策略](SECURITY.md) —— 漏洞报告流程与已知边界

### 质量闸门是怎么工作的

本仓库每个 push 都会跑 **93 道自动化质量闸门**（`scripts/check-*.py`），
每道闸门都对应一类**真实踩过的坑**，文档化了为什么存在：

- [枚举校验](ENUM-VALIDATION.md) —— 脏值静默入库的修复
- [引用悬空巡检](DANGLING-REGISTRY-REF.md) —— 代码硬编码的登记表 ID 库里不存在
- [按日历锚定的测试](CALENDAR-ANCHORED-TEST.md) —— 跨月边界 × 固定窗口（每年 29 天红的时间炸弹）

### 历史归档

[📦 归档目录](archive/) —— 2026-03 ~ 2026-06 的项目进展 / 部署 / 规划快照。
**只作历史留档，不代表当前状态**（当前状态以本页和 README 为准）。

## 🎯 项目简介

OmniTrade ERP 是一个**跨境电商智能 ERP 系统**，基于 Spring Cloud Alibaba 微服务架构：

| 维度 | 实际情况 |
|---|---|
| 🏗️ **微服务** | **23 个** service 模块 + 网关（根 `pom.xml` 实际模块数） |
| 🤖 **AI 服务** | **9 个**（智能定价 / 库存预测 / AI 客服 / 产品描述 / 报表 / 采购 / 库存预警 / 异常检测 / 选品推荐） |
| 🌍 **平台对接** | **订单同步**：Amazon、Shopee 已真实对接（带签名）；eBay / Lazada / TikTok **尚未实现**（调用会明确抛错，不假装成功） |
| 💰 **竞品价格抓取** | Amazon / eBay / Shopee / Lazada **搜索页真实抓取**（OkHttp + Jsoup） |
| 📦 **核心业务模块** | 订单 / 商品 / 库存 / 财务 / 仓库 / 供应商 / 客户 / 租户 / 采购 / 报表 |
| 🧪 **自动化闸门** | **93 道**，每次 push 都跑，红了不许合 |
| ✅ **单元测试** | **1189** 个 `@Test` |

> 📌 **为什么要把「未实现」写在首页**：一个开发者试了 5 分钟发现 eBay 同步直接抛异常，
> 会认定「这项目是空壳」→ 掉头走。而**明说「哪几个平台还没写」**，他才知道
> Amazon + Shopee 那部分是真能跑的 → 留下来的概率高得多。
> 📌 这条原则贯穿全仓：**未实现就明确报错，绝不用空集合或 `true` 假装成功**。

## 🚀 快速链接

- [GitHub 仓库](https://github.com/nplszfl/OmniTradeERP)
- [Releases](https://github.com/nplszfl/OmniTradeERP/releases)
- [Issues](https://github.com/nplszfl/OmniTradeERP/issues)（报 Bug / 提需求，有模板引导）
- [Discussions](https://github.com/nplszfl/OmniTradeERP/discussions)（提问 / 讨论）
- [📋 公开路线图（已知缺口）](https://github.com/users/nplszfl/projects/1) —— **还没做的功能摊开挂在这里**，
  每张卡片写了缺口来源 + 代码里的真实状态 + 按「业务动作能不能走完」判的验收标准。
  📌 **卡片描述的是缺口，不是修复承诺** —— 只有对应代码真的合进 `master` 才会被划掉。
- [贡献指南（中文）](../CONTRIBUTING.md) · [Contributing guide (English)](../CONTRIBUTING.en.md)

---

*最后更新：2026-12-09*
