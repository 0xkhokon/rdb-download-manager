# Download Manager v1

Windows এর জন্য IDM এর মতো ডাউনলোড ম্যানেজার। সব ধরনের ফাইল ডাউনলোড করা যায়, আর YouTube ও Facebook এর ভিডিও অটো ডিটেক্ট করে ডাউনলোড করা যায়।

A Windows download manager like IDM. Downloads any file type, and auto-detects YouTube and Facebook videos for download.

## ফাইলগুলো / Files

```
download-manager/
  README.md                  <- এই ফাইল / this file
  PROJECT.md                 <- প্রজেক্টের স্কোপ / project scope
  app/
    main.py                  <- অ্যাপ (Python + tkinter)
    downloader.py            <- ফাইল ডাউনলোড ইঞ্জিন (Pause/Resume)
    video.py                 <- YouTube/Facebook ভিডিও (yt-dlp)
    server.py                <- localhost listener, port 8765
    categories.py            <- ফাইল ক্যাটাগরি
    storage.py               <- সেটিংস ও হিস্ট্রি
    requirements.txt         <- Python dependency
    build.bat                <- Windows এ .exe বানানোর স্ক্রিপ্ট
    run.bat                  <- Windows এ Python দিয়ে চালানোর স্ক্রিপ্ট
  extension/
    manifest.json            <- Manifest V3 (Chrome ও Edge দুটোতেই চলে)
    content.js / content.css <- YouTube/Facebook পেজে Download বাটন
    background.js            <- extension থেকে app এ লিংক পাঠায়
    popup.html / popup.js    <- extension popup
```

## ১. অ্যাপ চালানো / Run the app (Windows)

Python দিয়ে চালাতে (সহজ উপায়, .exe বানাতে হবে না):

