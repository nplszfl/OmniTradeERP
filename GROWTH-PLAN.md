# 🚀 OmniTrade ERP — 开源增长计划

> **目标**：把 GitHub Star 从 **141 → 500**，Fork 从 30 → 100，
> 并让项目从「被围观」变成「被真正用起来」。
>
> **制定日期**：2026-11-28 · **负责人**：黄辉翔（nplszfl）· **执行方式**：每日定时任务

---

## 📊 现状体检（2026-12-17 实测数据，不是感觉）

| 指标 | 当前值 | 判定 |
|------|--------|------|
| Star | **154** | 近 7 个月线性增长，月均 +20；⚠️ 但 11-28 至今**只动了 +13**（141 → 154） |
| Fork | 33 | 转化率 21%，偏低 |
| Watch | **0** | 🔴 几乎无人深度关注（**北极星指标**）—— README 首屏已有 Watch 入口（Day 10），但**入口 ≠ 订阅** |
| 关注者 | 3 | 🔴 个人品牌未建立 |
| Open Issues | **13** | 🟡 已从 15 降下来（关掉 2 个空 issue），**13 条全部有维护者回复** |
| 外部 PR | **1（已合并）** | ✅ PR #17（安全鉴权）**已真正合并**（`fcccf84`）—— 2026-12-08 实测 |
| Release | **3** | ✅ v1.7.0（2026-12-04，**Day 12 已按真实 commit 重写正文**）、v1.6.0、v1.5.0 —— ⚠️ 自 v1.7.0 起已积压 **8** 个 commit 未发版 |
| Discussions | ✅ 已开启 | 6 个默认分类 + **3 条**讨论帖（#16 / #18 / #19）—— Day 3 已完成 |
| License 文件 | ✅ MIT | Day 1 已完成 |
| 英文 README | ✅ `README.en.md` | Day 1 已完成 |
| 截图 / GIF | **5 张** | ✅ **Day 9 完成**（`docs/images/*.png`）—— **真实运行截图**，非设计稿 |
| Issue / PR 模板 | ✅ 3+1 | Day 1 已完成 |
| 根目录散乱 md | **0 个** | ✅ **Day 10 完成**（13 个全部移入 `docs/archive/`，根目录只留 README/CONTRIBUTING/GROWTH-PLAN/LICENSE） |
| docker-compose 文件 | 9 个 | 🟡 不知道该用哪个（README 指向 `docker-compose.minimal.yml`） |
| 自动化质量闸门 | **89** | ✅ 每次 push 都跑，红了不许合（2026-12-17 新增第 90 道 `check-release-notes-honesty.py`；磁盘上实际 `scripts/check-*.py` **89 个** —— 编号 86 已移出仓库待修，所以「编号」比「文件数」多 1） |
| 单元测试 | **1157** | ✅ |

### 增长曲线

| 月份 | 新增 Star | 累计 |
|------|-----------|------|
| 2026-05 | 6 | 6 |
| 2026-06 | 17 | 23 |
| 2026-07 | 22 | 45 |
| 2026-08 | 22 | 67 |
| 2026-09 | 16 | 83 |
| 2026-10 | 23 | 106 |
| 2026-11 | 35 | 141 |

### 🔴 核心诊断：**141 个 Star 里，大部分是「围观」而不是「使用」**

三个可量化的信号：

1. **Watch = 0** —— 没有任何人订阅了仓库更新。
   Watch 是 GitHub 上「我会持续关注这个项目」的唯一指标，为 0 说明
   **访客点进来看了一眼就走，没有形成持续关系**。
2. **Fork = 30，但没���一个 PR** —— Fork 通常意味着「我要拿它改」，
   但 0 个 PR 说明那 30 个 fork **躺在别人的账号里吃灰**。
3. **15 个 issue 全部 open**，其中包含明确的负面评价：
   - #12「测试完毕，这个只是个 demo 框架，离真正的 1.0 遥远的很」
   - #4「怎么前端代码少了好多，表数据也少好多，模块菜单都没有？」
   - #15「老哥，你的连接打不开了」
   - #3「sql 初始化脚本错误」

   一个新访客点进 Issues 看到这些，**掉头就走** —— 这是当前最大的漏斗流失点。

### 结论：现在**不应该**去拉新流量

现在去发帖、去发推、去群发推广，只会把更多人送到这个漏斗里，然后流失。
**先把漏斗底部堵上**，再去开源源。

---

## 🎯 大计划：三个阶段

### 阶段一：把「 embarrassing 的缺口」补上（Day 1–7）

> 目标：让一个陌生人进来后，**不流失**。这一阶段不追求新 Star，
> 追求的是「现有的 141 个人里，负面印象被消除」。

