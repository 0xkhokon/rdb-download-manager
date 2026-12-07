"""HTTP download engine for Download Manager v1.

Standard library only (urllib) so the app has no hard dependency
for plain file downloads. yt-dlp is only needed for YouTube/Facebook.

Features:
  - Pause / Resume using the HTTP Range header. A partially downloaded
    file is kept as "<name>.part" and resumed from where it stopped.
  - Progress callback: downloaded bytes, total bytes, speed (bytes/sec),
    ETA in seconds. Called from the download thread, so the UI must
    marshal it back to the main thread (main.py does this with after()).
  - Clean filename from Content-Disposition or from the URL.
"""

import os
import re
import threading
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

CHUNK = 1024 * 64  # 64 KB reads


def clean_filename(name: str) -> str:
    """Strip characters Windows does not allow in a file name."""
    name = urllib.parse.unquote(name or "download")
    name = re.sub(r'[<>:"/\\|?*\x00-\x1f]', "_", name).strip(" .")
    return name or "download"


def filename_from_url(url: str, headers=None) -> str:
    """Best-guess filename: Content-Disposition first, then the URL path."""
    headers = headers or {}
    cd = headers.get("Content-Disposition") or headers.get("content-disposition") or ""
    m = re.search(r'filename\*?=(?:UTF-8\'\')?"?([^";\r\n]+)"?', cd)
    if m:
        return clean_filename(m.group(1))
    path = urllib.parse.urlparse(url).path.rstrip("/")
    base = os.path.basename(path)
    return clean_filename(base) if base else "download"


def format_size(n) -> str:
    if n is None:
        return "?"
    n = float(n)
    for unit in ("B", "KB", "MB", "GB"):
        if n < 1024 or unit == "GB":
            return f"{n:.1f} {unit}" if unit != "B" else f"{int(n)} B"
        n /= 1024
    return f"{n:.1f} GB"


def format_time(seconds) -> str:
    if seconds is None or seconds != seconds or seconds == float("inf"):
        return "--:--"
    seconds = int(seconds)
    h, rem = divmod(seconds, 3600)
    m, s = divmod(rem, 60)
    return f"{h}:{m:02d}:{s:02d}" if h else f"{m:02d}:{s:02d}"


class DownloadTask:
    """One download. Runs in its own thread."""

    def __init__(self, url, dest_path, on_progress=None, on_done=None):
        self.url = url
        self.dest_path = Path(dest_path)
        self.part_path = self.dest_path.with_name(self.dest_path.name + ".part")
        self.on_progress = on_progress  # fn(task)
        self.on_done = on_done          # fn(task, error_or_None)
        self.filename = self.dest_path.name
        self.total = None
        self.downloaded = 0
        self.speed = 0.0
        self.status = "Queued"          # Queued/Downloading/Paused/Completed/Error/Cancelled
        self.error = None
        self._pause = threading.Event()   # set = paused
        self._stop = threading.Event()    # set = cancel
        self._thread = None

    # -- control ---------------------------------------------------------
    def start(self):
        if self._thread and self._thread.is_alive():
            return
        self._pause.clear()
        self._stop.clear()
        self.status = "Downloading"
        self._thread = threading.Thread(target=self._run, daemon=True)
        self._thread.start()

    def pause(self):
        if self.status == "Downloading":
            self._pause.set()
            self.status = "Paused"

    def resume(self):
        if self.status == "Paused":
            self._pause.clear()
            self.status = "Downloading"
            if not self._thread or not self._thread.is_alive():
                self._thread = threading.Thread(target=self._run, daemon=True)
                self._thread.start()

    def cancel(self):
        self._stop.set()
        self._pause.clear()
        self.status = "Cancelled"

    @property
    def progress(self) -> float:
        if not self.total:
            return 0.0
        return min(1.0, self.downloaded / self.total)

    @property
    def eta(self):
        if not self.total or self.speed <= 0:
            return None
        return (self.total - self.downloaded) / self.speed

    # -- worker ----------------------------------------------------------
    def _emit(self):
        if self.on_progress:
            try:
                self.on_progress(self)
            except Exception:
                pass

    def _run(self):
        try:
            reason = self._download()
        except Exception as exc:  # noqa: BLE001 - surfaced to the UI
            if self.status != "Cancelled":
                self.status = "Error"
                self.error = str(exc)
            self._emit()
            if self.on_done:
                self.on_done(self, exc if self.status == "Error" else None)
            return
        if reason == "paused":
            # Connection closed cleanly; the .part file stays and resume()
            # restarts from its size with a fresh Range request.
            # Only keep "Paused" if the user has not already resumed
            # (resume() starts a new thread while this one was exiting).
            if self._pause.is_set():
                self.status = "Paused"
            self._emit()
            if self.on_done:
                self.on_done(self, None)
            return
        if self.status != "Cancelled":
            self.status = "Completed"
        self._emit()
        if self.on_done:
            self.on_done(self, None)

    def _download(self):
        """Returns 'done', 'paused' or 'cancelled'."""
        self.dest_path.parent.mkdir(parents=True, exist_ok=True)
        already = self.part_path.stat().st_size if self.part_path.exists() else 0
        self.downloaded = already

        req = urllib.request.Request(self.url, headers={"User-Agent": "DownloadManager/1.0"})
        if already:
            req.add_header("Range", f"bytes={already}-")

        with urllib.request.urlopen(req, timeout=30) as resp:
            # If the server ignored Range (HTTP 200 instead of 206),
            # a partial file would be corrupt, so start over.
            if already and resp.status != 206:
                already = 0
                self.downloaded = 0
            if self.total is None:
                length = resp.headers.get("Content-Length")
                if length:
                    self.total = already + int(length)
            mode = "ab" if already else "wb"
            window_start = time.time()
            window_bytes = 0
            with open(self.part_path, mode) as fh:
                while True:
                    if self._stop.is_set():
                        return "cancelled"
                    if self._pause.is_set():
                        # Close the connection now: a long pause must not
                        # hold a socket open until the server drops it.
                        return "paused"
                    chunk = resp.read(CHUNK)
                    if not chunk:
                        break
                    if self._stop.is_set():
                        return "cancelled"
                    if self._pause.is_set():
                        return "paused"
                    fh.write(chunk)
                    self.downloaded += len(chunk)
                    window_bytes += len(chunk)
                    now = time.time()
                    if now - window_start >= 0.5:
                        self.speed = window_bytes / max(now - window_start, 0.01)
                        window_start, window_bytes = now, 0
                    self._emit()
            # Only rename to the final name once the size is known and reached.
            if self.total is None or self.downloaded >= self.total:
                if self.part_path.exists():
                    os.replace(self.part_path, self.dest_path)
            elif self._stop.is_set():
                return "cancelled"
            else:
                raise IOError("Download ended early: server closed the connection")
        return "done"
