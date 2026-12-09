#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""用 Edge 的 CDP（DevTools Protocol）给 OmniTradeERP 前端**登录后**的真实页面截图。

为什么需要 CDP 而不是 `edge --screenshot`：
  `--screenshot` 只能截**匿名**页面 → 登录页能截，但**登录后的看板截不到**。
  而访客最想看的就是「登录后长什么样」—— 那才是产品本体。
  → CDP 可以：① 先 `Page.navigate` 到 /login ② `Runtime.evaluate` 写 `localStorage.token`
    ③ 再导航到目标页 ④ 等接口回来 ⑤ `Page.captureScreenshot`。

为什么用系统 Edge 而不是 puppeteer：
  本机**没有** Chrome/Chromium，但有 `/Applications/Microsoft Edge.app`（Chromium 158）；
  Docker Hub 不通（`registry-1.docker.io` → 000）→ 拉不到浏览器镜像 → 装不了 puppeteer 的浏览器内核。
  → 直接用 Edge 自带的 `--remote-debugging-port` + 标准 WebSocket 协议（**零第三方依赖**）。

📌 **诚实第一**：截图里的数据是**种子数据**（`database/seed-data.sql` 里的 admin/ops001 等
   测试账号），不是生产数据 —— 脚本会先登录再截，绝不伪造界面元素。

用法：
    /usr/bin/python3 scripts/take-screenshots.py --out docs/images
    /usr/bin/python3 scripts/take-screenshots.py --out docs/images --only dashboard
