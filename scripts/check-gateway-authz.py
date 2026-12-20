#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""网关鉴权闸门（第 91 道）—— 「唯一入口不许敞开」的守门人。

📌 **为什么需要这道闸门**（2026-12-20 实测发现）：

    全仓 23 个服务模块里，**只有 2 个**引了 `spring-boot-starter-security`
    （`erp-user-service` / `erp-tenant-service`），其余 **21 个连认证框架都没有**。
    而网关 `erp-gateway` **没有任何全局鉴权 filter** —— 纯路由转发。

    → 任何能连到网关的人都能**匿名读写**订单 / 财务 / 客户 / 供应商 / 库存 / 仓库。

    📌 已有闸门为什么都抓不到：
      · `check-account-authz.py` 的 C5 只查「**引了 starter 的服务**兜底是不是 authenticated」
        → 没引 starter 的 21 个服务**不在它的判据范围内**，缺口被登记在 `PENDING` 白名单里
        （白名单「只许变短不许变长」= 承认它是个已知缺口，但**没有闸门逼着它收窄**）。
      · `check-jwt-secret-runtime.py` 查的是「密钥运行时是不是随机的」，不是「有没有人验」。
      · `check-gateway-deploy-coverage.py` / `check-gateway-strip.py` 查路由和部署，不查鉴权。

    → **「引了安全框架」和「真的挡住了人」是两件事** —— 这道闸门查后者。

📌 **本闸门查四件事**：

| 断言 | 内容 |
|---|---|
| **C1** | 网关必须有 `GlobalFilter` 实现，且**真的调用了验签**（不许建了 filter 却没验） |
| **C2** | 网关的 `jwt.secret` **不许带默认值**（`${JWT_SECRET:xxx}` → 缺变量时带着已知密钥上线） |
| **C3** | 网关白名单**不许包含业务路径**（订单/财务/客户/供应商/库存/仓库/采购/报表…） |
| **C4** | 白名单里的**登录/注册路径必须真实存在**（否则「放行了但那个接口其实不在」= 假白名单） |

📌 **C3 的判据方向**：白名单是**人工维护**的，必然会漏。
    所以判据不是「白名单够不够全」，而是「**白名单有没有把不该放行的放进去了**」——
    宁可漏报（业务路径没进白名单 → 被默认拒绝 → 看得见的 401），
    也不要误报（把业务路径标成危险 → 逼人放松闸门，规则 99）。

用法：
    python3 scripts/check-gateway-authz.py           # 巡检（有问题 → exit 1）
    python3 scripts/check-gateway-authz.py --verbose # 打印每处判定细节
