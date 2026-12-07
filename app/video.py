"""YouTube / Facebook video handling for Download Manager v1.

Uses yt-dlp (open source, https://github.com/yt-dlp/yt-dlp).
yt-dlp is a separate dependency because YouTube and Facebook do not
expose a plain direct file link: the real video URL is hidden behind
their players and changes often. yt-dlp is updated frequently to keep
up with those changes, so keep it updated:  pip install -U yt-dlp

Honest limits (also in README.md):
  - Private, login-only and DRM-protected videos cannot be downloaded.
  - If YouTube/Facebook change their site, a video may fail until
    yt-dlp releases an update. Update with:  pip install -U yt-dlp
  - Only download videos you own, or that are free / public domain /
    licensed for download. Downloading someone else's copyrighted
    video may violate the site's terms.
"""

import os
import re
from pathlib import Path

VIDEO_SITES = ("youtube.com", "youtu.be", "facebook.com", "fb.watch", "fb.com")


def is_video_site(url: str) -> bool:
    url = (url or "").lower()
    return any(site in url for site in VIDEO_SITES)


def yt_dlp_available() -> bool:
    try:
        import yt_dlp  # noqa: F401

        return True
    except ImportError:
        return False


def _ydl_opts(extra=None):
    opts = {
        "quiet": True,
        "no_warnings": True,
        "noplaylist": True,
        "socket_timeout": 30,
    }
    if extra:
        opts.update(extra)
    return opts


def _format_label(fmt: dict) -> str:
    height = fmt.get("height")
    ext = fmt.get("ext", "")
    if fmt.get("acodec") != "none" and fmt.get("vcodec") == "none":
        return f"Audio only ({ext})"
    if height:
        fps = fmt.get("fps") or ""
        fps_txt = f" {fps}fps" if fps and fps > 30 else ""
        return f"{height}p{fps_txt} ({ext})"
    return fmt.get("format", "?").split(" - ")[0]


def list_formats(url: str):
    """Return a deduplicated quality list for a video page URL.

    Each item: {"id", "label", "height", "ext", "size", "audio_only"}.
    The list is ordered best-first. Raises RuntimeError with a readable
    message when yt-dlp is missing or the video cannot be read.
    """
    if not yt_dlp_available():
        raise RuntimeError("yt-dlp is not installed. Run: pip install yt-dlp")
    import yt_dlp

    with yt_dlp.YoutubeDL(_ydl_opts()) as ydl:
        info = ydl.extract_info(url, download=False)

    title = info.get("title") or "video"
    seen = {}
    for fmt in info.get("formats") or []:
        if fmt.get("vcodec") == "none" and fmt.get("acodec") == "none":
            continue
        height = fmt.get("height") or 0
        audio_only = fmt.get("vcodec") == "none"
        # One entry per height (best file for that height), plus audio-only.
        key = 0 if audio_only else height
        size = fmt.get("filesize") or fmt.get("filesize_approx")
        current = seen.get(key)
        if current is None or (size or 0) > (current.get("size") or 0):
            seen[key] = {
                "id": fmt["format_id"],
                "label": _format_label(fmt),
                "height": height,
                "ext": fmt.get("ext", "mp4"),
                "size": size,
                "audio_only": audio_only,
            }
    qualities = sorted(seen.values(), key=lambda q: q["height"], reverse=True)
    return {"title": title, "qualities": qualities, "duration": info.get("duration")}


def _best_combined_format(height: int) -> str:
    """Prefer a single file at/below this height (no ffmpeg needed).

    Falls back to best video + best audio, which needs ffmpeg to merge.
    """
    if height:
        return (
            f"bestvideo[height<={height}]+bestaudio/best[height<={height}]/best"
        )
    return "bestvideo+bestaudio/best"


def download_video(url: str, out_dir: str, format_id=None, height=None,
                   progress_cb=None, cancel_flag=None):
    """Download one video. Returns the final file path (str).

    progress_cb(downloaded_bytes, total_bytes_or_None, speed_bytes_per_sec)
    """
    if not yt_dlp_available():
        raise RuntimeError("yt-dlp is not installed. Run: pip install yt-dlp")
    import yt_dlp

    out_dir = Path(out_dir)
    out_dir.mkdir(parents=True, exist_ok=True)
    state = {"downloaded": 0, "total": None, "speed": 0.0}

    def hook(d):
        if d.get("status") == "downloading":
            state["downloaded"] = d.get("downloaded_bytes") or 0
            state["total"] = d.get("total_bytes") or d.get("total_bytes_estimate")
            state["speed"] = d.get("speed") or 0.0
            if progress_cb:
                progress_cb(state["downloaded"], state["total"], state["speed"])
        if cancel_flag is not None and cancel_flag.is_set():
            raise RuntimeError("Cancelled")

    if format_id:
        # The picked format may be video-only; add best audio and merge
        # when ffmpeg is present, otherwise fall back to a combined file.
        fmt = f"{format_id}+bestaudio/bestvideo[height<={height or 1080}]+bestaudio/best"
    else:
        fmt = _best_combined_format(height or 0)

    opts = _ydl_opts(
        {
            "format": fmt,
            "outtmpl": str(out_dir / "%(title)s.%(ext)s"),
            "restrictfilenames": True,
            "progress_hooks": [hook],
            "merge_output_format": "mp4",
        }
    )
    with yt_dlp.YoutubeDL(opts) as ydl:
        info = ydl.extract_info(url, download=True)
        filename = ydl.prepare_filename(info)
        # After a merge the extension changes to mp4.
        if not os.path.exists(filename):
            stem = Path(filename).with_suffix(".mp4")
            filename = str(stem) if stem.exists() else filename
        return filename