| # | 任务 | 为什么 | 状态 |
|---|------|--------|------|
| 1.1 | **补 LICENSE（MIT）** | README 声称 MIT 但文件不存在 → GitHub 侧边栏显示「无协议」→ 开发者第一眼判定「不敢用」 | ✅ Day 1 完成 |
| 1.2 | **英文 README** | 跨境 ERP 的目标用户是全球卖家。没有英文版 = 主动放弃 90% 的 star 池 | ✅ Day 1 完成 |
| 1.3 | **Issue / PR 模板** | 新贡献者不知道该写什么 → 直接不写 → 永远没有 PR | ✅ Day 1 完成 |
| 1.4 | **README 加徽章 + 语言切换 + 社区入口** | 徽章是「成熟度信号」，语言切换是「国际化的第一个动作」 | ✅ 徽章/语言切换已有；社区入口已改指向 Discussions |
| 1.5 | **根目录收敛** | 20+ 个散乱 md + 20+ 个 docker-compose → 访客的判断是「这是个半成品」 | ⬜ Day 2（现 13 个散乱 md）|
| 1.6 | **真实截图 / GIF** | 零视觉资产 → 无法形成「哦这产品真能跑」的第一印象 | ⬜ Day 3 |
| 1.7 | **开启 Discussions + 建分类** | 0 watch 的根因是**没有持续关系载体** | ✅ 已开启（6 分类 + 欢迎帖）|
| 1.8 | **发第一个 Release（v1.0.0）** | 0 Release = 没有版本概念 = 不敢用于生产 | ✅ v1.6.0 已发（2026-11-28）|
| 1.9 | **逐条回复并关闭 15 个 issue** | 🔴 **最高优先级**：负面 issue 是最大的漏斗流失点 | ✅ 15 条已全部核实并回复；#10/#13 空 issue 已关 |
| 1.10 | **写 CONTRIBUTING 英文版 + 首次贡献指南** | 让「想贡献但不知道怎么开始」的人有路可走 | ⬜ Day 6 |
| 1.11 | **5 分钟 Quick Start 实测** | README 说的能跑 ≠ 真能跑。**必须自己走一遍** | ⬜ Day 7 |

**阶段一验收标准**
- [x] GitHub 仓库侧边栏显示 MIT 协议
- [x] Issue 模板在新建 issue 时出现
- [x] 15 个 issue 全部有回复，其中可修复的已关闭
- [ ] `docker-compose -f docker-compose.minimal.yml up -d` 真的能跑通（自己验过）
- [ ] README 首屏有截图

---

### 阶段二：把「作品」变成「产品」（Day 8–30）

> 目标：从「代码能看」升级到「能用」。这是 Star 转 Fork、Watch 转深度的关键。

| # | 任务 | 说明 |
|---|------|------|
| 2.1 | **补齐 #12 点名的 4 个财务缺口** | 应收/应付、往来对账、收付款单据、坏账核核销 —— 现在 `FinanceType` 只有 INCOME/EXPENSE/REFUND |
| 2.2 | **采购退货 / 销售退货独立流程** | 现在只有 `InboundType.RETURN` / `OutboundType.RETURN` 枚举，没有退货单实体 |
| 2.3 | **POS / 扫码枪 / 手机扫条码** | issue #7 提过，一直没做 |
| 2.4 | **8 张「有 DDL 无写路径」的表清零** | 见下表，是「表永远是空的」这一类缺陷的总和 |
| 2.5 | **前端补齐缺失页面** | issue #4 抱怨过；`erp-web` 28 个页面覆盖 26 个服务，还有缺口 |
| 2.6 | **示例数据脚本（demo data）** | 新人 clone 完看到空库 → 没有「啊哈时刻」 → 不会 star |
| 2.7 | **API 文档站（Swagger UI 常驻）** | 现在 Swagger 只在本地跑起来才有 |
| 2.8 | **性能压测报告** | README 里的 5000 QPS 目前是**目标值不是实测值**，需要真实压测数据支撑或降级表述 |

**「有 DDL 无写路径」清单（截至 2026-11-28）**

```
✅ ab_test_result        ← Day 1 已接通
✅ seo_optimization      ← Day 1 已接通
✅ product_highlights    ← Day 1 已接通
⬜ description_template  ← 已接通（f827c2a）
⬜ inventory_turnover    ← 库存周转率表，待接线
⬜ t_sync_log            ← 同步日志，待接线
⬜ t_platform_product_mapping ← 平台商品映射，待接线
⬜ t_finance_flow        ← 财务流水，待接线
```

---

### 阶段三：让「作品」被世界看见（Day 31–90）

> 目标：把曝光量放大。前提是阶段一、二已经做完 —— 否则曝光只会加速流失。

| # | 任务 | 渠道 |
|---|------|------|
| 3.1 | **技术博客**（英文） | 掘金/Medium/Dev.to/Hashnode —— 标题围绕真实问题（「How we forecast inventory without ML」） |
| 3.2 | **Reddit r/ecommerce、r/selfhosted** | 只发**技术细节**，不广告。带「为什么我们不用 ML」这类反直觉观点 |
| 3.3 | **Hacker News Show HN** | 需要极强的首图 + 一句话价值主张 + 现场回复 |
| 3.4 | **Product Hunt** | AI + ERP 赛道有受众，但要准备 landing page |
| 3.5 | **开源中国 / 掘金** | 中文市场的主战场 |
| 3.6 | **GitHub Trending 冲榜** | 需要短期内的 star 增速 —— 靠一次「Show HN」或热门技术文章引流 |
| 3.7 | **Awesome 列表收录** | `awesome-*` 系列仓库收录是长尾 star 的来源 |
| 3.8 | **Product Hunt / G2 等榜单** | 中长期 |

---

## 📅 每日任务拆解

> 每日任务由 cron 自动执行（每天一次），也可手动触发。
> **每一天都必须产出可验证的东西**（commit / 文档 / issue 回复 / 徽章）。

### 第一周（Day 1–7）：止血

