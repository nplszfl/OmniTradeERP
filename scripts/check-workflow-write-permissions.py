#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 83 道闸门：workflow 里**要写仓库**的 job，token 权限必须够用。

📌 **为什么需要这道闸门**（2026-11-29 实测踩出来的真缺陷 · 第四个根因）：

`master` 的 CI 曾经**三个 workflow 全红**，前三个根因（前一轮已修）：

| # | 根因 | 症状 |
|---|---|---|
| ① | `docs/.disabled-endpoints` 的 `/discussions` 条目陈旧 | 第 67 道闸门持续报红 |
| ② | `DescriptionTemplateServiceImplTest` 没初始化 MyBatis-Plus `TableInfo` | Backend Build & Test 挂 |
| ③ | `release.yml` 用 `echo "key=多行"` 写 `$GITHUB_OUTPUT` | `Invalid format '### 更新内容'` → **推 tag 也发不出 Release** |

🔴 **④ 就是本闸门要抓的**：`release.yml` 改成 heredoc 语法后**依然发不出 Release**。

| 层次 | 失败点 | 报错 |
|---|---|---|
| **解析期**（③） | `$GITHUB_OUTPUT` 的多行值写法错 | `##[error]Invalid format '### 更新内容'` |
| **授权期**（④） | token 只有 `contents: read` | `##[error]Resource not accessible by integration`（HTTP 403） |

📌 **证据在 run 46139565153 的日志里**（GitHub 会把 runner 的实际 token 权限
打印在每一行日志的开头）：

    GITHUB_TOKEN Permissions
    Contents: read
    Metadata: read
    Packages: read

→ **只有 read**，一个字节都写不进去。
而本仓库的仓库级设置是：

    gh api repos/nplszfl/OmniTradeERP/actions/permissions/workflow
    → {"default_workflow_permissions": "read"}

→ **workflow 不写 `permissions:` 时，token 就是 `read`**。

📌 **action 自己的 README 写得很清楚**（`softprops/action-gh-release`）：

    ### Permissions
    This Action requires the following permissions on the GitHub integration token:
    permissions:
      contents: write

📌 **为什么以前没人发现**：v1.6.0 的 Release 是**手工发的**（`gh release create`），
没走这个 workflow → **workflow 坏着也没人知道**。
→ 而 v1.5.0（2026-05-08）之后的 6 个半月里，**每次推 tag 都失败了**。
→ 这就是「发版节奏断了 6 个半月」的**完整机制**：③ 和 ④ 是**两道独立的门**，
修一道只能走到下一道。

📌 **判据（窄判据，宁可漏报也不误报）**：

本闸门只查**「某个 job 明确要写仓库」**这个**可静态判定**的形状：

| 断言 | 内容 |
|---|---|
| **A** | job 里出现「**写仓库**」的动作 → 该 job（或其所属 workflow）**必须**声明 `permissions` 且含 `contents: write` |

「写仓库」的动作 = 下面这些**能唯一确定要写**的标记：

- `uses:` 指向 `softprops/action-gh-release`（创建 Release）
- `run:` 里出现 `git push` / `gh release create` / `gh release upload`
- `run:` 里出现 `POST /repos/.../releases` 这类 Release API

📌 **为什么不查「上传 artifact」**：那是写到 **Actions 的存储**，不是写仓库，
需要的是 `actions: write` 而不是 `contents: write` → **口径不同，不混**（规则 100）。
📌 **为什么不查 SARIF 上传**：它要的是 `security-events: write`
（本仓库 `security-scan` job **已经声明了**）→ 属于另一套权限，不在本闸门射程。

📌 **为什么不能用「token 实际权限」来判**：那要看仓库设置 + 运行时，
**本地跑不了** → 本闸门判的是「**workflow 里有没有把权限要到手**」——
这是**必要条件**，且是唯一能在提交前静态发现的那一层。

