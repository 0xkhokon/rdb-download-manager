"""Download Manager v1 - Windows app (Python + tkinter).

Run on Windows:
    python main.py
or build a single .exe (see build.bat):
    build.bat
    dist\\DownloadManager.exe

UI language: English first, Bengali in brackets on the main actions,
so it is readable on any Windows PC even without Bengali fonts.

Layout:
  Tab 1 - Downloads: URL box, download list, Pause/Resume/Delete/Open
  Tab 2 - History:   completed downloads, Open / Delete / Clear
  Tab 3 - Settings:  download folder, max simultaneous downloads

The browser extension talks to this app only through
http://127.0.0.1:8765/add (localhost, this PC only).
"""

import os
import queue
import subprocess
import sys
import threading
import tkinter as tk
from tkinter import filedialog, messagebox, ttk
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from categories import category_for  # noqa: E402
from downloader import DownloadTask, clean_filename, filename_from_url, format_size, format_time  # noqa: E402
import server as local_server  # noqa: E402
import storage  # noqa: E402
import video as video_mod  # noqa: E402

APP_TITLE = "Download Manager v1.0"
VERSION = "1.0"


def unique_path(path: Path) -> Path:
    """If the file already exists, add (1), (2), ... before the extension."""
    if not path.exists() and not path.with_name(path.name + ".part").exists():
        return path
    stem, suffix = path.stem, path.suffix
    i = 1
    while True:
        cand = path.with_name(f"{stem} ({i}){suffix}")
        if not cand.exists() and not cand.with_name(cand.name + ".part").exists():
            return cand
        i += 1


class VideoTask:
    """A yt-dlp video download, shaped like DownloadTask for the UI."""

    def __init__(self, url, dest_dir, fmt_id, height, label):
        self.url = url
        self.dest_dir = Path(dest_dir)
        self.format_id = fmt_id
        self.height = height
        self.filename = label
        self.total = None
        self.downloaded = 0
        self.speed = 0.0
        self.status = "Queued"
        self.error = None
        self.final_path = None
        self._cancel = threading.Event()
        self._thread = None

    @property
    def progress(self):
        return min(1.0, self.downloaded / self.total) if self.total else 0.0

    @property
    def eta(self):
        if not self.total or self.speed <= 0:
            return None
        return (self.total - self.downloaded) / self.speed

    def start(self):
        self.status = "Downloading"
        self._thread = threading.Thread(target=self._run, daemon=True)
        self._thread.start()

    def pause(self):
        pass  # yt-dlp downloads cannot be paused in v1; use Cancel instead

    def resume(self):
        if self.status == "Paused":
            self.start()

    def cancel(self):
        self._cancel.set()
        self.status = "Cancelled"

    def _run(self):
        try:
            self.final_path = video_mod.download_video(
                self.url, str(self.dest_dir), format_id=self.format_id,
                height=self.height, progress_cb=self._progress,
                cancel_flag=self._cancel,
            )
            if self.final_path:
                self.filename = Path(self.final_path).name
                self.total = self.downloaded or self.total
            self.status = "Completed"
        except Exception as exc:  # noqa: BLE001 - shown in the UI
            if self.status != "Cancelled":
                self.status = "Error"
                self.error = str(exc)

    def _progress(self, downloaded, total, speed):
        self.downloaded = downloaded
        if total:
            self.total = total
        self.speed = speed or 0.0


