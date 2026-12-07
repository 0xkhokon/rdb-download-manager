"""Settings + download history storage for Download Manager v1.

Everything is stored locally on the user's own PC, no server involved:
  Windows: %APPDATA%\\DownloadManager\\
  Linux/macOS (testing): ~/.download_manager/

Files:
  settings.json - download folder, max concurrent downloads
  history.json  - completed / cancelled downloads (name, url, path, size, date)
"""

import json
import os
import sys
from pathlib import Path


def config_dir() -> Path:
    if sys.platform.startswith("win"):
        base = Path(os.environ.get("APPDATA", Path.home()))
        folder = base / "DownloadManager"
    else:
        folder = Path.home() / ".download_manager"
    folder.mkdir(parents=True, exist_ok=True)
    return folder


def default_download_dir() -> Path:
    return Path.home() / "Downloads"


class Settings:
    def __init__(self):
        self.path = config_dir() / "settings.json"
        self.download_dir = str(default_download_dir())
        self.max_concurrent = 3
        self.load()

    def load(self):
        try:
            data = json.loads(self.path.read_text(encoding="utf-8"))
            self.download_dir = data.get("download_dir", self.download_dir)
            self.max_concurrent = int(data.get("max_concurrent", self.max_concurrent))
        except Exception:
            pass

    def save(self):
        try:
            self.path.write_text(
                json.dumps(
                    {
                        "download_dir": self.download_dir,
                        "max_concurrent": self.max_concurrent,
                    },
                    ensure_ascii=False,
                    indent=2,
                ),
                encoding="utf-8",
            )
        except Exception:
            pass


def load_history():
    try:
        data = json.loads((config_dir() / "history.json").read_text(encoding="utf-8"))
        return data if isinstance(data, list) else []
    except Exception:
        return []


def save_history(items):
    try:
        (config_dir() / "history.json").write_text(
            json.dumps(items, ensure_ascii=False, indent=2), encoding="utf-8"
        )
    except Exception:
        pass