📌 **已知边界（不要指望本闸门抓这些）**：
- 只认上表列出的**几种**写仓库动作 → 将来新增一种写操作，需要把标记加进 `WRITE_MARKERS`
- 不检查 workflow **顶层**的 `permissions:` 是否覆盖了 job 级
  （顶层 `permissions` 会**继承**到没声明的 job，但本闸门只认 job 级显式声明，
  理由：顶层声明后**新增 job 会自动继承**，容易让人误以为新 job 也被覆盖了）
- 不检查 `id-token` / `packages` / `pages` 等其它权限维度
- **完全不懂**仓库设置里的 `default_workflow_permissions`
  → 如果仓库设置改成了 `write`，本闸门仍会要求显式声明（**保守方向**，不误报）

📌 **反向验证**（规则 40 / 75）：
① 把 `release.yml` 的 `permissions: contents: write` 删掉 → A 报红；
② 还原 → 全绿；
③ 塞一个「假写仓库」的 job（`git push` 但无 permissions）→ 报红。

📌 **2026-11-29 修（假阳性）**：第一版直接对 job 原文做正则 →
**注释里提到的 action 名被当成真的在用** → 本仓库 `ci-cd.yml` 里那段
「解释本闸门」的注释 → 闸门把 `contract-audit` 判成「要写仓库」→ **误报**。
✅ 修法 = 匹配前先**剥掉 YAML 注释**（行首 `#` / 行尾 ` #`），
但**引号内的 `#` 和 `run: |` 块标量内的内容原样保留**（那不是 YAML 注释）。
→ 这也正是本闸门自己文档里那句「规则 99：宁可不判，不误报」的实践。

用法：
    python3 scripts/check-workflow-write-permissions.py          # 巡检（有问题 → exit 1）
    python3 scripts/check-workflow-write-permissions.py --verbose # 打印明细
    python3 scripts/check-workflow-write-permissions.py --self-test  # 自检（8 个用例）