"""
import argparse
import base64
import json
import os
import socket
import subprocess
import sys
import time
import urllib.request

try:
    import ssl
    from urllib.parse import urlparse
except Exception:
    ssl = None

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DIST = os.path.join(REPO_ROOT, "erp-web", "dist")
PORT = 18000
BASE = "http://localhost:%d" % PORT
CDP_PORT = 9333
GATEWAY = "http://localhost:8080"
PY = "/usr/bin/python3"

EDGE_CANDIDATES = [
    "/Applications/Microsoft Edge.app/Contents/MacOS/Microsoft Edge",
    "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
    "/Applications/Chromium.app/Contents/MacOS/Chromium",
]

# 📌 **截图清单** —— 每一张都必须对应一个**访客真正关心**的问题：
#   1. 「这东西长什么样」      → 登录页
#   2. 「登录进去是什么」      → 数据看板
#   3. 「订单/商品真能管」    → 订单列表 / 商品列表
#   4. 「AI 能力真接了吗」    → AI 助手页
# 📌 **不截含手机号/邮箱的页面**（客户列表 seed 数据带 `+86-136-...`）→ 不放进公开仓库。
SHOTS = [
    ("login", "/login", "登录页", False),
    ("dashboard", "/dashboard", "数据看板", True),
    ("order", "/order", "订单管理", True),
    ("product", "/product", "商品管理", True),
    ("ai-assistant", "/ai/assistant", "AI 客服助手", True),
]

# 演示账号 —— 来自 `database/seed-data.sql` 的种子数据（公开文档里已经写过密码）
DEMO_USER = "admin"
DEMO_PASS = "admin123"


def find_browser():
    for p in EDGE_CANDIDATES:
        if os.path.exists(p):
            return p
    from shutil import which
    for name in ("microsoft-edge", "google-chrome", "chromium", "chromium-browser"):
        p = which(name)
        if p:
            return p
    return None


def http_json(url, timeout=8):
    with urllib.request.urlopen(url, timeout=timeout) as r:
        return json.loads(r.read().decode("utf-8", "replace"))


def wait_port(port, host="127.0.0.1", deadline=25):
    end = time.time() + deadline
    while time.time() < end:
        try:
            s = socket.create_connection((host, port), timeout=1)
            s.close()
            return True
        except OSError:
            time.sleep(0.3)
    return False


# ── 极简 WebSocket 客户端（只为了发 CDP 命令，不引第三方依赖）───────────────
class WS:
    def __init__(self, url):
        u = urlparse(url)
        self.host, self.port = u.hostname, u.port or 80
        self.path = u.path + (("?" + u.query) if u.query else "")
        self.sock = socket.create_connection((self.host, self.port), timeout=30)
        self.sock.settimeout(30)
        key = base64.b64encode(os.urandom(16)).decode()
        req = ("GET %s HTTP/1.1\r\nHost: %s:%d\r\nUpgrade: websocket\r\n"
               "Connection: Upgrade\r\nSec-WebSocket-Key: %s\r\n"
               "Sec-WebSocket-Version: 13\r\n\r\n"
               % (self.path, self.host, self.port, key))
        self.sock.sendall(req.encode())
        buf = b""
        while b"\r\n\r\n" not in buf:
            chunk = self.sock.recv(4096)
            if not chunk:
                raise RuntimeError("WebSocket 握手失败")
            buf += chunk
        if b"101" not in buf.split(b"\r\n", 1)[0]:
            raise RuntimeError("WebSocket 握手被拒: %s" % buf[:120])

    def _send(self, data: bytes, opcode=0x1):
        mask = os.urandom(4)
        n = len(data)
        hdr = bytes([0x80 | opcode])
        if n < 126:
            hdr += bytes([0x80 | n])
        elif n < 65536:
            hdr += bytes([0x80 | 126]) + n.to_bytes(2, "big")
        else:
            hdr += bytes([0x80 | 127]) + n.to_bytes(8, "big")
        masked = bytes(b ^ mask[i % 4] for i, b in enumerate(data))
        self.sock.sendall(hdr + mask + masked)

    def send(self, obj):
        self._send(json.dumps(obj).encode("utf-8"))

    def _recv_exact(self, n):
        buf = b""
        while len(buf) < n:
            chunk = self.sock.recv(n - len(buf))
            if not chunk:
                raise RuntimeError("WebSocket 连接断开")
            buf += chunk
        return buf

    def recv(self):
        while True:
            b1, b2 = self._recv_exact(2)
            opcode = b1 & 0x0F
            ln = b2 & 0x7F
            if ln == 126:
                ln = int.from_bytes(self._recv_exact(2), "big")
            elif ln == 127:
                ln = int.from_bytes(self._recv_exact(8), "big")
            payload = self._recv_exact(ln)
            if opcode == 0x1:
                return json.loads(payload.decode("utf-8", "replace"))
            if opcode == 0x8:
                raise RuntimeError("WebSocket 被关闭")

    def close(self):
        try:
            self.sock.close()
        except Exception:
            pass


class CDP:
    def __init__(self, ws_url):
        self.ws = WS(ws_url)
        self.id = 0

    def call(self, method, params=None, timeout=30):
        self.id += 1
        mid = self.id
        self.ws.send({"id": mid, "method": method, "params": params or {}})
        end = time.time() + timeout
        while time.time() < end:
            msg = self.ws.recv()
            if msg.get("id") == mid:
                if "error" in msg:
                    raise RuntimeError("%s -> %s" % (method, msg["error"]))
                return msg.get("result", {})
        raise TimeoutError("%s 超时" % method)

    def eval(self, expr):
        r = self.call("Runtime.evaluate", {
            "expression": expr, "returnByValue": True, "awaitPromise": True})
        return r.get("result", {}).get("value")

    def close(self):
        self.ws.close()


def start_server():
    serve_py = os.path.join(REPO_ROOT, "scripts", "serve-screenshots.py")
    if not os.path.exists(serve_py):
        return None
    try:
        with urllib.request.urlopen(BASE + "/", timeout=3) as r:
            if r.status == 200:
                return None
    except Exception:
        pass
    return subprocess.Popen([PY, serve_py], stdout=subprocess.DEVNULL,
                            stderr=subprocess.DEVNULL)


def start_browser(browser):
    profile = "/tmp/omnitrade-shot-profile"
    subprocess.run(["rm", "-rf", profile], stdout=subprocess.DEVNULL,
                   stderr=subprocess.DEVNULL)
    proc = subprocess.Popen(
        [browser, "--headless=new", "--disable-gpu", "--no-sandbox",
         "--hide-scrollbars", "--force-device-scale-factor=2",
         "--window-size=1440,900", "--remote-debugging-port=%d" % CDP_PORT,
         "--user-data-dir=%s" % profile, "about:blank"],
        stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    if not wait_port(CDP_PORT):
        proc.kill()
        raise RuntimeError("Edge CDP 端口没起来")
    return proc


def login_token():
    """走**真实登录接口**拿 token（不是伪造）。"""
    body = json.dumps({"username": DEMO_USER, "password": DEMO_PASS}).encode()
    r = urllib.request.Request(GATEWAY + "/api/auth/login", data=body,
                               headers={"Content-Type": "application/json"},
                               method="POST")
    with urllib.request.urlopen(r, timeout=15) as resp:
        data = json.loads(resp.read().decode("utf-8", "replace"))
    token = data["data"]["token"]
    user = data["data"].get("userInfo", {})
    return token, user


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", default=os.path.join(REPO_ROOT, "docs", "images"))
    ap.add_argument("--only", default=None)
    ap.add_argument("--keep-auth", action="store_true",
                    help="同时截需要登录的页面（默认截）")
    args = ap.parse_args()

    browser = find_browser()
    if not browser:
        print("❌ 找不到浏览器（Edge / Chrome / Chromium 都没装）")
        return 2
    if not os.path.isdir(DIST):
        print("❌ 没有前端构建产物：%s\n   先跑：cd erp-web && npm ci && npm run build" % DIST)
        return 2

    os.makedirs(args.out, exist_ok=True)
    srv = start_server()
    bproc = start_browser(browser)
    cdp = None
    made = []
    try:
        time.sleep(1.5)
        targets = http_json("http://localhost:%d/json/list" % CDP_PORT)
        pages = [t for t in targets if t.get("type") == "page"
                 and t.get("webSocketDebuggerUrl")]
        if not pages:
            raise RuntimeError("没有可用的 CDP page target")
        cdp = CDP(pages[0]["webSocketDebuggerUrl"])
        cdp.call("Page.enable")
        cdp.call("Runtime.enable")
        cdp.call("Emulation.setDeviceMetricsOverride", {
            "width": 1440, "height": 900, "deviceScaleFactor": 2, "mobile": False})

        # ① 先登录（真实接口）→ 拿 token + userInfo
        try:
            token, user = login_token()
            print("✅ 登录成功（%s / %s）" % (DEMO_USER, DEMO_PASS))
        except Exception as e:
            print("⚠️  登录失败（%s）→ 只截登录页" % e)
            token, user = None, None

        shots = [s for s in SHOTS if args.only is None or s[0] == args.only]

        for key, route, title, needs_auth in shots:
            if needs_auth and not token:
                print("⏭️  %-12s 跳过（无 token）" % key)
                continue
            try:
                # ② 导航到目标页
                cdp.call("Page.navigate", {"url": BASE + route})
                time.sleep(1.0)
                # ③ 注入 token（仅登录后页面需要）
                if needs_auth:
                    cdp.eval(
                        "localStorage.setItem('token', %s);"
                        "localStorage.setItem('userInfo', %s);"
                        "location.href = %s; true"
                        % (json.dumps(token), json.dumps(json.dumps(user, ensure_ascii=False)),
                           json.dumps(BASE + route)))
                    time.sleep(3.5)
                else:
                    time.sleep(2.0)
                # ④ 等接口数据渲染（图表/表格是异步的）
                time.sleep(2.5)

                # ⑤ 截图
                res = cdp.call("Page.captureScreenshot", {"format": "png",
                                                         "captureBeyondViewport": False})
                png = base64.b64decode(res["data"])
                target = os.path.join(args.out, "%s.png" % key)
                with open(target, "wb") as f:
                    f.write(png)
                if len(png) > 5000:
                    made.append((key, title, target, len(png)))
                    print("✅ %-12s %-12s %s (%d KB)"
                          % (key, title, os.path.relpath(target, REPO_ROOT), len(png) // 1024))
                else:
                    print("❌ %-12s 截图过小（%d bytes）" % (key, len(png)))
            except Exception as e:
                print("❌ %-12s 失败：%s" % (key, e))
    finally:
        if cdp:
            cdp.close()
        bproc.terminate()
        try:
            bproc.wait(timeout=5)
        except Exception:
            bproc.kill()
        if srv:
            srv.terminate()
            try:
                srv.wait(timeout=5)
            except Exception:
                srv.kill()

    if not made:
        print("❌ 一张都没截出来")
        return 1
    print("\n✅ 共 %d 张截图 → %s" % (len(made), os.path.relpath(args.out, REPO_ROOT)))
    return 0


if __name__ == "__main__":
    sys.exit(main())
