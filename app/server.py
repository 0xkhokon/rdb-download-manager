"""Local listener for the browser extension (Download Manager v1).

Listens ONLY on 127.0.0.1:8765, i.e. on this PC, never on the network.
The browser extension POSTs a detected video/file URL here and the app
adds it to the download queue.

  GET  /ping  -> {"ok": true}
  POST /add   -> {"url": "...", "video_url": "..."}  -> {"ok": true}
                 "video_url" is optional: a direct file link the page
                 already exposed (e.g. a Facebook CDN mp4 link). When
                 present and it looks like a direct file, it is used
                 as the download URL instead of the page URL.
"""

import json
import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

HOST = "127.0.0.1"
PORT = 8765


def make_server(on_add):
    class Handler(BaseHTTPRequestHandler):
        def log_message(self, *args):  # keep the console quiet
            pass

        def _send_json(self, code, obj):
            body = json.dumps(obj).encode("utf-8")
            self.send_response(code)
            self.send_header("Content-Type", "application/json")
            self.send_header("Access-Control-Allow-Origin", "*")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)

        def do_OPTIONS(self):
            self.send_response(204)
            self.send_header("Access-Control-Allow-Origin", "*")
            self.send_header("Access-Control-Allow-Methods", "POST, GET, OPTIONS")
            self.send_header("Access-Control-Allow-Headers", "Content-Type")
            self.send_header("Content-Length", "0")
            self.end_headers()

        def do_GET(self):
            if self.path.rstrip("/") in ("", "/ping"):
                self._send_json(200, {"ok": True, "app": "DownloadManager", "version": "1.0"})
            else:
                self._send_json(404, {"ok": False, "error": "not found"})

        def do_POST(self):
            if self.path.rstrip("/") != "/add":
                self._send_json(404, {"ok": False, "error": "not found"})
                return
            try:
                length = int(self.headers.get("Content-Length") or 0)
                data = json.loads(self.rfile.read(length) or b"{}")
            except Exception:
                self._send_json(400, {"ok": False, "error": "bad json"})
                return
            url = (data.get("url") or "").strip()
            video_url = (data.get("video_url") or "").strip()
            if not url and not video_url:
                self._send_json(400, {"ok": False, "error": "no url"})
                return
            try:
                on_add(url, video_url)
            except Exception as exc:  # noqa: BLE001 - reported to the extension
                self._send_json(500, {"ok": False, "error": str(exc)})
                return
            self._send_json(200, {"ok": True})

    return ThreadingHTTPServer((HOST, PORT), Handler)


def start_server(on_add):
    """Start the listener in a background thread. Returns server or None."""
    try:
        server = make_server(on_add)
    except OSError:
        return None  # port already in use (another copy of the app?)
    thread = threading.Thread(target=server.serve_forever, daemon=True)
    thread.start()
    return server