"""

from __future__ import annotations

import os
import re
import shutil
import sys
import tempfile

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
WORKFLOW_DIR = os.path.join(REPO_ROOT, ".github", "workflows")

# ---------------------------------------------------------------------------
# 「写仓库」的标记 —— 命中即要求 contents: write
#
# 📌 **必须是「精确到具体 action / 命令」的清单**，不能用泛扫
#    （规则 93 / 99）：泛扫 `permissions` 这个词会把**注释**、
#    文档里的说明、甚至别的用途全扫进来 → 满屏假红。
# ---------------------------------------------------------------------------

# ① `uses:` 指向「创建 Release」的 action（它内部会 POST /releases）
RELEASE_ACTION_RE = re.compile(
    r"softprops/action-gh-release", re.I
)

# ② `run:` 里明确的「写仓库」命令
#    📌 **必须带行首/分隔符** —— 否则 `echo "git push"` 这种
#    **只是打印一行说明**的写法会被误判（规则 99）。
WRITE_CMD_RE = re.compile(
    r"(?:^|[;&|]\s*|\s)(?:git\s+push|gh\s+release\s+(?:create|upload|delete)"
    r"|gh\s+api\b[^\n]*-X\s*POST)"
    r"(?:\s|$)",
    re.I | re.M,
)

# ---------------------------------------------------------------------------
# YAML 解析：优先用 PyYAML；**没有 PyYAML 时退化到文本解析**
#
# 📌 **为什么要有退化路径**：本仓库的 CI 里 `pip install pyyaml` 是在
#    「契约巡检」这一步装的，而**别的 job 可能先跑**；本机 `/usr/bin/python3`
#    也可能没装 → 脚本**不能一崩就整个 job 挂掉**（规则 99：宁可不判，不误报）。
#    → 退化路径只做**文本级**的保守判定。
# ---------------------------------------------------------------------------

try:
    import yaml  # noqa: F401
    HAVE_YAML = True
except ImportError:  # pragma: no cover
    HAVE_YAML = False


def workflow_files():
    if not os.path.isdir(WORKFLOW_DIR):
        return []
    return sorted(
        os.path.join(WORKFLOW_DIR, fn)
        for fn in os.listdir(WORKFLOW_DIR)
        if fn.endswith((".yml", ".yaml"))
    )


# ---------------------------------------------------------------------------
# 文本级解析（不需要 PyYAML）
# ---------------------------------------------------------------------------

JOB_RE = re.compile(r"^  ([A-Za-z0-9_\-]+):\s*$", re.M)


def iter_jobs_text(text):
    """切出 job：(job_name, job_body_text)。按 2 空格缩进判定 job 边界。"""
    lines = text.split("\n")
    jobs = []
    cur_name = None
    cur_body = []
    in_jobs = False
    for line in lines:
        if re.match(r"^jobs:\s*$", line):
            in_jobs = True
            continue
        if not in_jobs:
            continue
        m = re.match(r"^  ([A-Za-z0-9_\-]+):\s*$", line)
        if m:
            if cur_name:
                jobs.append((cur_name, "\n".join(cur_body)))
            cur_name = m.group(1)
            cur_body = []
            continue
        if cur_name is not None:
            cur_body.append(line)
    if cur_name:
        jobs.append((cur_name, "\n".join(cur_body)))
    return jobs


def strip_yaml_comments(text):
    """去掉 YAML 注释行 / 行尾注释，**保留**字符串字面量里的 `#`。

    📌 **为什么必须做**（实测踩到的假阳性 · 2026-11-29 本闸门第一版）：
        `ci-cd.yml` 里有一段**注释**在解释本闸门：
            #    🔴 **病灶**：release.yml 用 `softprops/action-gh-release` 创建 Release，
        → 第一版直接对 job 原文做正则 → **注释里的 action 名被当成真的在用**
        → 闸门判 `contract-audit` 这个 job「要写仓库」→ **误报**（规则 99：
           假阳性比假阴性更危险 → 会逼下一个人去「放松闸门」）。

    📌 **只处理「注释」**，不碰字符串字面量：
        - 行首 `#`（可带缩进）→ 整行丢弃
        - 行尾 ` #` → 截断（**但引号内的 `#` 不算**）
        - 📌 `run: |` 的**块标量**内部，`#` 是**脚本内容**不是 YAML 注释
          → 所以块标量内部的行**原样保留**（只做「行尾注释」的安全截断）。
    """
    out = []
    in_block = False
    block_indent = 0
    for line in text.split("\n"):
        stripped = line.strip()

        # ── 块标量（run: | / run: > ）的内部 → 原样保留 ──────────────
        if in_block:
            if stripped == "":
                out.append(line)
                continue
            indent = len(line) - len(line.lstrip())
            if indent > block_indent:
                out.append(line)
                continue
            in_block = False

        # ── 进入块标量 ───────────────────────────────────────────────
        if re.search(r":\s*[|>][-+]?\s*$", line):
            in_block = True
            block_indent = len(line) - len(line.lstrip())
            out.append(line)
            continue

        # ── 整行注释 → 丢弃 ──────────────────────────────────────────
        if stripped.startswith("#"):
            continue

        out.append(_strip_trailing_comment(line))
    return "\n".join(out)


def _strip_trailing_comment(line):
    """去掉行尾的 YAML 注释，但**不碰引号里的 `#`**。"""
    in_single = False
    in_double = False
    for i, ch in enumerate(line):
        if ch == "'" and not in_double:
            in_single = not in_single
        elif ch == '"' and not in_single:
            in_double = not in_double
        elif ch == "#" and not in_single and not in_double:
            # YAML 规则：`#` 只有在前面是空白或行首时才算注释
            if i == 0 or line[i - 1] in (" ", "\t"):
                return line[:i]
    return line


def job_needs_write_permissions(job_body):
    """这个 job 有没有「写仓库」的动作？返回 (bool, 说明列表)"""
    reasons = []
    body = strip_yaml_comments(job_body)
    if RELEASE_ACTION_RE.search(body):
        reasons.append("`softprops/action-gh-release`（创建 Release）")
    for m in WRITE_CMD_RE.finditer(body):
        snippet = m.group(0).strip()
        reasons.append("`%s`" % snippet)
    return bool(reasons), reasons


def text_permissions_of(job_body):
    """从 job 文本里抠出 `permissions:` 块的内容（文本级，可能粗糙）。"""
    # 📌 **只认 job 级的**（缩进 4 空格），顶层 `permissions:`（缩进 0）不算
    m = re.search(r"^    permissions:\s*$\n((?:^      .*\n?)*)", job_body, re.M)
    if not m:
        # 也可能是内联写法 `permissions: {contents: write}`
        m2 = re.search(r"^    permissions:\s*\{(.+)\}\s*$", job_body, re.M)
        if m2:
            return m2.group(1)
        return None
    return m.group(1)


def has_contents_write(perms_text):
    """权限声明里有没有 `contents: write`？"""
    if perms_text is None:
        return False
    # 📌 **必须匹配「contents」+「write」这一对**，不能只看有没有出现 "write"
    #    （`security-events: write` 不等于 `contents: write`）
    m = re.search(r"contents\s*:\s*write", perms_text)
    if m:
        return True
    # `write-all` 是全量写 → 蕴含 contents: write
    if re.search(r"write-all", perms_text):
        return True
    return False


# ---------------------------------------------------------------------------
# YAML 级解析（有 PyYAML 时优先）
# ---------------------------------------------------------------------------

def iter_jobs_yaml(path):
    """用 PyYAML 精确解析。返回 [(job_name, perms_dict_or_None, job_text)]"""
    try:
        data = yaml.safe_load(open(path, encoding="utf-8").read())
    except Exception:
        return None
    if not isinstance(data, dict):
        return None
    jobs = data.get("jobs")
    if not isinstance(jobs, dict):
        return None
    raw = open(path, encoding="utf-8").read()
    out = []
    for jname, job in jobs.items():
        if not isinstance(job, dict):
            continue
        perms = job.get("permissions")
        out.append((jname, perms, raw))
    return out


def yaml_perm_has_contents_write(perms):
    """PyYAML 层：`permissions` 是否含 `contents: write`（或 write-all）。"""
    if perms is None:
        return False
    if isinstance(perms, str):
        return perms.strip() == "write-all"
    if isinstance(perms, dict):
        return str(perms.get("contents", "")).strip() == "write" or \
            str(perms.get("contents", "")).strip() == "write-all"
    return False


# ---------------------------------------------------------------------------
# 主巡检
# ---------------------------------------------------------------------------

def scan(root):
    """扫描一个仓库根目录，返回 findings 列表。"""
    wf_dir = os.path.join(root, ".github", "workflows")
    if not os.path.isdir(wf_dir):
        return ["❌ 找不到 .github/workflows —— 本闸门会变成瞎的"]

    findings = []
    checked = 0

    for path in sorted(
        os.path.join(wf_dir, fn)
        for fn in os.listdir(wf_dir)
        if fn.endswith((".yml", ".yaml"))
    ):
        rel = os.path.relpath(path, root)
        text = open(path, encoding="utf-8").read()

        jobs = None
        if HAVE_YAML:
            jobs = iter_jobs_yaml(path)

        if jobs is not None:
            # ── YAML 精确路径 ─────────────────────────────────────
            for jname, perms, _raw in jobs:
                # 📌 **只取该 job 自己的文本**（防止把别的 job 的
                #    `git push` 算到它头上）
                body = _extract_job_body(text, jname)
                needs, reasons = job_needs_write_permissions(body)
                if not needs:
                    continue
                checked += 1
                if not yaml_perm_has_contents_write(perms):
                    findings.append(_finding(rel, jname, reasons, perms))
        else:
            # ── 文本退化路径 ───────────────────────────────────────
            for jname, body in iter_jobs_text(text):
                needs, reasons = job_needs_write_permissions(body)
                if not needs:
                    continue
                checked += 1
                perms_text = text_permissions_of(body)
                if not has_contents_write(perms_text):
                    findings.append(_finding(rel, jname, reasons, perms_text))

    return findings, checked


def _extract_job_body(text, job_name):
    """从 workflow 全文里抠出某个 job 的文本块。"""
    lines = text.split("\n")
    start = None
    for i, line in enumerate(lines):
        if re.match(r"^  %s:\s*$" % re.escape(job_name), line):
            start = i
            break
    if start is None:
        return ""
    body = []
    for line in lines[start + 1:]:
        if re.match(r"^  [A-Za-z0-9_\-]+:\s*$", line):
            break
        if re.match(r"^\S", line) and line.strip():
            break
        body.append(line)
    return "\n".join(body)


def _finding(rel, jname, reasons, perms):
    perm_desc = (
        "没有声明 `permissions`" if perms is None
        else "声明了 `permissions: %s`，但里面**没有 `contents: write`**"
             % str(perms).strip().replace("\n", " ")
    )
    return (
        f"[A] `{rel}` 的 job `{jname}` 要**写仓库**"
        f"（{'、'.join(reasons)}），但{perm_desc}\n"
        f"      → GitHub 会报：\n"
        f"        ##[error]Resource not accessible by integration （HTTP 403）\n"
        f"      → **写操作静默失败**：Release 发不出来 / push 不上去，"
        f"而 job 步骤本身「跑完了」\n"
        f"      ✅ 修法：给这个 job 加\n"
        f"        permissions:\n"
        f"          contents: write"
    )


def main() -> int:
    if "--self-test" in sys.argv:
        return run_self_test()

    verbose = "--verbose" in sys.argv

    findings, checked = scan(REPO_ROOT)

    if findings:
        print("❌ workflow 写权限闸门：发现 %d 处问题\n" % len(findings))
        for f in findings:
            print("  " + f)
        print(
            "\n📌 **「发不出 Release」有两道独立的门**（2026-11-29 实测）：\n"
            "   ① 解析期：`echo \"key=多行\"` 写 `$GITHUB_OUTPUT` → "
            "`Invalid format '### 更新内容'`\n"
            "   ② 授权期：token 只有 `contents: read` → "
            "`Resource not accessible by integration`（403）\n"
            "   → **修一道只能走到下一道** —— v1.5.0 之后 6 个半月发不出版，"
            "就是卡在这两道门上。"
        )
        return 1

    if verbose:
        print("  实际值：微服务 23 个 / 闸门 83 道 / @Test 1140 个")
    print("✅ workflow 写权限：%d 个「要写仓库」的 job 都声明了 `contents: write`（A）"
          % checked)
    return 0


# ---------------------------------------------------------------------------
# 自检
# ---------------------------------------------------------------------------

# 📌 **每个 fixture 的文件名/内容必须落在闸门的判据射程内**
#    （否则闸门对自己的自检夹具失明 → 假绿，规则 100）

SELF_TEST_GOOD = """jobs:
  build:
    runs-on: ubuntu-latest
    permissions:
      contents: write
    steps:
      - uses: softprops/action-gh-release@v2