class App:
    def __init__(self, root):
        self.root = root
        self.root.title(APP_TITLE)
        self.root.geometry("960x560")
        self.settings = storage.Settings()
        self.history = storage.load_history()
        self.tasks = {}          # task id -> task object
        self.row_of = {}         # task id -> treeview iid
        self._next_id = 1
        self._ui_queue = queue.Queue()
        self._build_ui()
        self._server = local_server.start_server(self._extension_add)
        self._refresh_status()
        self.root.after(250, self._tick)

    # -- UI --------------------------------------------------------------
    def _build_ui(self):
        top = ttk.Frame(self.root, padding=8)
        top.pack(fill="x")
        ttk.Label(top, text="URL:").pack(side="left")
        self.url_entry = ttk.Entry(top)
        self.url_entry.pack(side="left", fill="x", expand=True, padx=6)
        self.url_entry.bind("<Return>", lambda e: self.add_from_entry())
        ttk.Button(top, text="Paste", command=self._paste).pack(side="left", padx=2)
        ttk.Button(top, text="Download / ডাউনলোড", command=self.add_from_entry).pack(side="left", padx=2)

        folder_row = ttk.Frame(self.root, padding=(8, 0, 8, 8))
        folder_row.pack(fill="x")
        ttk.Label(folder_row, text="Save to / সেভ হবে:").pack(side="left")
        self.folder_var = tk.StringVar(value=self.settings.download_dir)
        ttk.Label(folder_row, textvariable=self.folder_var).pack(side="left", padx=6)
        ttk.Button(folder_row, text="Change Folder", command=self._choose_folder).pack(side="left")

        self.notebook = ttk.Notebook(self.root)
        self.notebook.pack(fill="both", expand=True, padx=8, pady=4)

        dl_tab = ttk.Frame(self.notebook)
        self.notebook.add(dl_tab, text="Downloads / ডাউনলোড")
        cols = ("file", "size", "progress", "speed", "eta", "status")
        self.tree = ttk.Treeview(dl_tab, columns=cols, show="headings", selectmode="browse")
        for col, heading, width in (
            ("file", "File", 340), ("size", "Size", 90), ("progress", "Progress", 90),
            ("speed", "Speed", 90), ("eta", "ETA", 70), ("status", "Status", 110),
        ):
            self.tree.heading(col, text=heading)
            self.tree.column(col, width=width, anchor="w" if col == "file" else "center")
        self.tree.pack(fill="both", expand=True)
        self.tree.bind("<Double-1>", lambda e: self.open_file())

        btn_row = ttk.Frame(dl_tab, padding=6)
        btn_row.pack(fill="x")
        ttk.Button(btn_row, text="Pause / থামান", command=self.pause_selected).pack(side="left", padx=2)
        ttk.Button(btn_row, text="Resume / চালান", command=self.resume_selected).pack(side="left", padx=2)
        ttk.Button(btn_row, text="Delete / মুছুন", command=self.delete_selected).pack(side="left", padx=2)
        ttk.Button(btn_row, text="Open File", command=self.open_file).pack(side="left", padx=2)
        ttk.Button(btn_row, text="Open Folder", command=self.open_folder).pack(side="left", padx=2)
        ttk.Button(btn_row, text="Clear Completed", command=self.clear_completed).pack(side="left", padx=2)

        hist_tab = ttk.Frame(self.notebook)
        self.notebook.add(hist_tab, text="History / হিস্ট্রি")
        self.hist_tree = ttk.Treeview(hist_tab, columns=("file", "size", "date"), show="headings")
        for col, heading, width in (("file", "File", 420), ("size", "Size", 100), ("date", "Date", 150)):
            self.hist_tree.heading(col, text=heading)
            self.hist_tree.column(col, width=width)
        self.hist_tree.pack(fill="both", expand=True)
        hist_btn = ttk.Frame(hist_tab, padding=6)
        hist_btn.pack(fill="x")
        ttk.Button(hist_btn, text="Open File", command=self.open_history_file).pack(side="left", padx=2)
        ttk.Button(hist_btn, text="Delete Entry", command=self.delete_history_entry).pack(side="left", padx=2)
        ttk.Button(hist_btn, text="Clear History", command=self.clear_history).pack(side="left", padx=2)
        self._refresh_history_tree()

        set_tab = ttk.Frame(self.notebook, padding=12)
        self.notebook.add(set_tab, text="Settings / সেটিংস")
        ttk.Label(set_tab, text="Max simultaneous downloads:").grid(row=0, column=0, sticky="w", pady=4)
        self.max_var = tk.StringVar(value=str(self.settings.max_concurrent))
        ttk.Spinbox(set_tab, from_=1, to=5, textvariable=self.max_var, width=5).grid(row=0, column=1, sticky="w")
        ttk.Button(set_tab, text="Save Settings", command=self._save_settings).grid(row=1, column=0, pady=10, sticky="w")
        ttk.Label(
            set_tab,
            text="Note: YouTube/Facebook videos need yt-dlp.\n"
                 "Install/update it with:  pip install -U yt-dlp",
            foreground="gray",
        ).grid(row=2, column=0, columnspan=2, sticky="w", pady=10)

        self.status_var = tk.StringVar(value="Starting...")
        ttk.Label(self.root, textvariable=self.status_var, padding=(8, 2)).pack(fill="x")

    # -- status / refresh --------------------------------------------------
    def _refresh_status(self):
        srv = "Extension server: ON (127.0.0.1:8765)" if self._server else "Extension server: OFF (port 8765 busy)"
        ytdlp = "yt-dlp: OK" if video_mod.yt_dlp_available() else "yt-dlp: NOT installed (video download needs it)"
        self.status_var.set(f"{srv}  |  {ytdlp}")

    def _tick(self):
        # Drain UI-thread jobs (extension adds, finish handling).
        try:
            while True:
                job = self._ui_queue.get_nowait()
                job()
        except queue.Empty:
            pass
        # Refresh visible rows from task state (workers only set attributes).
        for tid, task in list(self.tasks.items()):
            iid = self.row_of.get(tid)
            if iid is None:
                continue
            self.tree.set(iid, "size", format_size(task.total) if task.total else format_size(task.downloaded))
            self.tree.set(iid, "progress", f"{task.progress * 100:.0f}%")
            self.tree.set(iid, "speed", f"{format_size(task.speed)}/s" if task.speed else "-")
            self.tree.set(iid, "eta", format_time(task.eta) if task.status == "Downloading" else "-")
            self.tree.set(iid, "status", task.status + (f": {task.error}" if task.error and task.status == "Error" else ""))
            self.tree.set(iid, "file", task.filename)
        self.root.after(250, self._tick)

    # -- adding downloads --------------------------------------------------
    def _paste(self):
        try:
            text = self.root.clipboard_get().strip()
        except tk.TclError:
            return
        if text:
            self.url_entry.delete(0, "end")
            self.url_entry.insert(0, text)

    def add_from_entry(self):
        url = self.url_entry.get().strip()
        if not url:
            messagebox.showinfo(APP_TITLE, "Paste a link first / আগে একটা লিংক দিন")
            return
        self.add_url(url)
        self.url_entry.delete(0, "end")

    def _extension_add(self, url, video_url):
        # Called from the HTTP server thread: marshal to the UI thread.
        self._ui_queue.put(lambda: self.add_url(video_url or url))

    def add_url(self, url, video_url=""):
        url = (url or "").strip()
        if not url:
            return
        direct = video_url or url
        # A direct file link (ends in a known extension) downloads directly.
        if not video_mod.is_video_site(url) or Path(direct).suffix.lower() in (
            ".mp4", ".mkv", ".webm", ".mp3", ".zip", ".pdf", ".exe",
        ):
            self._start_direct(direct)
            return
        # YouTube / Facebook page link: ask for quality first.
        if not video_mod.yt_dlp_available():
            messagebox.showerror(
                APP_TITLE,
                "yt-dlp is not installed.\nVideo download needs it.\n\n"
                "Install with:  pip install yt-dlp\n"
                "Then restart the app.",
            )
            return
        self._ask_quality(url)

    def _ask_quality(self, url):
        win = tk.Toplevel(self.root)
        win.title("Choose quality / কোয়ালিটি বেছে নিন")
        win.geometry("420x360")
        ttk.Label(win, text="Loading qualities... / কোয়ালিটি লোড হচ্ছে...", padding=10).pack()
        lst = tk.Listbox(win)
        lst.pack(fill="both", expand=True, padx=10)
        result = {}

        def fetch():
            try:
                info = video_mod.list_formats(url)
                result["info"] = info
            except Exception as exc:  # noqa: BLE001 - shown in the dialog
                result["error"] = str(exc)
            self._ui_queue.put(lambda: fill())

        def fill():
            for w in win.winfo_children():
                if isinstance(w, ttk.Label):
                    w.destroy()
            if "error" in result:
                ttk.Label(win, text=f"Could not read this video:\n{result['error']}", padding=10).pack()
                return
            info = result["info"]
            win.title(f"{info['title'][:60]}")
            for q in info["qualities"]:
                size = f" - {format_size(q['size'])}" if q.get("size") else ""
                lst.insert("end", f"{q['label']}{size}")
            lst.selection_set(0)

        def start():
            sel = lst.curselection()
            if not sel:
                return
            q = result["info"]["qualities"][sel[0]]
            win.destroy()
            self._start_video(url, q)

        ttk.Button(win, text="Download / ডাউনলোড", command=start).pack(pady=8)
        threading.Thread(target=fetch, daemon=True).start()

    def _category_dir(self, filename):
        folder = Path(self.settings.download_dir) / category_for(filename)
        folder.mkdir(parents=True, exist_ok=True)
        return folder

    def _start_direct(self, url):
        name = filename_from_url(url)
        dest = unique_path(self._category_dir(name) / clean_filename(name))
        task = DownloadTask(url, dest, on_done=lambda t, e: self._on_task_done(t))
        self._register(task)
        self._maybe_start(task)

    def _start_video(self, url, quality):
        folder = self._category_dir("video.mp4")
        task = VideoTask(url, folder, quality["id"], quality["height"], quality["label"])
        self._register(task)
        self._maybe_start(task)

    def _register(self, task):
        tid = self._next_id
        self._next_id += 1
        self.tasks[tid] = task
        iid = self.tree.insert("", "end", values=(task.filename, "-", "0%", "-", "-", task.status))
        self.row_of[tid] = iid
        task._tid = tid  # noqa: SLF001 - UI bookkeeping

    def _maybe_start(self, task):
        running = sum(1 for t in self.tasks.values() if t.status == "Downloading")
        if running < self.settings.max_concurrent:
            task.start()
        # else it stays Queued and starts when a slot frees up

    def _on_task_done(self, task):
        def job():
            if task.status == "Completed":
                path = getattr(task, "dest_path", None) or getattr(task, "final_path", None)
                if path:
                    self.history.insert(0, {
                        "name": task.filename,
                        "path": str(path),
                        "size": task.total or task.downloaded,
                        "date": __import__("datetime").datetime.now().strftime("%Y-%m-%d %H:%M"),
                    })
                    storage.save_history(self.history)
                    self._refresh_history_tree()
            # Start the next queued download, if any.
            queued = [t for t in self.tasks.values() if t.status == "Queued"]
            if queued:
                self._maybe_start(queued[0])
        self._ui_queue.put(job)

    # -- list actions ------------------------------------------------------
    def _selected_task(self):
        sel = self.tree.selection()
        if not sel:
            return None
        for tid, iid in self.row_of.items():
            if iid == sel[0]:
                return self.tasks.get(tid)
        return None

    def pause_selected(self):
        task = self._selected_task()
        if task:
            task.pause()

    def resume_selected(self):
        task = self._selected_task()
        if task:
            if isinstance(task, VideoTask):
                messagebox.showinfo(APP_TITLE, "Video downloads cannot be paused in v1. Use Delete to cancel.")
            else:
                task.resume()
                self._maybe_start(task)

    def delete_selected(self):
        task = self._selected_task()
        if not task:
            return
        task.cancel()
        tid = getattr(task, "_tid", None)
        if tid in self.row_of:
            self.tree.delete(self.row_of.pop(tid))
        if tid in self.tasks:
            del self.tasks[tid]
        part = getattr(task, "part_path", None)
        if part and Path(part).exists():
            try:
                Path(part).unlink()
            except OSError:
                pass

    def _open(self, path):
        if not path or not Path(path).exists():
            messagebox.showinfo(APP_TITLE, "File not found / ফাইল পাওয়া যায়নি")
            return
        if sys.platform.startswith("win"):
            os.startfile(path)  # noqa: S606 - user-chosen local file
        elif sys.platform == "darwin":
            subprocess.run(["open", path], check=False)
        else:
            subprocess.run(["xdg-open", path], check=False)

    def open_file(self):
        task = self._selected_task()
        if task:
            self._open(str(getattr(task, "dest_path", None) or getattr(task, "final_path", "") or ""))

    def open_folder(self):
        task = self._selected_task()
        if task:
            path = getattr(task, "dest_path", None) or getattr(task, "final_path", None)
            folder = str(Path(path).parent) if path else self.settings.download_dir
            self._open(folder)

    def clear_completed(self):
        done = [tid for tid, t in self.tasks.items() if t.status in ("Completed", "Error", "Cancelled")]
        for tid in done:
            self.tree.delete(self.row_of.pop(tid))
            del self.tasks[tid]

    # -- history -----------------------------------------------------------
    def _refresh_history_tree(self):
        for iid in self.hist_tree.get_children():
            self.hist_tree.delete(iid)
        for item in self.history:
            self.hist_tree.insert("", "end", values=(
                item.get("name", ""), format_size(item.get("size")), item.get("date", ""),
            ))

    def _selected_history(self):
        sel = self.hist_tree.selection()
        if not sel:
            return None
        idx = self.hist_tree.index(sel[0])
        return self.history[idx] if 0 <= idx < len(self.history) else None

    def open_history_file(self):
        item = self._selected_history()
        if item:
            self._open(item.get("path", ""))

    def delete_history_entry(self):
        item = self._selected_history()
        if item:
            self.history.remove(item)
            storage.save_history(self.history)
            self._refresh_history_tree()

    def clear_history(self):
        if messagebox.askyesno(APP_TITLE, "Clear all history? / সব হিস্ট্রি মুছবেন?"):
            self.history.clear()
            storage.save_history(self.history)
            self._refresh_history_tree()

    # -- settings ----------------------------------------------------------
    def _choose_folder(self):
        folder = filedialog.askdirectory(initialdir=self.settings.download_dir)
        if folder:
            self.settings.download_dir = folder
            self.settings.save()
            self.folder_var.set(folder)

    def _save_settings(self):
        try:
            self.settings.max_concurrent = max(1, min(5, int(self.max_var.get())))
        except ValueError:
            self.settings.max_concurrent = 3
        self.settings.save()
        messagebox.showinfo(APP_TITLE, "Settings saved / সেটিংস সেভ হয়েছে")


def main():
    root = tk.Tk()
    App(root)
    root.mainloop()


if __name__ == "__main__":
    main()
