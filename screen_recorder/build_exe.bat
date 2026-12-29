@echo off
REM Build ScreenRecorder.exe on Windows. Double-click this file or run it from cmd.
cd /d "%~dp0"

echo === Installing dependencies ===
python -m pip install --upgrade pip
python -m pip install -r requirements.txt
python -m pip install pyinstaller

echo === Building ScreenRecorder.exe ===
pyinstaller --onefile --noconsole --name ScreenRecorder ^
    --collect-all pystray --collect-all PIL recorder.py

if exist dist\ScreenRecorder.exe (
    echo.
    echo SUCCESS - EXE is at: %cd%\dist\ScreenRecorder.exe
    explorer dist
) else (
    echo BUILD FAILED
)
pause