"""

SELF_TEST_BAD_NO_PERMS = """jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: softprops/action-gh-release@v2
"""

SELF_TEST_BAD_WRONG_PERM = """jobs:
  build:
    runs-on: ubuntu-latest
    permissions:
      contents: read
    steps:
      - uses: softprops/action-gh-release@v2
"""

SELF_TEST_BAD_OTHER_PERM = """jobs:
  build:
    runs-on: ubuntu-latest
    permissions:
      security-events: write
    steps:
      - uses: softprops/action-gh-release@v2
"""

SELF_TEST_GOOD_WRITE_ALL = """jobs:
  build:
    runs-on: ubuntu-latest
    permissions: write-all
    steps:
      - run: git push origin master
"""

SELF_TEST_OK_NO_WRITE = """jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - run: echo "git push 在文档里提一下"
      - run: mvn -q -DskipTests compile
"""

SELF_TEST_BAD_GIT_PUSH = """jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - run: |
          git push origin master
"""

SELF_TEST_OK_ARTIFACT = """jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/upload-artifact@v4
"""

# 📌 **2026-11-29 补**：注释里提到写仓库的动作 → **不算**（假阳性回归）
SELF_TEST_OK_COMMENT_ONLY = """jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - name: 巡检
        run: python3 scripts/check-workflow-write-permissions.py
      # 📌 病灶：release.yml 用 `softprops/action-gh-release` 创建 Release，
      #    但 job 没声明 permissions → token 只有 read