| 日 | 任务 | 产出 | 验收 |
|----|------|------|------|
| **D1** | ✅ LICENSE + 英文 README + Issue/PR 模板 | `74c2607` 之后的独立 commit | GitHub 显示 MIT；模板生效 |
| **D2** | README 徽章 + 语言切换 + 根目录收敛 | README 重写 + `docs/` 重组 | 首屏 3 秒讲清「是什么 + 怎么跑」 |
| **D3** | 真实截图（本地跑起来截）+ Discussions 开启 | `docs/images/*.png` + 分类建好 | README 有图；Discussions 可用 |
| **D4** | 第一个 Release v1.0.0 + 回复 issue #1–#5 | `gh release create` + 5 条 comment | Release 页存在；5 个 issue 有回复 |
| **D5** | 回复 issue #6–#10（含负面 #7） | 5 条 comment | 负面 issue 有**摆事实**的回复 |
| **D6** | 回复 issue #11–#15（含 #12「只是个 demo」） | 5 条 comment + 视情况关闭 | #12 有正面回应 + 后续计划 |
| **D7** | 5 分钟 Quick Start 全流程实测 + 修 README | README 修正 commit | 亲自 clone 跑通一次 |

### 第二周（Day 8–14）：闭环

| 日 | 任务 | 产出 |
|----|------|------|
| D8 | 接线 `inventory_turnover`（库存周转率表） | Entity+Mapper+Service+Controller+测试 |
| D9 | 接线 `t_sync_log`（同步日志表） | 同上 |
| D10 | 接线 `t_platform_product_mapping` | 同上 |
| D11 | 接线 `t_finance_flow`（财务流水表） | 同上 |
| D12 | 补「应收/应付」核心模型 | FinanceType 扩展 + 实体 + 单据流 |
| D13 | 补「往来对账」 | 对账单实体 + 差异处理 |
| D14 | 补「收付款单据」 | 付款单/收款单 + 状态机 |

### 第三、四周（Day 15–28）：产品化

| 日 | 任务 |
|----|------|
| D15–16 | 采购退货流程 |
| D17–18 | 销售退货流程 |
| D19–20 | POS / 扫码 / 手机扫条码（issue #7） |
| D21–22 | 示例数据脚本（demo seed） |
| D23–24 | 前端补缺失页面（优先 finance / returns） |
| D25–26 | Swagger 文档常驻化 + API 文档同步 |
| D27 | 性能压测脚本 + 实测报告 |
| D28 | 中期复盘：Star / Fork / Watch 曲线 + 计划修正 |

### 第二个月（Day 29–60）：产品化收尾 + 内容启动

- 剩余「有 DDL 无写路径」清零
- 全部财务缺口补齐
- Demo 视频（3 分钟 GIF）
- **开始阶段三**：每周 1 篇技术博客（英文）

### 第三个月（Day 61–90）：放大

- Show HN / Reddit / Product Hunt
- Awesome 列表收录
- 每月 1 次版本发布节奏固化

---

## 📈 度量体系

### 每周必看（自动统计）

```bash
gh repo view nplszfl/OmniTradeERP --json stargazerCount,forkCount
gh api repos/nplszfl/OmniTradeERP --jq '.subscribers_count'   # watch
gh issue list --repo nplszfl/OmniTradeERP --state open --limit 50 --json number
gh pr list --repo nplszfl/OmniTradeERP --state all --limit 50 --json number
```

### 关键指标与目标

| 指标 | 现在 | D7 | D30 | D90 |
|------|------|----|----|----|
| Star | 141 | 160 | 220 | 500 |
| Fork | 32 | 35 | 50 | 100 |
| **Watch** | **0** | **3** | **15** | **50** |
| Open Issue | 13 | ≤3 | ≤5 | ≤10 |
| 外部 PR | 0 | 0 | 1 | 5 |
| Release | 2 | 3 | 4 | 6 |
| 英文 README | ✅ | ✅ | ✅ | ✅ |
| 截图 | 0 | ≥5 | ≥10 | ≥15 |
| DDL 无写路径的表 | 4 | 4 | 2 | **0** |

> **Watch 是本次计划的第一北极星指标**。
> Star 可以靠一次 HN 帖子虚增，Watch 不能 —— 它代表「我真的在用这个项目」。
> Watch 从 0 变成 50，比 Star 从 141 变成 300 更能说明项目成了。

---

## 🚫 反模式清单（做这些就是在浪费）

| ❌ 不要 | 为什么 |
|--------|--------|
| 为了 star 去买 star / 用小号互刷 | GitHub 会检测并永久 ban；而且数据是假的 |
| 在 README 写「日处理订单 10 万+」「5000 QPS」却不标「目标值」 | 本项目已诚实标注「尚未在生产环境验证」—— **保持这个诚实度**，这是信任的来源 |
| 用「AI 赋能」「智能中枢」这类空洞词 | 开发者反感空话，海外用户尤其反感 |
| 批量发 Issue/PR 刷活跃度 | 会被封 |
| 一次性把 90 天的任务塞进一周 | 做不完 = 做烂 = 反而扣分。**每天一个能验证的小交付** |
| 写「即将支持」「开发中」而不做 | 比不支持更伤 |

---

## ✅ 每日执行铁律

1. **写代码前先 pull**：`git fetch origin && git pull --ff-only`
2. **一次推送到位，干净**：一个原子 commit，不分批提交中间状态
3. **src/main 无 mock**：外部依赖必须有真实实现（dev=日志通道 / prod=HTTP）
4. **每天必须有可验证产出**：commit / 文档 / issue 回复 / Release —— 哪怕只是补一个文档
5. **不假设全 main**：本仓库是 `master`
6. **honest caveats**：报告里必须写没做完的、有风险的地方，不粉饰

---

