"""File categories for Download Manager v1.

Maps a file extension to a category. Each category gets its own
sub-folder inside the user's download folder, e.g. Downloads/Video.
"""

CATEGORIES = {
    "Video": {".mp4", ".mkv", ".webm", ".avi", ".mov", ".wmv", ".flv", ".m4v", ".3gp"},
    "Audio": {".mp3", ".wav", ".flac", ".aac", ".ogg", ".m4a", ".wma"},
    "Software": {".exe", ".msi", ".apk", ".dmg", ".iso", ".zip", ".rar", ".7z", ".tar", ".gz"},
    "Document": {".pdf", ".doc", ".docx", ".xls", ".xlsx", ".ppt", ".pptx", ".txt", ".epub"},
    "Image": {".jpg", ".jpeg", ".png", ".gif", ".webp", ".bmp", ".svg"},
}

DEFAULT_CATEGORY = "Other"


def category_for(filename: str) -> str:
    """Return the category name for a filename, or 'Other'."""
    import os

    ext = os.path.splitext(filename or "")[1].lower()
    for name, exts in CATEGORIES.items():
        if ext in exts:
            return name
    return DEFAULT_CATEGORY