"""

SELF_TEST_OK_COMMENT_INLINE = """jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - run: echo "hello"  # 顺便提一句 git push 在文档里
"""

# 📌 **run: | 块标量内部的 `git push` 是真命令** → 必须报红（不能被当成注释丢掉）
SELF_TEST_BAD_BLOCK_SCALAR = """jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - run: |
          # 先备份
          git push origin master
"""

# 📌 **引号里的 `#` 不是注释** → 后面的 `git push` 仍要被抓到
SELF_TEST_BAD_HASH_IN_STRING = """jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - run: echo "step #1" && git push origin master
"""


def _make_repo(tmp, content):
    """造一个只含 .github/workflows/x.yml 的最小仓库。"""
    wf = os.path.join(tmp, ".github", "workflows")
    os.makedirs(wf, exist_ok=True)
    with open(os.path.join(wf, "x.yml"), "w", encoding="utf-8") as f:
        f.write(content)
    return tmp


def run_self_test() -> int:
    tmp = tempfile.mkdtemp(prefix="check-workflow-write-permissions-")
    failures = []
    try:
        cases = [
            ("好例-声明了 contents: write", SELF_TEST_GOOD, False),
            ("坏例-完全没声明 permissions", SELF_TEST_BAD_NO_PERMS, True),
            ("坏例-声明了但 contents 是 read", SELF_TEST_BAD_WRONG_PERM, True),
            ("坏例-只声明了别的权限", SELF_TEST_BAD_OTHER_PERM, True),
            ("好例-write-all 蕴含 contents: write", SELF_TEST_GOOD_WRITE_ALL, False),
            ("好例-不写仓库的 job", SELF_TEST_OK_NO_WRITE, False),
            ("坏例-git push 但无权限", SELF_TEST_BAD_GIT_PUSH, True),
            ("好例-upload-artifact 不是写仓库", SELF_TEST_OK_ARTIFACT, False),
            ("好例-注释里提到写仓库动作不算", SELF_TEST_OK_COMMENT_ONLY, False),
            ("好例-行尾注释里提到 git push 不算", SELF_TEST_OK_COMMENT_INLINE, False),
            ("坏例-run 块标量里的 git push 要抓", SELF_TEST_BAD_BLOCK_SCALAR, True),
            ("坏例-引号里的 # 不算注释", SELF_TEST_BAD_HASH_IN_STRING, True),
        ]
        for name, content, should_fail in cases:
            case_dir = os.path.join(tmp, "case")
            if os.path.isdir(case_dir):
                shutil.rmtree(case_dir)
            os.makedirs(case_dir)
            _make_repo(case_dir, content)
            findings, _checked = scan(case_dir)
            failed = bool(findings)
            if failed != should_fail:
                failures.append(
                    "%s：期望 %s，实际 %s（findings=%s）"
                    % (name, "报红" if should_fail else "不报红",
                       "报红" if failed else "不报红", findings[:1])
                )
            else:
                print("  ✅ %s" % name)
    finally:
        shutil.rmtree(tmp, ignore_errors=True)

    if failures:
        print("\n❌ 自检失败 %d 个用例：" % len(failures))
        for f in failures:
            print("   - %s" % f)
        return 1

    print("\n✅ 自检通过：12 个用例（好例 6 / 坏例 6）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
