#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 93 道闸门：GitHub **Release 页面**的正文不许漂 —— 数量口径按**该 tag** 实算，
且不许出现**仓库已撤回的谎报短语**（离线判据 + 按需 tag 实测，不联网）。

📌 **为什么需要这道闸门**（2026-12-21 实测发现）：

    第 90 道 `check-release-notes-honesty.py` 守的是**发版源头**（`release.yml` 不许硬编码 bullet），
    第 92 道 `check-hosted-surface-claims.py` 守的是**托管页面 vs master 现状**。
    但**已发布的 Release 页面正文**两头都不管：

    | 缺口 | 谁都不管 | 实测后果 |
    |---|---|---|
    | 已发布页面上的**数字**漂了 | 第 90 道只看 workflow 文件；第 92 道只管 discussions/about | v1.6.0 正文写「微服务 **28** / 接口 **482**」，该 tag 实测 **23 / 512** |
    | 已发布页面上的**已撤回谎报** | 仓库内所有闸门都扫不到 GitHub 托管页面 | v1.5.0 正文写着「Prophet/ARIMA」「DeepSeek」，而仓库自己早已把代码改成
      「**不许写「Prophet + ARIMA」—— 那是谎报事实**」（`InventoryPredictionServiceImpl` 第 57 行） |

    📌 **为什么这比仓库内文档漂移更严重**：Release 页面是**最高信任度的文档** ——
    它是维护者写给「正在决定要不要采用这个项目」的人看的。在那里放一句仓库自己都
    撤回过的说法，伤害比 README 里同一句话大得多：**README 可以是笔误，
    Release 说明是「我特意告诉你的」**。

    📌 **为什么「按 tag 实算」是这道闸门的核心设计**（与第 92 道刻意不同）：

    第 92 道的判据是「声明值 == **master 现状**」。对 Release 页面**这是错的** ——
    v1.5.0 的正文**应该**描述 v1.5.0，若按 master 判，master 每加一个服务/一道闸门，
    **所有历史 Release 页都会红** → 闸门变成噪音 → 下一个人会把它删掉。
    → 本闸门按**该 tag 的事实**判（`git show <tag>:pom.xml` 等）。

📌 **判据（三条）**：

| 断言 | 内容 |
|---|---|
| **A** | 快照里每一行声明的数字，必须等于**该 tag 上实算出来的事实** |
| **B** | 快照里出现的每个 tag，其 Release 正文**不许含**仓库已撤回的谎报短语 |
| **C** | 快照里出现的每个 tag，**必须在本地存在**（tag 被删/改名 → 判据失去依据 → 报红） |

📌 **为什么 A 用 tag 实算而不是联网拉 Release 正文**（规则 99）：

    判据依赖网络 = 会 flaky，一旦在 CI 上因为网络抖而红，下一个人就会去「放松闸门」。
    → 本闸门**只读本地 git**（`git show` / `git ls-tree` / `git grep`）—— 这些在
      `actions/checkout` 浅克隆下会缺 tag → **接线时必须给闸门 job 加 `fetch-depth: 0`**。
    → Release 正文本身**不拉取**（B 只校验**快照里登记的 tag** 对应的正文里
      有没有撤回短语 —— 正文镜像存在 `docs/.release-page-claims` 的同级文件里）。

    ⚠️ **诚实说明**：B 的正文来源是**仓库内的镜像**（`docs/release-page-mirrors/`），
      由维护者 `gh release view --json body` 手工落盘。**镜像没更新的地方，闸门守不住** ——
      这是与第 92 道同性质的**已知能力边界**，写在 docstring 里而不是假装全覆盖。

📌 **撤回短语清单**（仓库已用代码/文档明确撤回的说法）：

| 短语 | 撤回依据 |
|---|---|
| `Prophet` / `ARIMA` | `InventoryPredictionServiceImpl` 第 57 行：「不许写「Prophet + ARIMA」—— 那是**谎报事实**」，实际算法是移动平均 + 季节性因子 |
| `完善平台API对接` | 第 88 道闸门已拆：eBay/Lazada/TikTok 订单同步全是 `throw notImplemented` |
| `10+ 平台` | Day 11 已拆：真接订单同步的只有 2 家 |

    📌 **注意「撤回」不等于「历史记录」**：v1.5.0 是 2026-05-08 发的，
    当时**还没有**那道「不许写 Prophet」的注释 —— 但 Release 页面**今天仍然可读**，
    而**今天的访客**读的是今天的仓库。→ 判据是「**现在的仓库不许对外这么说**」，
    修法是在 Release 页面上加**更正说明**（不删历史记录，与 v1.7.0 的处理方式一致）。

