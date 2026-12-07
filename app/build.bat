@echo off
REM Build Download Manager v1 as a single Windows .exe
REM Run this ON A WINDOWS PC. Double-click build.bat, or run it in cmd.
REM Needs: Python 3.10+ installed from python.org, with "Add python to PATH" ticked.
REM Output: dist\DownloadManager.exe (single file, no install needed)

cd /d %~dp0
echo Installing dependencies...
python -m pip install --upgrade pip
python -m pip install -r requirements.txt

echo.
echo Building DownloadManager.exe (this takes a minute)...
python -m PyInstaller --noconfirm --onefile --windowed --name DownloadManager main.py

echo.
if exist dist\DownloadManager.exe (
    echo DONE. Your file is: dist\DownloadManager.exe
    echo Copy it anywhere and double-click to run. No install needed.
) else (
    echo BUILD FAILED. Check the error messages above.
)
pause