1. [python.org](https://www.python.org/downloads/) থেকে Python 3.10 বা নতুন ভার্সন ইন্সটল করুন। ইন্সটলের সময় **"Add python to PATH"** টিক দিন।
2. `app` ফোল্ডারে `run.bat` ডাবল ক্লিক করুন। প্রথমবার yt-dlp ইন্সটল হবে।
3. অথবা cmd তে:
```
cd app
pip install yt-dlp
python main.py
```

## ২. .exe বানানো / Build the .exe (Windows)

**সত্যি কথা / Honest note:** এই Linux কম্পিউটারে Windows .exe বানানো যায় না, তাই এখানে কোনো .exe দেওয়া হয়নি। .exe বানাতে হবে আপনার Windows PC তে:

1. Python ইন্সটল করুন (উপরে ১ নম্বর ধাপ)।
2. `app` ফোল্ডারে `build.bat` ডাবল ক্লিক করুন।
3. শেষ হলে `app\dist\DownloadManager.exe` পাবেন। ওটা যেকোনো জায়গায় কপি করে ডাবল ক্লিক করলেই চলবে, ইন্সটল লাগবে না।

## ৩. Extension লোড করা / Load the extension

Chrome ও Edge দুটোতেই একই ফোল্ডার চলে (Manifest V3)।

**Chrome:**
1. Chrome খুলে `chrome://extensions` এ যান।
2. উপরে ডানে **Developer mode** চালু করুন।
3. **Load unpacked** এ ক্লিক করে `extension` ফোল্ডারটি বেছে নিন।

**Edge:**
1. Edge খুলে `edge://extensions` এ যান।
2. নিচে বামে **Developer mode** চালু করুন।
3. **Load unpacked** এ ক্লিক করে `extension` ফোল্ডারটি বেছে নিন।

দুটো ব্রাউজারেই একসাথে লোড করা যায়। Extension লোড করার পর অ্যাপ চালু রাখতে হবে, নাহলে লিংক পাঠানো যাবে না।

## ৪. টেস্ট করা / How to test

**সাধারণ ফাইল:**
1. অ্যাপ খুলুন, URL বক্সে একটা ফাইলের লিংক দিন, যেমন `https://speed.hetzner.de/100KB.bin`
2. Download চাপুন। Progress, speed, ETA দেখা যাবে।
3. Pause চেপে থামান, Resume চেপে আবার চালান। ফাইলটি `Downloads` ফোল্ডারের ভেতর তার ক্যাটাগরি ফোল্ডারে (যেমন `Software`) যাবে।

**YouTube ভিডিও:**
1. অ্যাপ চালু রাখুন, Chrome/Edge এ YouTube খুলে একটা ভিডিও চালান।
2. ভিডিওর উপর **⬇ Download** বাটন আসবে। ক্লিক করুন।
3. অ্যাপে কোয়ালিটি বেছে নেওয়ার উইন্ডো আসবে (360p, 720p, 1080p, Audio only)। একটা বেছে Download চাপুন।

**Facebook ভিডিও:**
1. অ্যাপ চালু রাখুন, Facebook এ একটা পাবলিক ভিডিও খুলুন।
2. ভিডিওর উপর **⬇ Download** বাটন আসবে। ক্লিক করুন, তারপর অ্যাপে কোয়ালিটি বেছে নিন।
3. অথবা ভিডিওর লিংক কপি করে অ্যাপের URL বক্সে পেস্ট করে Download চাপুন।

## সীমা / Honest limits

- **YouTube/Facebook মাঝে মাঝে তাদের সাইট বদলায়।** তখন ভিডিও ডাউনলোড নাও হতে পারে, যতক্ষণ না yt-dlp আপডেট আসে। আপডেট করুন: `pip install -U yt-dlp`
- **প্রাইভেট, লগইন লাগে এমন, আর DRM ভিডিও ডাউনলোড করা যায় না।**
- **1080p ভিডিওতে** ভিডিও আর অডিও আলাদা থাকে, জোড়া লাগাতে ffmpeg লাগতে পারে। ffmpeg না থাকলে অ্যাপ নিজে থেকে একসাথে থাকা (combined) ফরম্যাট বেছে নেবে, কোয়ালিটি একটু কম হতে পারে। ffmpeg ইন্সটল করতে: https://ffmpeg.org/download.html , ইন্সটল করে PATH এ যোগ করুন।
- **কপিরাইট:** শুধু নিজের ভিডিও, বা ফ্রি / পাবলিক ভিডিও ডাউনলোড করুন। অন্যের কপিরাইট ভিডিও ডাউনলোড করলে সাইটের নিয়ম ভাঙা হতে পারে।
- **Pause/Resume** শুধু সেই সার্ভারে কাজ করে যারা HTTP Range সাপোর্ট করে। বেশিরভাগ বড় সাইট করে, কিছু সাইট করে না, তখন Pause করলে আবার শুরু থেকে ডাউনলোড হবে।
- Extension শুধু **এই PC তে** অ্যাপের সাথে কথা বলে (`127.0.0.1:8765`)। কোনো তথ্য বাইরে পাঠানো হয় না।

## সমস্যা হলে / Troubleshooting

| সমস্যা | সমাধান |
|---|---|
| Extension বলে "App is not running" | আগে অ্যাপ চালু করুন, তারপর আবার ক্লিক করুন |
| YouTube ভিডিওতে "Could not read this video" | `pip install -U yt-dlp` দিয়ে আপডেট করুন, অ্যাপ রিস্টার্ট করুন |
| "SSL CERTIFICATE_VERIFY_FAILED" error | অফিস/স্কুলের নেটওয়ার্কে proxy থাকলে এমন হতে পারে, এটা নেটওয়ার্কের সমস্যা, অ্যাপের না। নিজের নেটে চেষ্টা করুন |
| Download বাটন দেখা যাচ্ছে না | পেজ রিফ্রেশ করুন, extension চালু আছে কিনা দেখুন, ভিডিওটা চালু করুন |
| .exe বানাতে গিয়ে error | Python PATH এ আছে কিনা দেখুন, `python --version` cmd তে চালিয়ে দেখুন |
| ডাউনলোড মাঝপথে থেমে গেল | লিংকটি আবার দিন, Resume চাপুন। সার্ভার Range সাপোর্ট না করলে নতুন করে শুরু হবে |

## ভার্সন / Version

v1.0, 2026-12-07. Python 3.10+, tkinter (Python এর সাথেই আসে), yt-dlp।