📌 **反向验证**（规则 40 / 75）：
① 把快照里 `releases/v1.6.0 | microservices = 23` 改成 28 → A 报红（tag 实测 23）；
② 把镜像正文里加回 `Prophet/ARIMA` → B 报红；
③ 把快照里的 tag 改成不存在的 `v9.9.9` → C 报红；
④ 还原 → 全绿。

用法：
    python3 scripts/check-release-page-claims.py           # 巡检（有问题 → exit 1）
    python3 scripts/check-release-page-claims.py --verbose # 打印每个 tag 的实算值
"""

from __future__ import annotations

import os
import re
import subprocess
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SNAPSHOT = os.path.join(REPO_ROOT, "docs", ".release-page-claims")
MIRROR_DIR = os.path.join(REPO_ROOT, "docs", "release-page-mirrors")

# 行格式：<surface> | <metric> = <number>
LINE_RE = re.compile(
    r"^\s*(?P<surface>[^|#]+?)\s*\|\s*(?P<metric>[a-z_]+)\s*=\s*(?P<num>\d+)\s*$"
)

KNOWN_METRICS = {
    "microservices": "微服务数（erp-gateway + *-service 模块）",
    "gates": "闸门数（scripts/check-*.py）",
    "endpoints": "HTTP 接口数（@Get/@Post/@Put/@DeleteMapping）",
    "test_files": "含 @Test 的测试文件数",
    "test_methods": "@Test 方法数",
}

# 📌 仓库已用代码/文档**明确撤回**的对外说法。
#    每一项都必须能指到仓库内的撤回依据 —— 不许凭感觉往里加。
RETRACTED_PHRASES = (
    ("Prophet", "InventoryPredictionServiceImpl 第 57 行：「不许写「Prophet + ARIMA」"
                "—— 那是**谎报事实**」；实际算法是移动平均 + 季节性因子，**没有任何 ML 模型**"),
    ("ARIMA", "同上（ARIMA 是同一个已撤回说法的另一半）"),
    ("完善平台API对接", "第 88 道闸门已拆：eBay/Lazada/TikTok 订单同步全是 `throw notImplemented`"),
    ("10+ 平台", "Day 11 已拆：真接订单同步的只有 2 家，代码里平台适配器总共 5 个"),
)

# 📌 **镜像正文里的「更正说明」豁免**（照抄第 87 道闸门的 `in_quote` 思路）：
#    v1.5.0 页面加了更正说明后，正文里**会同时出现**「原正文写着 Prophet/ARIMA」
#    和「现在已改成启发式」→ 命中在**引号内 / 更正行内 / 代码字面量内**时**不判为谎报**。
#
#    🔴 **第一版这里有假绿风险**（2026-12-21 自查发现）：
#      最初把 `("" , "")`（英文双引号）也当成引号对 —— 但**英文双引号左右同形**，
#      `rfind` 找到的「左引号」可能其实是**右引号**，再 `find` 下一个引号就得到
#      一个**跨越命中点的假区间** → 把普通正文里的命中误判成「在引号内」→ **静默放行**。
#      → 只保留**左右异形**的引号对（`「」` / `『』`）—— 异形引号才能可靠配对。
#
#    🔴 **第二版仍然误报**（同轮实测）：更正表里引用**源码字面量**
#      `` `setModelType("Prophet + ARIMA")` `` —— 那是**证据**（证明代码里曾有这个字符串），
#      不是在宣称功能，但闸门只认 `「」` 不认反引号 → **把正确的更正说明报红**。
#      → 这与第 87 道闸门 2026-12-08 踩过的「把引述判成宣称」是**同一个失败模式**：
#        **修好之后反而更红 → 下一个人会直接把闸门删掉 → 漏洞类永久失去守护。**
#      → 修法：**行内代码（反引号）也算引用**。反引号左右同形，不能用 rfind/find 配对
#        （同上面的假绿教训），改为**按行数反引号个数**：命中前有奇数个 → 在代码段内。
#    ⚠️ 只豁免**引号内 / 代码字面量内 / 明确标注为更正的行**，不豁免整段 ——
#    否则把「Prophet/ARIMA」整段留着也能过闸门（假绿）。
#
#    📌 **为什么「正文里留着原说法」仍然报红**：更正说明**不能**让那句谎报继续
#      以「功能列表」的形式存在 —— 修法是把正文那条 bullet 改成如实表述，
#      原文措辞**移进更正表并加引号**（历史不丢，但不再被当成在售功能）。
#
#    ⚠️ **已知能力边界**（规则 99，宁可漏报不要误报）：若有人把宣称**整条**写进反引号
#      （如 ``- 预测服务 - `Prophet/ARIMA` ``），本闸门会放行 —— 反引号是「引用」的
#      合法形态，无法在不误报的前提下区分「引用证据」与「用代码格式写宣称」。
#      这类情况靠人工抽查（与第 92 道「没登记的托管页面守不住」同性质）。
QUOTE_PAIRS = (("「", "」"), ("『", "』"))
CORRECTION_MARKERS = ("原正文", "原文", "已更正", "现已改正", "此前写着", "原先写着",
                      "更正说明", "更正记录")


def read(path: str) -> str:
    with open(path, encoding="utf-8", errors="replace") as f:
        return f.read()


def git(*args: str) -> str:
    """跑 git 并返回 stdout（失败返回空串，由调用方判断）。"""
    try:
        out = subprocess.run(
            ["git"] + list(args), cwd=REPO_ROOT,
            stdout=subprocess.PIPE, stderr=subprocess.DEVNULL,
            timeout=180,
        )
        return out.stdout.decode("utf-8", errors="replace")
    except Exception:
        return ""


def tag_exists(tag: str) -> bool:
    out = git("tag", "--list", tag)
    return out.strip() == tag


def tag_facts(tag: str) -> dict:
    """按**该 tag** 实算事实（口径与第 82/92 道闸门一致）。"""
    facts = {}

    pom = git("show", "%s:pom.xml" % tag)
    mods = [m.strip() for m in re.findall(r"<module>([^<]+)</module>", pom)]
    facts["microservices"] = len(
        [m for m in mods if m == "erp-gateway" or m.endswith("-service")]
    )

    scripts = git("ls-tree", "-r", "--name-only", tag, "--", "scripts/")
    facts["gates"] = len(
        [ln for ln in scripts.split("\n")
         if re.match(r"^scripts/check-.*\.py$", ln.strip())]
    )

    facts["endpoints"] = len(
        re.findall(
            r"@(?:Get|Post|Put|Delete)Mapping",
            git("grep", "-h", "-E", r"@(Get|Post|Put|Delete)Mapping",
                tag, "--", "*/src/main/*"),
        )
    )

    facts["test_files"] = len(
        [ln for ln in git("grep", "-l", "@Test", tag, "--", "*/src/test/*").split("\n")
         if ln.strip()]
    )

    counts = git("grep", "-c", "@Test", tag, "--", "*/src/test/*")
    total = 0
    for ln in counts.split("\n"):
        if ":" in ln:
            tail = ln.rsplit(":", 1)[-1]
            if tail.isdigit():
                total += int(tail)
    facts["test_methods"] = total

    return facts


def in_quote_or_correction(text: str, pos: int) -> bool:
    """命中位置是否在**引号内 / 代码字面量内 / 更正说明行**里
    （= 在引用旧说法或证据，不是仍在宣称）。"""
    # 更正说明：命中所在**行**含更正标记 → 是在描述「原来这么写」
    line_start = text.rfind("\n", 0, pos) + 1
    line_end = text.find("\n", pos)
    if line_end == -1:
        line_end = len(text)
    line = text[line_start:line_end]
    if any(mk in line for mk in CORRECTION_MARKERS):
        return True

    # 行内代码（反引号）：左右同形 → 不能用 rfind/find 配对（同上文的假绿教训），
    # 改为**按行数个数**：命中前有奇数个反引号 → 在代码段内。
    if line.count("`", 0, pos - line_start) % 2 == 1:
        return True

    for lq, rq in QUOTE_PAIRS:
        start = text.rfind(lq, 0, pos)
        if start == -1:
            continue
        end = text.find(rq, start + len(lq))
        if end != -1 and start < pos < end:
            return True
    return False


def main() -> int:
    verbose = "--verbose" in sys.argv

    if not os.path.exists(SNAPSHOT):
        print("❌ Release 页面口径闸门：缺少真相来源 `%s`"
              % os.path.relpath(SNAPSHOT, REPO_ROOT))
        print("   → 没有快照时本闸门**无法校验任何东西**，默认报红以免假装在守（规则 79）。")
        return 1

    findings = []
    checked = 0
    tags = set()
    tag_fact_cache = {}

    for lineno, raw in enumerate(read(SNAPSHOT).split("\n"), start=1):
        line = raw.split("#", 1)[0]
        if not line.strip():
            continue
        m = LINE_RE.match(line)
        if not m:
            findings.append(
                "[格式] `docs/.release-page-claims:%d` 解析不了这一行：`%s`\n"
                "        期望格式：`<surface> | <metric> = <number>`"
                % (lineno, raw.strip())
            )
            continue

        surface = m.group("surface").strip()
        metric = m.group("metric")
        claimed = int(m.group("num"))

        if not surface.startswith("releases/"):
            findings.append(
                "[格式] `docs/.release-page-claims:%d` 的 surface `%s` 不是 Release 页面\n"
                "        → 本闸门只管 `releases/<tag>`（Discussions / About 归第 92 道）"
                % (lineno, surface)
            )
            continue

        tag = surface[len("releases/"):]
        tags.add(tag)

        if metric not in KNOWN_METRICS:
            findings.append(
                "[未知口径] `docs/.release-page-claims:%d` 的口径 `%s` 不认识"
                "（已知：%s）"
                % (lineno, metric, " / ".join(sorted(KNOWN_METRICS)))
            )
            continue

        if not tag_exists(tag):
            findings.append(
                "[tag 不存在] `%s` 在本地仓库里找不到 tag `%s`\n"
                "        → 判据失去依据（tag 被删/改名/没拉下来）→ 报红而不是假装绿。\n"
                "        → 若是 CI 浅克隆：给跑闸门的 job 加 `fetch-depth: 0`。"
                % (surface, tag)
            )
            continue

        if tag not in tag_fact_cache:
            tag_fact_cache[tag] = tag_facts(tag)
        actual = tag_fact_cache[tag][metric]

        checked += 1
        if claimed != actual:
            findings.append(
                "[%s] `%s` 声明 **%d**，但**该 tag 实算是 %d**"
                " → Release 页面上的数字与它描述的版本对不上"
                % (KNOWN_METRICS[metric], surface, claimed, actual)
            )

    # ── 断言 B：正文镜像里不许含撤回短语 ──
    #    📌 **扫的是镜像目录里的全部文件**，不是只扫「快照里登记了数字的 tag」——
    #      否则 v1.7.0 / v1.7.1 这种「正文没声明数量口径、但镜像已落盘」的页面
    #      会**完全逃过 B**（只有 A 认它们，而 A 对它们无事可做）。
    #      → 镜像存在 = 这个页面**已经纳入保护**（无论有没有数字声明）。
    if not os.path.isdir(MIRROR_DIR):
        findings.append(
            "[缺镜像目录] `docs/release-page-mirrors/` 不存在\n"
            "        → 撤回短语判据（B）对**所有** Release 页面失效 → 报红以免假装在守。"
        )
        mirrors = []
    else:
        mirrors = sorted(f for f in os.listdir(MIRROR_DIR) if f.endswith(".md"))
        if not mirrors:
            findings.append(
                "[空镜像目录] `docs/release-page-mirrors/` 里没有任何 `.md`\n"
                "        → 撤回短语判据（B）**一个页面都没保护** → 报红以免假装在守。\n"
                "        → 修法：`gh release view <tag> --json body --jq .body > docs/release-page-mirrors/<tag>.md`"
            )

    mirror_checked = 0
    for fname in mirrors:
        tag = fname[:-len(".md")]
        body = read(os.path.join(MIRROR_DIR, fname))
        mirror_checked += 1
        for phrase, reason in RETRACTED_PHRASES:
            for mm in re.finditer(re.escape(phrase), body):
                if in_quote_or_correction(body, mm.start()):
                    continue  # 在引述/代码字面量/更正说明里 → 是在讲「原来这么写」，不是仍在宣称
                findings.append(
                    "[已撤回的谎报] `releases/%s` 正文镜像里仍出现 **「%s」**\n"
                    "        撤回依据：%s\n"
                    "        → 修法：去 GitHub Release 页面加更正说明（**不删历史记录**，"
                    "与 v1.7.0 的处理方式一致），并同步更新镜像。"
                    % (tag, phrase, reason)
                )
                break

    if findings:
        print("❌ Release 页面口径闸门：发现 %d 处问题\n" % len(findings))
        for f in findings:
            print("  " + f)
        print(
            "\n📌 **这类漂移和仓库内文档漂移不一样**：Release 页面是最高信任度的对外文档，\n"
            "   且天然在所有扫文件的闸门之外 —— 只能靠这份快照 + 镜像登记。\n"
            "   → 判据按**该 tag** 实算（不按 master），否则历史 Release 页会随着 master 变红。"
        )
        return 1

    if verbose:
        for tag in sorted(tag_fact_cache):
            print("  %s 实算：%s"
                  % (tag, ", ".join("%s=%d" % (k, v)
                                    for k, v in sorted(tag_fact_cache[tag].items()))))
    print("✅ Release 页面口径：%d 处数字声明与该 tag 事实一致；%d 个正文镜像无已撤回短语"
          % (checked, mirror_checked))
    return 0


if __name__ == "__main__":
    sys.exit(main())
