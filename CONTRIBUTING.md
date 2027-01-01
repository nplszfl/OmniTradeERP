# 🤝 Contributing to OmniTrade ERP

> 📌 **English version**: [CONTRIBUTING.en.md](CONTRIBUTING.en.md) —— 英文版写得**更全**
> （含「加功能的 8 步套路」「`-am` 那个坑」「已知缺口清单」），英文读者请直接看那一份。

感谢您对 OmniTrade ERP 的关注！我们欢迎所有形式的贡献。

## 🚀 如何开始

1. Fork 本仓库
2. Clone 您的 fork: `git clone https://github.com/YOUR_USERNAME/OmniTradeERP.git`
3. 创建特性分支: `git checkout -b feature/your-feature-name`

## 🛠️ 开发环境要求

- JDK 21+
- Node.js 18+
- Maven 3.9+
- Docker & Docker Compose

## ✅ 代码规范

- 遵循 Google Java Style Guide
- 新增方法必须添加 Javadoc
- 新增功能需附带单元测试
- 提交前运行 `mvn test`

## 📝 提交流程

1. Fork 仓库
2. 创建特性分支
3. 提交代码（遵循 commit 规范）
4. 发起 Pull Request
5. 等待 Code Review

## 🐛 Bug 报告

请提交 Issue，包含：清晰的标题、重现步骤、环境信息。

## 💬 交流

有问题？去 [GitHub Discussions](https://github.com/nplszfl/OmniTradeERP/discussions) 提问（**已启用**）

> 📌 本仓库**已开启 Discussions**（`has_discussions=true`）→ `/discussions` 链接**能直接打开**，
> 有 6 个默认分类（Announcements / General / Ideas / Polls / Q&A / Show and tell）。
> 仓库里**没有微信群** —— 建群要实名认证 + 持续有人管，而我目前想把精力全放在把功能补齐上。
> 📌 **状态由第 87 道闸门 `check-repo-feature-claims.py` 守着**
> （真相来源：`docs/.repo-features`，由 `scripts/sync-repo-features.py` 实拉 GitHub API 刷新）
> → 仓库级功能开关变了而文档没跟上 → **直接报红**。

## 🔐 安全问题

发现漏洞？请**不要**直接开公开 issue。

- ✅ **首选：GitHub 私有漏洞报告** —— 仓库 **Security** 标签页 → **Report a vulnerability**
  （2027-01-01 已开启；只有维护者能看到，未修复的漏洞不会出现在公开页面）
- 📖 流程与署名规则见 [docs/SECURITY.md](docs/SECURITY.md) **第七节「如何报告漏洞」**；
  对外那份双语简版在根目录 [SECURITY.md](SECURITY.md)。
- ⚠️ **已知且未修复的残余风险**如实列在 [docs/SECURITY.md](docs/SECURITY.md) 第六节 —— 报告前先看一眼。

## 🛠️ 拉取代码

```bash
git clone git@github.com:YOUR_USERNAME/OmniTradeERP.git
cd OmniTradeERP
git remote add upstream git@github.com:nplszfl/OmniTradeERP.git
```
