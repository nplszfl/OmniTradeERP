#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Serve erp-web/dist AND proxy /api -> live gateway, so a headless browser can
render the real SPA with real backend data.

Why: vite's dev server proxies /api to :8080, but we need a *production* build
served over http for screenshots. A plain `python -m http.server` cannot proxy.
"""
import http.server
import json
import os
import socketserver
import urllib.error
import urllib.request

DIST = os.path.expanduser("~/OmniTradeERP/erp-web/dist")
GATEWAY = "http://localhost:8080"
PORT = 18000

MIME = {
    ".html": "text/html; charset=utf-8",
    ".js": "application/javascript; charset=utf-8",
    ".css": "text/css; charset=utf-8",
    ".png": "image/png",
    ".jpg": "image/jpeg",
    ".gif": "image/gif",
    ".svg": "image/svg+xml",
    ".json": "application/json; charset=utf-8",
    ".woff": "font/woff",
    ".woff2": "font/woff2",
    ".ttf": "font/ttf",
}


class Handler(http.server.SimpleHTTPRequestHandler):
    def __init__(self, *a, **kw):
        super().__init__(*a, directory=DIST, **kw)

    def log_message(self, *a):  # silence
        pass

    def _proxy(self):
        length = int(self.headers.get("Content-Length") or 0)
        body = self.rfile.read(length) if length else None
        url = GATEWAY + self.path
        headers = {}
        ct = self.headers.get("Content-Type")
        if ct:
            headers["Content-Type"] = ct
        auth = self.headers.get("Authorization")
        if auth:
            headers["Authorization"] = auth
        req = urllib.request.Request(url, data=body, headers=headers, method=self.command)
        try:
            with urllib.request.urlopen(req, timeout=20) as resp:
                data = resp.read()
                self.send_response(resp.status)
                self.send_header("Content-Type",
                                 resp.headers.get("Content-Type", "application/json"))
                self.send_header("Content-Length", str(len(data)))
                self.end_headers()
                self.wfile.write(data)
        except urllib.error.HTTPError as e:
            data = e.read()
            self.send_response(e.code)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(data)))
            self.end_headers()
            self.wfile.write(data)
        except Exception as e:
            data = json.dumps({"code": 500, "message": str(e)}).encode()
            self.send_response(500)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(data)))
            self.end_headers()
            self.wfile.write(data)

    def do_GET(self):
        if self.path.startswith("/api/"):
            return self._proxy()
        path = self.path.split("?")[0]
        fs = os.path.join(DIST, path.lstrip("/"))
        if path != "/" and not os.path.exists(fs):
            # SPA history-mode fallback -> serve index.html
            fs = os.path.join(DIST, "index.html")
        if os.path.isdir(fs):
            fs = os.path.join(fs, "index.html")
        ext = os.path.splitext(fs)[1].lower()
        try:
            with open(fs, "rb") as f:
                data = f.read()
        except OSError:
            self.send_error(404)
            return
        self.send_response(200)
        self.send_header("Content-Type", MIME.get(ext, "application/octet-stream"))
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    do_POST = do_GET
    do_PUT = do_GET
    do_DELETE = do_GET


class Server(socketserver.ThreadingTCPServer):
    allow_reuse_address = True
    daemon_threads = True


if __name__ == "__main__":
    with Server(("127.0.0.1", PORT), Handler) as httpd:
        print("serving %s on %d (api -> %s)" % (DIST, PORT, GATEWAY))
        httpd.serve_forever()