## 📌 当前状态（2026-12-17 核实更新）

> 📌 本段每次增长任务跑完都要更新 —— **这个文件是公开的，别让它过期到说谎**。

**已完成**
- ✅ **Day 1**：LICENSE(MIT) + 英文 README + Issue/PR 模板（commit `7d38b49`）
- ✅ **Day 1（附带）**：product-description 三张表写路径接通（`74c2607`）
- ✅ **Day 1（附带）**：CI 三个独立根因修好 + 第 82/83 道闸门（`7fb5735`）
- ✅ **Day 1（附带）**：Analytics 月末时间炸弹修好 + 第 84 道闸门（`ae5a97a`）
- ✅ **Day 1（附带）**：`inventory_turnover` 写路径接通 + 第 85 道闸门（`ca4467a`）
- ✅ **Day 2 部分**：README 语言切换 ✅ 已有 / 徽章 ✅ 已有 / **根目录收敛 ❌ 未做**
- ✅ **Day 3 部分**：Discussions 已开启 ✅ / 真实讨论帖 ✅ 已有 3 条（#16 / #18 / #19）/ **截图 ❌ 未做**
- ✅ **Day 4 部分**：Release 已发 **v1.7.0**（2026-12-04）✅（此前写的「v1.7.0 未发」是过时信息）
- ✅ **Day 4–6**：**全部 15 个 issue 已逐条核实并回复**（含负面 #8/#9/#12），空 issue #10/#13 已关闭
- ✅ **Day 7（2026-12-06）**：修 `erp-tenant-service` 兜底 `anyRequest().permitAll()` → 整个服务全开
  （实测未带 token 就能读写真实租户数据）→ 改 `authenticated()`（默认拒绝）+ **C5** 闸门守住
  + 4 条回归测试 + `docs/SECURITY.md` 补「风险 7」
