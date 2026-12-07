# Download Manager — Android App (v1.0)

This is **1 of 3 ways** the Download Manager works:

1. **Windows PC software** — Python app + Chrome/Edge extension (`../app/`, `../extension/`)
2. **Android mobile app** — this folder (native Kotlin, Android Studio project)
3. **Website** — works on mobile and PC, lets users download files from the
   website itself and download the PC and mobile app versions

## What v1 does

- **Paste a link and download any file type** — video, audio, apps (.apk),
  documents, images, anything else. Files are saved into
  `Downloads/DownloadManager/<Category>/` (Video, Audio, App, Document,
  Image, Other), the same categories as the Windows app.
- **Pause / Resume / Cancel / Retry** — downloads use HTTP Range, so a
  paused download resumes from where it stopped when the server supports it.
  If the server ignores Range, the download restarts from the beginning.
- **Live list** — progress, downloaded/total size, speed, ETA and status,
  refreshed every second. Up to 3 downloads at once (changeable in Settings,
  1–5). A foreground notification shows progress while downloading.
- **History** — completed downloads saved in local SQLite, with search,
  open, share and delete.
- **Share a link to the app** — in YouTube, Facebook or Chrome, tap Share →
  Download Manager. Video links get a quality choice before downloading.
- **In-app Browser** — open YouTube or Facebook inside the app. Tapping a
  direct file/video link is caught and offered as a download, and the
  "Detect Video" button scans the open page for `<video>` sources.
- **No ads, no account, no data collection.** Everything stays on the phone.
  No remote server. Language: English first, Bengali on the main actions.

## Honest limits (read this before testing video downloads)

- **yt-dlp cannot run on Android.** It is a Python program and Android
  phones do not ship a Python runtime. So the phone app does **not** use
  yt-dlp. Instead it reads the video page's public HTML and looks for the
  direct stream URLs the site embeds there (`VideoResolver.kt`).
  That works for some public videos and fails for others.
- **When it fails, the app says so plainly** and suggests the PC version or
  the website, where yt-dlp reads the same video properly. Nothing is faked:
  an empty quality list means "could not read this video".
- Videos that need a login, are private, or are DRM-protected cannot be
  downloaded on the phone. YouTube and Facebook also change their pages
  often, so extraction may stop working until the app is updated.
- Downloading a video you do not own may break the site's terms. Only
  download videos you have the right to keep.

## How to build the APK (Android Studio)

1. Open Android Studio (Hedgehog or newer) → **Open** → select this
   `mobile/` folder.
2. Let Gradle sync finish (it downloads the Android Gradle Plugin,
   Kotlin 1.9.22 and OkHttp from Google/Maven — internet needed once).
3. If Android Studio asks, install **SDK 34** and the matching build tools.
4. **Build → Build App Bundle(s) / APK(s) → Build APK(s)**.
   The debug APK appears at:
   `app/build/outputs/apk/debug/app-debug.apk`
5. For a release APK: **Build → Generate Signed App Bundle / APK**, create
   a keystore, and build a signed APK.

Requirements: JDK 17, Android SDK 34, minSdk 24 (Android 7.0 and newer),
targetSdk 34.

## How to install on a phone

1. Copy `app-debug.apk` to the phone (USB, WhatsApp, Drive, or the website's
   download button).
2. On the phone, tap the APK → **Allow install from this source** if asked.
   (For a debug APK this is "Allow from this source" for the file manager
   or browser you opened it with.)
3. Open **Download Manager**, grant the notification permission when asked,
   and paste a link to test.

## How to test

1. **Direct file:** paste a direct file link (for example a sample PDF or
   MP3 URL) → it should download into `Downloads/DownloadManager/Document/`
   or `Audio/` and appear in History.
2. **Pause/Resume:** start a large file, tap Pause, close the app, reopen
   it, tap Resume → it should continue, not restart (when the server
   supports Range).
3. **Share intent:** open a YouTube video in Chrome → Share → Download
   Manager → if the video can be read, a quality list appears.
4. **In-app Browser:** open the Browser tab → YouTube → play a video →
   "Detect Video" → if a direct video source is exposed, it is offered.
   (Many YouTube videos will **not** expose one — see the limits above.
   That is expected in v1, not a bug in the test phone.)
5. **History search:** type part of a finished file's name in History →
   only matching files show.

## What was tested on this machine

- **NOT tested on a real phone and NO APK was built here.** This Linux VM
  has no Java, no Android SDK and no Android Studio, so a Gradle build was
  impossible in this environment.
- What **was** checked here: every XML file parses as well-formed XML;
  Kotlin files were reviewed for syntax and balanced braces (verified with
  a proper tokenizer, after a crude check flagged a false alarm in
  `Downloader.kt` from a `${...}` inside a string literal); every
  `R.id.*` used in Kotlin was checked against the layout files; the
  AndroidManifest, Gradle files and FileProvider configuration were
  cross-checked. Those checks passed (see "Validation" below).
- The first real build must be done in Android Studio on a machine with
  the Android SDK, and the first real download test must be done on a
  phone. Treat the first build as a smoke test, not a finished release.

## Validation done in this environment (2026-12-07)

- `python3 -m xml.etree.ElementTree` parsed all 13 XML resource files
  (layouts, values, drawable, file_paths) — all well-formed.
- Brace balance checked for all 11 Kotlin files — all balanced.
- Cross-checked `R.id.*` references in Kotlin against layout files and
  `R.string.*` / `R.drawable.*` against values — all references resolve.
- No Gradle build, no APK, no on-device test was possible here
  (no Java / Android SDK on this VM).

## Project layout

```
mobile/
├── README.md                  This file
├── build.gradle               Root Gradle (AGP 8.2.2, Kotlin 1.9.22)
├── settings.gradle
├── gradle.properties
├── gradle/wrapper/gradle-wrapper.properties
└── app/
    ├── build.gradle           applicationId com.khokon.downloadmanager
    ├── proguard-rules.pro
    └── src/main/
        ├── AndroidManifest.xml
        ├── java/com/khokon/downloadmanager/
        │   ├── data/          DownloadItem, CategoryUtil, FormatUtils,
        │   │                  DownloadDbHelper (SQLite)
        │   ├── network/       Downloader (OkHttp, Range resume, MediaStore),
        │   │                  VideoResolver (best-effort YouTube/Facebook)
        │   ├── service/       DownloadService (foreground, queue, max 3)
        │   └── ui/            MainActivity, AddDownloadActivity (Share),
        │                      HistoryActivity, BrowserActivity,
        │                      SettingsActivity, DownloadAdapter,
        │                      FileOpener, NavHelper
        └── res/
            ├── layout/        activity_*.xml, item_*.xml, bottom_nav.xml
            ├── values/        strings.xml, colors.xml, themes.xml
            ├── drawable/      ic_download.xml
            └── xml/           file_paths.xml (FileProvider)
```

## Files

- App package: `com.khokon.downloadmanager`, version 1.0 (versionCode 1)
- Min Android 7.0 (API 24), target Android 14 (API 34)
- Dependencies: AndroidX AppCompat, Material, RecyclerView, OkHttp 4.12.0
  — no ads SDK, no analytics, no other network library.
