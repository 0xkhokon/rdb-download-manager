@echo off
REM Run Download Manager v1 with Python (no .exe build needed).
REM Run this ON A WINDOWS PC. Needs Python 3.10+ and yt-dlp for videos.
cd /d %~dp0
python -m pip install -q yt-dlp
python main.py
pause