- ✅ **Day 7（附带）**：给 PR #17 的作者**正式回复**（该 PR 此前挂了 7 天无人应答 —— 外部贡献者最大的流失点）
- ✅ **Day 7（附带）**：回 issue **#11**（招聘合作）—— 至此 **15 个 issue 全部有维护者回复**，
  商务类按 [#14](https://github.com/nplszfl/OmniTradeERP/issues/14) 已确立的口径处理：
  技术问题公开回，商务部分请私下留联系方式（不在公开 issue 贴邮箱/手机号）
- ✅ **Day 8（2026-12-07）**：**外部 PR #17 真正合并**（merge commit `fcccf84`）——
  ⚠️ **此前记的「已合并」是假的**：2026-12-07 实测 GitHub 上 PR #17 仍是 **OPEN + CONFLICTING**
  （`mergeable: false`，`mergeCommit: null`）→ 当时只是把改动**摘（cherry-pick）到了 master**，
  **PR 本身从没合上** → 对外「本仓库接受外部 PR」的信号是**假的**（一个悬着 8 天的 PR 会劝退下一个贡献者）。
  → 修法：用 `maintainer_can_modify` 把解冲突后的分支推回贡献者 fork（`d9fa4cb`）
  → 冲突解法 = 采用 master 的 default-deny 版本（保留 `/v3/api-docs` + `/swagger-ui` 放行），
  **合并后代码与 master 逐字节一致（`changed_files: 0`，零代码变更）** → `gh pr merge` → `fcccf84`
- ✅ **Day 8（附带）**：**新增第 87 道闸门 `check-repo-feature-claims.py`** + 真相来源 `docs/.repo-features`
  + 刷新脚本 `scripts/sync-repo-features.py`（实拉 GitHub API，判据本身**不联网** → 不会 flaky）
  → 堵住「仓库级功能开关变了，文档里的状态描述不会自动跟着变」这个漏洞类
- ✅ **Day 8（附带）**：**修掉两处「文档说没有、其实有」的谎报** ——
  `CONTRIBUTING.md` 与 `docs/FAQ.md` 都写着「本仓库**没有开启 Discussions**（`has_discussions=false`）
  → `/discussions` 是 404/410 死链」，而 **Discussions 早在 2026-11-28 就开了**（实测 HTTP 200，3 条讨论帖）
  → 同一份仓库里 README 说「有」、CONTRIBUTING/FAQ 说「没有、是死链」→ **两份文档互相打脸**
  → 贡献者读 CONTRIBUTING 决定要不要提 PR（外部 PR #17 的作者正是读它的人）→ **这是最贵的漏斗流失点**
- ✅ **Day 8（附带）**：README/README.en 的单元测试数 **1144 → 1157**（实测 `@Test` 数），
  闸门数 **85 → 86 → 87**（新增第 87 道）—— 全部由第 82 道闸门 `check-doc-claim-counts.py` 验过
- ✅ **Day 9（2026-12-08）**：**真实截图完成** —— 5 张（`docs/images/`），README + README.en 首屏已放图
  - 🔴 **推翻 2026-12-07 那条「环境阻塞」的结论**：上一轮写「本机没装任何浏览器」是**查错了**——
    它只查了 `PATH`（`which chromium/chrome/firefox` 全部落空），而 **macOS 应用目录里的浏览器不在 PATH 上**：
    `/Applications/Microsoft Edge.app`（**Chromium 158.0.4370.61**）和 `Safari.app` **一直都在**。
    → **教训**：判断「环境是否具备某能力」时，**不能只查 PATH**；macOS 的 GUI 应用默认不在 PATH 里。
  - ✅ 截图链路：`scripts/take-screenshots.py`（CDP 驱动 Edge headless，**零第三方 npm 依赖**）
    + `scripts/serve-screenshots.py`（静态服务 + `/api` 反代到网关 `:8080`，SPA history 兜底）
  - ✅ **截图是真跑出来的**：`npm run build` 重新构建 → 真实登录 `admin/admin123` 拿 token
    → CDP 注入 `localStorage.token` → 导航到 5 个页面 → 等接口渲染完再截
    （**不是**用 `--screenshot` 截匿名页，**不是**设计稿，**不是**Figma 假图）
  - ✅ **已核验截图里确实有数据**（DOM 文本实测，非肉眼看图）：
    订单列表 **20 行** / 商品列表 **11 行** / 看板 **8 张卡片** / AI 助手 **31 条知识库**
    → 反向验证脚本确认**不是空白页、不是登录页回跳**
  - ⚠️ **看板「今日订单 0 / 今日销售额 ¥0.00」是真实结果，不是渲染失败**：种子订单日期集中在
    2026-06/07 与 2026-11-14，而「今天」是 2026-12-08 → 「今日」统计**理应为 0**。
    看板另有 `totalOrders=30 / activeProducts=11 / lowStockProducts=4` 等**真实非零**指标。
  - ✅ **不截含个人信息的页面**：客户列表 seed 数据带 `+86-136-...` / `email` → **主动排除**，
    只截订单（买家名均为虚构名：李娜 / Sophie Brown / Lee Soo Min …）
- ✅ **Day 9（附带）**：**修好第 87 道闸门自己的假阳性** ——
  `check-repo-feature-claims.py` 把 `GROWTH-PLAN.md` 里**引述旧文档原文**的修复记录
  （`都写着「本仓库没有开启 Discussions」`）判成了「谎报」→ **闸门把正确修复报红**。
  → 修法：加**引述豁免**（命中落在 `「…」` / `"…"` / `『…』` 引号内 → 是在引用别人，不是在宣称自己）
  → 反向验证 6/6 通过（未加引号的谎报仍报红 / 加引号的历史引述放行 / 真相来源翻 false 仍报红）
  → **教训**：闸门类 bug 不只是「判据太松」，也可能是**判据把「引述」当成了「宣称」**。
- ✅ **Day 10（2026-12-10）**：**修掉 README 里三处「平台已对接」的谎报** + **新增第 88 道闸门**
  `check-platform-claims.py` + **根目录收敛**（13 个散乱 md → `docs/archive/`）
  - 🔴 **病灶（实测）**：README / README.en 的「支持平台」表把 **eBay / Lazada / TikTok 都标成「✅ 已完成」**，
    而 `EbayOrderSync` / `LazadaOrderSync` / `TiktokOrderSync` 的 4 个同步方法
    **全是 `throw notImplemented(...)`**（类里还留着 `// TODO: 实现 XXX Trading API 对接`）。
    → 访客点进去一看是空壳 → 「README 在吹牛」→ **整份文档不可信** → 掉头走。
    这条谎报**直接打在卖点上**（核心卖点就是「跨境电商多平台」）。
  - ✅ **修法**：把「订单同步」和「竞品价格抓取」**拆成两个能力轴**分别标注
    （实测：`CompetitorScrapeServiceImpl` 真实支持 Amazon/eBay/Shopee/Lazada 的搜索页抓取，
    但 eBay/Lazada/TikTok 的**订单同步**没写）→ 未实现的明写「⏳ 未实现（调用会抛错）」。
    并明写**为什么明说**：未实现的平台调用时抛 `PlatformApiException`，
    而不是返回空集合假装「今天没订单」（空集合 ≠ 无数据，下游无法区分）。
  - 🚨 **同时修掉闸门自己的「假绿」**：第 88 道闸门的第一版把状态标记当成**整行**的属性
    → 在**原始的谎报 README** 上输出「✅ 0 处问题」（**绿灯**！），因为 Temu 那格的「预留」
    掩盖了 eBay 的谎报。→ 重写为**按表头归属、按列判定**（同一行多个平台各自归各自的状态）。
    → **反向验证**：拿原始谎报 README 跑 → 报红 **6 处**（README.md 3 处 + README.en.md 3 处）；
    还原修复版 → 变绿。自检 5/5 通过。
    → **教训**：**判据必须按「列」归属，不能按「行」归属** —— 一行多个主体时按行判必然误判。
  - ✅ **根目录收敛**（Day 2 遗留项，本次补上）：13 个散乱 md 全部移入 `docs/archive/`，
    每个文件顶部加「📌 归档文档（历史快照）—— 不代表当前状态」+ 指向现行文档的链接；
    根目录现在只剩 `README.md` / `README.en.md` / `CONTRIBUTING.md` / `GROWTH-PLAN.md`（+ `LICENSE`）。
  - ✅ **仓库简介（GitHub 右侧 About）里的谎报也拆了** —— 原来是
    「…| 支持Amazon/eBay/Shopee等10+平台」→ eBay 的**订单同步**根本没接，
    且代码里真实存在的平台适配器只有 **5 个**（不是「10+」）。
    → 改成「订单同步已接 Amazon/Shopee」（实测 `gh repo edit` 已生效）。
    📌 **这条最值钱**：仓库简介是**访客还没点进 README 就已经看到**的第一屏。
  - ✅ `docs/Home.md` 重写为**可用的文档首页**（原来 4 个链接指向 404，且「8大核心模块 / 70+测试」已过期）
  - ✅ 闸门数 **86 → 87**（新增第 88 道）、README/README.en/Home/GROWTH-PLAN 的数字全部按实测刷新
    （闸门数 87 / 微服务 23 / 单元测试 1157 / 接口 514）—— 全部由第 82 道闸门验过
- ✅ **Day 11（2026-12-11）**：**CONTRIBUTING 英文版**（`CONTRIBUTING.en.md`）
  + **新增第 89 道闸门 `check-doc-lang-parity.py`** + 拆掉「10+ 平台」谎报
  - ✅ **补上计划里的第 1 项遗留**：英文贡献者入口（`CONTRIBUTING.en.md`）——
    写全了「加功能的 8 步套路」「`-am` 那个坑」「6 条硬规则」「已知缺口清单」
    （财务四件套 / 退货流程 / POS 扫码 / 物流轨迹 / 多数服务无鉴权 / 无公网部署）
    → **缺口用「实测出来的事实」写，不含糊**：例如「`FinanceType` 只有
    INCOME/EXPENSE/REFUND」「`InboundType.RETURN` 只是枚举值，没有退货单实体」。
  - 🔴 **修掉英文 README 的两处真断点**（实测）：
    ① **语言切换器是假链接** —— `README.en.md` 写的是 `**中文文档**`（**加粗纯文本**，
    不是 markdown 链接）→ 看着能点，**点了什么都不会发生**；而中文 README 那边的
    `[🌐 English](README.en.md)` 却是真链接 → **只能单向切换**（能切到英文，切不回来）
    → 改成 `[中文文档（中文）](README.md)` **真链接**，两个方向都通
    ② **英文 README 静默把读者送进中文文档** —— `[📖 Full Docs](docs/Home.md)`、
    `[CONTRIBUTING.md](CONTRIBUTING.md)`、`[GROWTH-PLAN.md](GROWTH-PLAN.md)` 的
    **链接文字里没有任何语言提示** → 英文读者点进去一屏中文 → 掉头走
    → 链接文字里标出「（中文）」，读者有知情权
  - 🔴 **拆掉「10+ 平台」谎报**（Day 10 同一族的最后一个漏网之鱼）：
    README / README.en 的对比表都写着「**10+ 且持续增加**」，而对比的是竞品的「3-5」
    → **实测**：订单同步真接的只有 **2 家**（Amazon / Shopee），
    能抓竞品价的有 **4 家**（+eBay / Lazada），代码里平台适配器**总共 5 个**
    → 改成「2 家已接订单同步（另有 4 家可抓竞品价）」—— **数字更小，但是真的**
  - ✅ **新增第 89 道闸门 `check-doc-lang-parity.py`**（判据**不联网** → 不会 flaky）：
    - **C1**：README / README.en 的语言切换器**必须是真链接**（**两个方向都查**）
    - **C2**：英文文档指向中文文档时，**链接文字里必须有中文提示**
      （📌 不要求「必须翻译」—— 那是内容工作；只要求「**不许没提示就送人进中文**」）
    - **C3**：**贡献入口必须双语**（`CONTRIBUTING.md` + `CONTRIBUTING.en.md` 同时存在）
    - ✅ **反向验证 3/3 通过**：把语言切换器改回纯文本 → C1 红；
      去掉链接文字里的语言提示 → C2 红；删掉 `CONTRIBUTING.en.md` → C3 红；还原 → 全绿
    - ✅ **自检 6/6 通过**（含「真实仓库文档 0 命中」这一条 → 防止闸门自己假红）
    - 📌 **闸门自身的两个 bug 当场修掉**：① `README_PAIR` 写成二元组 →
      `for src, dst in` 把**每个字符串拆成两个字符** → ValueError（改成 list of 二元组）；
      ② 自检把「真实文档 0 命中」当成必过项 → **修文档之前闸门自己就红** →
      改成自检只验判据（⑥ 改成可豁免），修完再跑
  - ✅ **闸门数 87 → 88**，README/README.en/Home/GROWTH-PLAN 的数字全部按实测刷新
    （闸门数 88 / 微服务 23 / 单元测试 1157 / 接口 514）—— 全部由第 82 道闸门验过
  - ✅ **首屏补「外部贡献者入口」**：README 首屏导航加 `[🤝 贡献指南]` +
    `[🤝 Contributing (EN)]`；`docs/Home.md` 快速链接区也加了中英双份
- ✅ **Day 12（2026-12-17）**：**拆掉 v1.7.0 Release 页面上的硬编码谎报** + **新增第 90 道闸门**
  `check-release-notes-honesty.py` + 把 v1.7.0 的发布说明按真实 commit 重写
  - 🔴 **病灶（实测）**：`release.yml` 的「Generate Release Notes」把「更新内容」**写死**成三行
    （`- 完善平台API对接` / `- 添加单元测试` / `- 添加CI/CD自动化`）。
    → **v1.7.0 的 Release 页面正文全长只有 343 字节**，展示的就是这三行。
    → 访客判断「这项目还在维护吗」的第一现场，装的却是**与仓库现状无关的宣传语**。
    → 其中「完善平台API对接」是 Day 10 刚在 README 里拆掉的**同一句谎报**
      （eBay/Lazada/TikTok 订单同步全是 `throw notImplemented`）→
      **Day 10 的修复成果会被下一次推 tag 静默回滚**（谎报还躺在 workflow 里）。
  - ✅ **修法（两层）**：
    ① **发版机制**：`release.yml` 改成 `git log <上一tag>..HEAD --format='- %s'` 生成正文，
       + 显式 `fetch-depth: 0`（**浅克隆拿不到上一个 tag → `git log` 静默输出空 → Release 正文空白**，
       不红灯不报错 —— 这个坑必须和 echo 一起修，只改 echo 不够）。
    ② **已发出去的页面**：用 `gh release edit v1.7.0 --notes-file` 把正文换成
       `v1.6.0..v1.7.0` 的 **4 个真实 commit**，并在页面顶部**明写「原正文是硬编码宣传语、已重写」**
       （不悄悄改 —— 悄悄改等于销毁证据）。
  - ✅ **新增第 90 道闸门 `check-release-notes-honesty.py`**（判据**不联网** → 不会 flaky）：
    - **A**：`release.yml` 里不许出现硬编码的更新内容 bullet
    - **B**：notes 必须真用 git 历史生成（`git log` / `generate_release_notes` / `releases/generate-notes`）
    - **C**：用 `git log` 就**必须**有 `fetch-depth: 0`（只在真用了 git log 时才要求）
    - ✅ **反向验证 3/3 通过**：加回 `- 完善平台API对接` → A 红；删掉 `git log` → B 红；
      删掉 `fetch-depth: 0` → C 红；还原 → 全绿（`diff -q` 确认工作树没被改脏）
    - ✅ **已接线**：`ci-cd.yml` + `code-quality.yml`（同 87/88/89 的双接线惯例）
  - 🚨 **本轮抓到上一轮会话留下的「半成品」**：工作树里躺着未提交的 `release.yml` 修复
    + 未接线的第 90 道闸门 → **`check-gates-wired.py` 当时是红的**（闸门写了但没人跑 = 不存在）。
    → 本轮补齐接线 + 提交。**教训：闸门写完必须当场接线 + 提交，别留半成品给下一轮。**
  - 🚨 **同时修掉闸门自己 docstring 里的一句假话**：它写「v1.5.0/v1.6.0/v1.7.0 三个 Release 正文逐字相同」，
    **实测是错的** —— v1.5.0 / v1.6.0 是**手写正文**（不含那三行），**只有 v1.7.0 是 workflow 生成的硬编码**。
    → 已按逐个 `gh release view` 的实测结果改成准确表述。
    → **教训：一道「防谎报」的闸门，自己的 docstring 里更不能有没核实的断言。**
  - ✅ **闸门数 88 → 89**（`scripts/check-*.py` 实际文件数）。
    📌 **编号 90 ≠ 文件数 89**：第 86 道（api 契约形状）已移出仓库待修，编号**永不复用**
      → 对外宣称的数字统一用**文件数 89**（`check-doc-claim-counts.py` 只认文件数）。
      README.en / docs/Home / GROWTH-PLAN 三处已同步。

**下一步（按优先级）**
1. ✅ **CONTRIBUTING 英文版**（外部贡献者入口 —— PR #17 证明外部人是真会来提 PR 的）
   → **Day 11 已完成**：`CONTRIBUTING.en.md` + 第 89 道闸门守住双语入口
2. ✅ **README 首屏补「外部贡献者入口」**：SECURITY.md / CONTRIBUTING / Discussions 链接
   → **Day 11 已补**：README 首屏导航加了 `[🤝 贡献指南]` + `[🤝 Contributing (EN)]`
3. ✅ **README 首屏补「Watch（订阅）」入口** —— 北极星指标 Watch 至今 **0**，
   而仓库里**没有任何一处**引导访客点 Watch（实测 `grep -rn "Watch|订阅"` → 0 命中）。
   Star 是「好看」，Watch 才是「我会持续关注」→ 需要一个明确的订阅入口
   → **Day 10 已补**：README + README.en 首屏各加一段「在用这个项目？点一下 👀 Watch」
   （说明 Watch vs Star 的区别 + 明确「不靠邮件轰炸」+ 指向 `GROWTH-PLAN.md`）
4. ⬜ **回 issue #11**（招聘合作）—— 🟠 需作者本人定口径（对外留什么联系方式），不能由 agent 代答
5. ⬜ **把 `docs/.repo-features` 刷新接进 CI**（目前要手动跑 `sync-repo-features.py --write`，
   怕 CI 上跑 `gh` 拿不到凭据 → 暂缺）
6. ⬜ **发 v1.7.1 Release**（v1.7.0 之后已积压 **8** 个 commit，其中 2 个是安全修复）—— 生产用户不敢用没有版本的代码
   → 📌 **现在发版是安全的**：Day 12 修好了 `release.yml` 的硬编码 + `fetch-depth: 0`，
     下次推 tag 的正文会由 `git log` 自动生成（不会再出现 v1.7.0 那种三行宣传语）。
   → ⚠️ **但正文质量仍需人工过目**：`git log --format=%s` 只取 commit 标题，
     8 个 commit 的标题对外部访客来说**未必是「用户能感知的价值」**（多是「修 CI」「修闸门」这类内部语言）
     → 发版前建议在 Release 顶部**手写一段「这个版本对用户意味着什么」**，commit 列表作为补充。

**已知诚实残留**
- ⚠️ **Star 154 / Fork 33 / Watch 0** —— Star 自 2026-11-28 起只动了 **+13**（141 → 154）
- ⚠️ **Watch 仍为 0** —— 北极星指标没有起色，**阶段一没做完就不该开源源**
  （README/README.en 首屏各有一段「Watch 订阅入口」—— 但**入口 ≠ 订阅**，
  Watch 数要等真实访客点进去才会动，**本轮结束时仍为 0**）
- ⚠️ **v1.7.0 的 Release 页面已重写，但「重写」本身需要被看见** ——
  本轮把正文换成真实 commit 并在顶部明写「原正文是硬编码宣传语」。**但 v1.7.0 是 12-04 发的，
  关注它的人可能已经看过旧版** → 旧印象不会因为改页面自动消失。
- ⚠️ **第 90 道闸门只守「发版源头」** —— 它**不检查已发布的 Release 页面正文对不对**
  （那要联网调 `gh release view` → 判据不稳定，规则 99）→ 历史 Release 页面仍靠人工抽查。
- ⚠️ **第 90 道闸门判据 A 是正则形状匹配** —— 它认的是 `echo "- xxx"` 这种**硬编码 bullet 形状**，
  若有人把宣传语写成 `printf '%s\n' '- 完善平台API对接'` 之类的**变体形状**，闸门抓不到。
  （判据 B「必须用 git 历史」能兜住大部分，但**不是密不透风**）
- ⚠️ **`git log --format=%s` 生成的正文是「内部语言」** —— commit 标题多是「修 CI」「修闸门」
  「拆谎报」，**外部访客未必看得懂价值** → 下次发版需要在顶部补一段人话摘要。
- ⚠️ **第 89 道闸门只管「语言切换器 + 英文文档指向中文文档」** ——
  它**不检查英文文档的正文是不是英文**（比如 `docs/` 下的中文文档有没有英文对偶），
  也不管「**英文对偶文档本身的质量**」→ 那些仍靠人工
- ⚠️ **第 89 道闸门不扫 `docs/archive/`** —— 历史快照不是现在的宣称 → 故意不扫
- ⚠️ **「10+ 平台」只改了对比表** —— `README.md` 更新日志里还留着
  「✅ 5大平台对接」（那是 **v1.0.0（2026-03-13）的历史快照**，按规则不该判，
  但**访客快速浏览时仍可能看到**）→ 属已知的残留
- ⚠️ **英文 CONTRIBUTING 是新写的，尚未经外部人验证** —— 它基于仓库实测事实写的，
  但**没有一个不懂中文的外部贡献者真正照着走一遍** → 可能仍有说不清的地方
- ⚠️ **第 88 道闸门只覆盖「平台对接」这一个能力轴** —— 其他能力轴（如「AI 能力是否真接了 LLM」）
  仍靠手写结论 → 将来可复用同一套「按列归属」判据扩展
- ⚠️ **第 88 道闸门不扫 `docs/archive/`** —— 历史快照里的「✅ 5 大平台对接」是**当时的记录**，
  不是现在的宣称 → 故意不扫（规则 99：宁可漏报不要误报，把归档判成谎报 = 假红 = 闸门被忽略）
- ⚠️ **截图只有 5 张，且只覆盖前端页面** —— 没有架构图 / 部署拓扑图 / API 文档截图
- ⚠️ **截图脚本依赖本机 Edge**（`/Applications/Microsoft Edge.app`）→ 换机器 / 换 CI 环境跑不了，
  **没有接进 CI**（CI 里没有浏览器，也没有跑着的后端）→ 截图**只能手工重跑**，不会自动更新
- ⚠️ **根目录散乱 md 已清零**（Day 10 完成）—— 但 `docs/archive/` 里的 10 个历史快照**仍带着过时的「✅ 5 大平台对接」等说法**，
  已用顶部横幅标注「历史快照，不代表当前状态」+ 第 88 道闸门**故意不扫 archive**
- ⚠️ **合并 PR #17 之后仍无新的外部 PR** —— 「欢迎外部贡献」目前只有 1 个样本，尚未形成趋势
- ⚠️ **issue #11 尚未回复**（招聘合作）—— 需要作者本人定口径，不能由 agent 代答
- ⚠️ 财务四件套（应收应付 / 往来对账 / 收付款单据 / 坏账核销）**未实现** —— `FinanceType` 只有 INCOME/EXPENSE/REFUND
- ⚠️ 采购退货 / 销售退货的**独立业务流程未实现** —— 只有枚举值，无单据实体
- ⚠️ POS / 扫码枪 / 手机扫条码**未实现**
- ⚠️ 物流轨迹跟踪**未实现**（logistics 模块只有渠道+费率）
- ⚠️ 1688 / 拼多多**未接入**（无面向境外卖家的通用开放 API）
- ⚠️ README 性能数字是**目标值，非生产实测**
- ⚠️ 「有 DDL 无写路径」的表：本轮又清 1 张（inventory_turnover），剩 4 张
  （`t_sync_log` / `t_platform_product_mapping` / `t_finance_flow` / `product`）
- ⚠️ **第 86 道闸门（api 契约形状）已写但未接线**，且判据会误报 35 处
  （`unwrap()` 归一化 helper 让 api 层声明与后端形状**故意不同**）→ 已移出仓库到 `~/OmniTradeERP-parked/`，
  **等判据能识别 `unwrap`/`unwrapPage` 之后再接进 CI**（规则 99：宁可漏报不要误报）
- ⚠️ **`docs/.repo-features` 需要手动刷新** —— 判据读的是本地文件，仓库级功能开关改了之后
  必须跑 `python3 scripts/sync-repo-features.py --write`，否则判据拿的是**过期状态**（规则 33：
  真相来源要能自动跟上）。**这一步没有接进 CI 自动流程**（怕 CI 上跑 `gh` 拿不到凭据）。

