# RDB Download Manager Project

Started: 2026-12-07
User: Khokon
Product name: RDB Download Manager (confirmed 2026-12-07)
Repo name: rdb-download-manager (public, to be created under MskCryptoBro)
Repo creation FAILED 2026-12-07 (403 Resource not accessible by integration, twice, for download-manager and rdb-download-manager): Muse GitHub App cannot create repos via API. User must create the empty repo himself at github.com/new, then Muse pushes the 53 files.
Updates from now on: via GitHub (user, 2026-12-07)

## Scope decided so far
- Platform: Windows software, Android mobile app, and Website, 3 ways total (confirmed 2026-12-07)
- Website works on both mobile and PC, lets users download files from the website itself, and lets users download the PC and mobile app versions
- Type: IDM-like download manager, all file types
- Key feature: auto-detect YouTube and Facebook videos, like IDM does, and download them
- V1 core features proposed: paste URL to download, Pause/Resume, speed and progress, file categories, choose download folder, download history
- Tech proposed: Python, final delivery as a single .exe, no install needed

## Architecture needed for auto-detect
Auto-detect cannot work from the Windows app alone. It needs 2 parts:
1. Windows app (the downloader itself)
2. Browser extension for Chrome/Edge that detects videos on YouTube/Facebook pages and sends the link to the app

Video extraction for YouTube/Facebook via yt-dlp (open source). Note: YouTube/Facebook change their pages often, so the extractor needs updates from time to time.

## Pending
- Browser: both Chrome and Edge (confirmed 2026-12-07)
- Software name
- Confirmation to start building v1

## Mobile app (Android, v1, built 2026-12-07)
- Native Kotlin Android Studio project in `mobile/` (package
  com.khokon.downloadmanager, minSdk 24, targetSdk 34)
- Paste URL download, pause/resume via HTTP Range, progress/speed/ETA,
  categories into Downloads/DownloadManager/<Category>/, history in SQLite
  with search, Share intent receiver, in-app browser with video detection
- HONEST LIMIT: yt-dlp cannot run on Android (no Python runtime on phones),
  so YouTube/Facebook extraction is best-effort HTML parsing in
  VideoResolver.kt; when it fails the app says so and points to the PC
  version / website. No APK was built here (no Java/Android SDK on this VM),
  first build must be in Android Studio, first test on a real phone.

## Built: v1.0 (2026-12-07, Windows only)

Files: app/ (Python + tkinter), extension/ (Manifest V3, Chrome + Edge), README.md.
- App: paste URL download, Pause/Resume via HTTP Range + .part file, progress/speed/ETA, categories with per-category folders, history (JSON), up to 3 simultaneous, yt-dlp quality picker for YouTube/Facebook, localhost listener 127.0.0.1:8765.
- Extension: floating Download button on YouTube/Facebook videos + popup to send current tab URL; talks only to localhost.
- No Windows .exe in this repo: a .exe cannot be built on this Linux VM. build.bat must be run on a Windows PC (PyInstaller). run.bat runs it with Python.
- Tests on this VM: 11/12 headless checks passed. The 1 failure is yt-dlp YouTube listing blocked by this VM's TLS-intercepting proxy cert; with --no-check-certificate it works (Rick Astley video, up to 2160p). Pause/resume verified byte-identical on a slow local server. GUI smoke-tested under Xvfb (starts, /ping answers). NOT yet tested on real Windows, Chrome, or Edge.
- NOTE: a separate mobile/ Android project (Kotlin) also exists in this folder; it was NOT built by this task.