"""

from __future__ import annotations

import glob
import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
GATEWAY = "erp-gateway"
GATEWAY_JAVA = os.path.join(REPO_ROOT, GATEWAY, "src", "main", "java")
GATEWAY_RES = os.path.join(REPO_ROOT, GATEWAY, "src", "main", "resources")

# ── 业务路径前缀：白名单里出现这些 = 业务接口匿名可读写 ──────────────
# 📌 判据锚在**网关收到的原始路径**（带 /api 前缀），不是后端 controller 路径。
BUSINESS_PREFIXES = (
    "/api/order", "/api/finance", "/api/customer", "/api/supplier",
    "/api/inventory", "/api/warehouse", "/api/purchase", "/api/report",
    "/api/product", "/api/platform", "/api/user", "/api/role",
    "/api/permission", "/api/department", "/api/tenant",
    "/api/ai", "/api/analytics", "/api/social", "/api/description",
    "/api/pricing", "/api/inventory-prediction", "/api/logistics",
    "/api/v1/anomaly", "/api/v1/recommend", "/api/v1/pricing",
    "/api/v1/analytics", "/api/v1/inventory-prediction",
)

# ── 登录/注册类路径：白名单里出现这些是**合法**的 ────────────────────
AUTH_PATH_RE = re.compile(r"^/api/(?:v1/)?auth/(?:login|register|refresh|logout)$")


def read(path: str) -> str:
    try:
        with open(path, encoding="utf-8") as f:
            return f.read()
    except OSError:
        return ""


def strip_java_comments(text: str) -> str:
    """剥掉 Java 注释但**保留行号**（用空格替换，不能删行）。

    📌 必须剥：修复说明的 Javadoc 里就写着「修复前没有鉴权 filter」，
    不剥的话正则会命中注释里的旧写法 → 假红（规则 118）。
    📌 必须保留行号：删行会让报错行号全部偏移 → 下一个人去错的地方查。
    """
    def blank(m):
        return re.sub(r"[^\n]", " ", m.group(0))

    text = re.sub(r"/\*.*?\*/", blank, text, flags=re.S)
    text = re.sub(r"^\s*//.*$", blank, text, flags=re.M)
    return text


def strip_yaml_comments(text: str) -> str:
    """剥掉 YAML 整行注释（保留行号）。"""
    return "\n".join("" if ln.lstrip().startswith("#") else ln for ln in text.split("\n"))


def java_files() -> list[str]:
    return [p for p in glob.glob(os.path.join(GATEWAY_JAVA, "**", "*.java"), recursive=True)
            if "/target/" not in p]


def main() -> int:
    verbose = "--verbose" in sys.argv
    findings: list[str] = []

    if not os.path.isdir(GATEWAY_JAVA):
        print(f"❌ 找不到 {GATEWAY_JAVA} —— 网关源码目录不见了？本闸门会变成瞎的")
        return 1

    sources = {p: read(p) for p in java_files()}
    if not sources:
        print(f"❌ {GATEWAY_JAVA} 下没有 .java 文件 —— 本闸门无法工作")
        return 1

    # ── C1：必须有 GlobalFilter 实现，且真的验签 ────────────────────
    filter_files = []
    for path, raw in sources.items():
        code = strip_java_comments(raw)
        if re.search(r"implements\s+[^{]*\bGlobalFilter\b", code):
            filter_files.append((path, code))

    if not filter_files:
        findings.append(
            "C1: 网关**没有任何 `GlobalFilter` 实现** → 网关只做路由转发，"
            "21 个没引 security starter 的服务**匿名可读写**"
        )
    else:
        verifying = False
        for path, code in filter_files:
            rel = os.path.relpath(path, REPO_ROOT)
            # 「真的验签」= 调了 verify / parseSignedClaims，而不是只读 header
            calls_verify = bool(re.search(r"\b(?:verify|parseSignedClaims)\s*\(", code))
            # 「默认拒绝」= 有 401 分支
            has_401 = bool(re.search(r"UNAUTHORIZED|setStatusCode\s*\(\s*HttpStatus\.UNAUTHORIZED", code))
            if calls_verify and has_401:
                verifying = True
                if verbose:
                    print(f"   ✅ {rel}: GlobalFilter + 验签 + 401 拒绝")
            else:
                findings.append(
                    f"C1: `{rel}` 实现了 `GlobalFilter`，但"
                    f"{'没调用验签方法' if not calls_verify else ''}"
                    f"{'没返回 401' if not has_401 else ''}"
                    f" → 过滤器形同虚设（建了 filter ≠ 挡住了人）"
                )
        if not verifying and not findings:
            findings.append("C1: 网关的 GlobalFilter 里找不到「验签 + 401 拒绝」")

    # ── C2：网关 jwt.secret 不许带默认值 ───────────────────────────
    yml_paths = sorted(glob.glob(os.path.join(GATEWAY_RES, "application*.yml")))
    if not yml_paths:
        findings.append(f"C2: 找不到 {GATEWAY}/src/main/resources/application*.yml")
    for yml in yml_paths:
        rel = os.path.relpath(yml, REPO_ROOT)
        text = strip_yaml_comments(read(yml))
        # 找到 jwt.secret 的值
        for m in re.finditer(r"^\s*secret\s*:\s*(\S.*)$", text, re.M):
            value = m.group(1).strip()
            # 只有紧跟在 jwt: 段下面的才算（网关只有一个 secret，风险低，直接判）
            default_m = re.match(r"\$\{JWT_SECRET\s*:\s*([^}]*)\}", value)
            if default_m:
                findings.append(
                    f"C2: `{rel}` 的 jwt.secret 写了默认值 `${{JWT_SECRET:{default_m.group(1)}}}` → "
                    f"缺环境变量时**带着已知密钥上线** → 任何拿到仓库的人都能伪造 token"
                )
        # 网关必须真的声明了 jwt.secret（否则 JwtTokenVerifier 启动就炸）
        if not re.search(r"^\s*jwt\s*:\s*$", text, re.M):
            findings.append(f"C2: `{rel}` 里没有 `jwt:` 配置段 → 网关读不到密钥，启动即失败")
        elif not re.search(r"^\s*secret\s*:\s*\$\{JWT_SECRET\}", text, re.M):
            findings.append(
                f"C2: `{rel}` 的 `jwt.secret` 不是 `${{JWT_SECRET}}`（无默认值形式）"
                f" → 要么硬编码了密钥，要么写了默认值"
            )

    # ── C3：白名单不许包含业务路径 ─────────────────────────────────
    public_paths: list[str] = []
    for yml in yml_paths:
        text = strip_yaml_comments(read(yml))
        in_public = False
        for line in text.split("\n"):
            if re.match(r"^\s*public-paths\s*:\s*$", line):
                in_public = True
                continue
            if in_public:
                item = re.match(r"^\s*-\s*(\S+)\s*$", line)
                if item:
                    public_paths.append(item.group(1))
                    continue
                # 缩进回到 public-paths 之外 → 段结束
                if line.strip() and not re.match(r"^\s*-\s", line):
                    in_public = False

    if not public_paths:
        findings.append(
            "C3: 网关配置里找不到 `erp.gateway.security.public-paths` 白名单 → "
            "要么没启用鉴权，要么白名单写在了别处（本闸门看不见 = 盲区）"
        )

    for p in public_paths:
        base = p.rstrip("*").rstrip("/")
        for prefix in BUSINESS_PREFIXES:
            if base == prefix or base.startswith(prefix + "/"):
                findings.append(
                    f"C3: 白名单里的 `{p}` 是**业务路径**（匹配 `{prefix}`）→ "
                    f"该模块的所有接口**匿名可读写**（订单/财务/客户/供应商/库存…）"
                )
                break

    # ── C4：必须匿名的登录/注册/刷新端点，其**网关侧路径**必须都在白名单里 ──
    # 📌 **第一版判据是错的**（反向验证抓到的假绿）：原来只查「白名单里**有没有** auth 路径」
    #    → 把白名单里的登录路径**全删掉**（= 没人能登录 = 全线不可用）→ 闸门**仍然绿**。
    #    ✅ 现在改成反向：**从 controller 出发**，找出真实存在的登录/注册/刷新端点，
    #       推导它的**网关侧路径**（按路由的 StripPrefix / RewritePath 反推），
    #       要求它必须在白名单里。
    #    📌 判据锚在**代码实际怎么写**（规则 55），不是「配置里看起来有没有」。
    # 📌 **判据必须锚在 auth 段**（反向验证发现的误报）：
    #    第一版写的是 `/(?:login|register|refresh)$` → 把
    #    `erp-product-recommendation-service` 的 `/api/v1/recommend/refresh`（**推荐结果刷新**，
    #    不是 token 刷新）也当成了「必须匿名」→ 假红。
    #    ✅ 现在要求路径里**有 `/auth/` 段**且末段是 login/register/refresh。
    MUST_BE_ANONYMOUS = re.compile(r"/auth/(?:login|register|refresh)$", re.I)

    # 收集所有 controller 的 (模块, 完整端点路径)
    endpoints: list[tuple[str, str]] = []
    for module in sorted(os.listdir(REPO_ROOT)):
        if not module.startswith("erp-") or not os.path.isdir(os.path.join(REPO_ROOT, module)):
            continue
        for ctl in glob.glob(os.path.join(REPO_ROOT, module, "src", "main", "java",
                                         "**", "*Controller.java"), recursive=True):
            if "/target/" in ctl:
                continue
            code = strip_java_comments(read(ctl))
            cls = re.search(r'@RequestMapping\s*\(\s*"([^"]+)"', code)
            base = cls.group(1) if cls else ""
            for m in re.finditer(r'@(?:Get|Post|Put|Delete|Patch)Mapping\s*\(\s*"([^"]*)"', code):
                full = (base.rstrip("/") + "/" + m.group(1).lstrip("/")).replace("//", "/")
                if MUST_BE_ANONYMOUS.search(full):
                    endpoints.append((module, full))

    # 解析网关路由：(uri 服务名, Path pattern, StripPrefix, 是否 RewritePath)
    routes: list[tuple[str, str, int, bool]] = []
    for yml in yml_paths:
        text = strip_yaml_comments(read(yml))
        cur_uri = cur_path = None
        cur_strip, cur_rewrite = 0, False
        for line in text.split("\n"):
            if re.match(r"^\s*-\s*id\s*:", line):
                if cur_uri and cur_path:
                    routes.append((cur_uri, cur_path, cur_strip, cur_rewrite))
                cur_uri = cur_path = None
                cur_strip, cur_rewrite = 0, False
                continue
            m = re.match(r"^\s*uri\s*:\s*lb://(\S+)", line)
            if m:
                cur_uri = m.group(1)
                continue
            m = re.match(r"^\s*-\s*Path=(\S+)", line)
            if m:
                cur_path = m.group(1).split(",")[0].strip()
                continue
            m = re.match(r"^\s*-\s*StripPrefix=(\d+)", line)
            if m:
                cur_strip = int(m.group(1))
                continue
            if re.match(r"^\s*-\s*RewritePath=", line):
                cur_rewrite = True
        if cur_uri and cur_path:
            routes.append((cur_uri, cur_path, cur_strip, cur_rewrite))

    def static_prefix(pattern: str) -> str:
        """`/api/auth/**` → `/api/auth`（去掉通配段）"""
        return pattern.split("*")[0].rstrip("/")

    def route_covers(pattern: str, strip: int, backend: str) -> bool:
        """这条路由能不能把后端路径暴露出来。

        📌 StripPrefix=N 的语义：网关路径剥掉前 N 段 == 后端路径。
           所以「后端路径的前 len(网关静态段)-N 段」必须等于「网关静态段去掉前 N 段」。
        """
        gw_static = [x for x in static_prefix(pattern).split("/") if x]
        be_segs = [x for x in backend.split("/") if x]
        if strip == 0:
            # 原样转发：网关静态段必须是后端路径的前缀
            return be_segs[:len(gw_static)] == gw_static
        tail = gw_static[strip:]
        if not tail:
            return True          # 通配吃一切（StripPrefix 剥完静态段为空）
        return be_segs[:len(tail)] == tail

    def gateway_side_path(pattern: str, strip: int, backend: str) -> str:
        """由后端路径 + 路由改写规则反推网关收到的原始路径。"""
        if strip == 0:
            return backend
        be_segs = [x for x in backend.split("/") if x]
        return static_prefix(pattern) + "/" + "/".join(be_segs[strip:])

    for module, backend in sorted(set(endpoints)):
        # 找到指向该服务的路由，推导网关侧路径
        candidates = []
        for uri, pattern, strip, rewrite in routes:
            if uri != module:
                continue
            if rewrite:
                continue          # 保守：RewritePath 无法可靠反推，不猜
            if not route_covers(pattern, strip, backend):
                continue
            candidates.append(gateway_side_path(pattern, strip, backend))
        if not candidates:
            if verbose:
                print(f"     · {module} {backend}: 没有可反推的网关路由（跳过）")
            continue
        for gw_path in candidates:
            if gw_path in public_paths:
                if verbose:
                    print(f"     ✅ {module} {backend} → {gw_path}（已在白名单）")
                continue
            findings.append(
                f"C4: `{module}` 的 `{backend}` **必须匿名**（登录/注册/刷新），"
                f"但它的网关侧路径 `{gw_path}` **不在白名单里** → "
                f"**没人能登录 = 全线不可用**"
            )

    # ── 报告 ────────────────────────────────────────────────────────
    print("📋 巡检「网关鉴权」")
    print(f"ℹ️  网关 GlobalFilter 实现：{len(filter_files)} 个")
    print(f"ℹ️  白名单路径：{len(public_paths)} 条")
    if verbose:
        for p in public_paths:
            print(f"     · {p}")

    if findings:
        print(f"\n❌ 发现 {len(findings)} 处网关鉴权问题：")
        for f in findings:
            print(f"   {f}")
        print("\n✅ 修法：")
        print("   ① 网关必须有 GlobalFilter：白名单放行，其余默认 401（默认拒绝）")
        print("   ② `jwt.secret: ${JWT_SECRET}` —— 不带默认值，缺变量就启动失败")
        print("   ③ 白名单只放登录/注册/健康检查/接口文档，**不许放业务路径**")
        return 1

    print("\n✅ 网关：全局 JWT 鉴权在位、白名单不含业务路径、密钥无默认值")
    return 0


if __name__ == "__main__":
    sys.exit(main())
