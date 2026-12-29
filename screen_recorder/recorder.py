"""
Simple Windows Screen Recorder
------------------------------
- Records the full screen to an MP4 file.
- Runs quietly from the system tray (a small tray icon indicates recording is active).
- Global hotkey Ctrl+8 toggles recording start/stop.
- Right-click the tray icon for Start/Stop/Quit.

Install dependencies (Windows):
    pip install mss opencv-python numpy keyboard pystray pillow

Run:
    python recorder.py

Please only record screens you own or have permission to record.
"""

import os
import time
import threading
from datetime import datetime

import numpy as np
import cv2
import mss
import keyboard
import pystray
from PIL import Image, ImageDraw


# ---- Config ---------------------------------------------------------------

OUTPUT_DIR = os.path.join(os.path.expanduser("~"), "Videos", "ScreenRecordings")
FPS = 20
HOTKEY = "ctrl+8"

os.makedirs(OUTPUT_DIR, exist_ok=True)


# ---- Recorder -------------------------------------------------------------

class ScreenRecorder:
    def __init__(self):
        self._thread = None
        self._stop_event = threading.Event()
        self._recording = False
        self._current_file = None
        self._tray_icon = None

    def is_recording(self):
        return self._recording

    def start(self):
        if self._recording:
            return
        self._stop_event.clear()
        self._thread = threading.Thread(target=self._record_loop, daemon=True)
        self._recording = True
        self._thread.start()
        self._refresh_tray()

    def stop(self):
        if not self._recording:
            return
        self._stop_event.set()
        if self._thread is not None:
            self._thread.join(timeout=5)
        self._recording = False
        self._refresh_tray()

    def toggle(self, _=None):
        if self._recording:
            self.stop()
        else:
            self.start()

    def _record_loop(self):
        timestamp = datetime.now().strftime("%Y-%m-%d_%H-%M-%S")
        self._current_file = os.path.join(OUTPUT_DIR, f"rec_{timestamp}.mp4")

        with mss.mss() as sct:
            monitor = sct.monitors[0]  # all monitors combined
            width, height = monitor["width"], monitor["height"]

            fourcc = cv2.VideoWriter_fourcc(*"mp4v")
            writer = cv2.VideoWriter(self._current_file, fourcc, FPS, (width, height))

            if not writer.isOpened():
                self._recording = False
                return

            frame_interval = 1.0 / FPS
            next_frame_time = time.time()

            try:
                while not self._stop_event.is_set():
                    img = np.array(sct.grab(monitor))
                    frame = cv2.cvtColor(img, cv2.COLOR_BGRA2BGR)
                    writer.write(frame)

                    next_frame_time += frame_interval
                    sleep_time = next_frame_time - time.time()
                    if sleep_time > 0:
                        time.sleep(sleep_time)
                    else:
                        next_frame_time = time.time()
            finally:
                writer.release()

    def _make_icon_image(self):
        size = 64
        img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        d = ImageDraw.Draw(img)
        color = (220, 30, 30, 255) if self._recording else (120, 120, 120, 255)
        d.ellipse((6, 6, size - 6, size - 6), fill=color, outline=(255, 255, 255, 255), width=3)
        return img

    def _refresh_tray(self):
        if self._tray_icon is None:
            return
        self._tray_icon.icon = self._make_icon_image()
        self._tray_icon.title = (
            "Screen Recorder - RECORDING (Ctrl+8 to stop)"
            if self._recording
            else "Screen Recorder - idle (Ctrl+8 to start)"
        )

    def _quit(self, icon, _=None):
        if self._recording:
            self.stop()
        icon.stop()

    def run_tray(self):
        menu = pystray.Menu(
            pystray.MenuItem(
                lambda item: "Stop recording" if self._recording else "Start recording",
                self.toggle,
                default=True,
            ),
            pystray.MenuItem("Open recordings folder", lambda: os.startfile(OUTPUT_DIR)),
            pystray.MenuItem("Quit", self._quit),
        )
        self._tray_icon = pystray.Icon(
            "screen_recorder",
            self._make_icon_image(),
            "Screen Recorder - idle (Ctrl+8 to start)",
            menu,
        )
        self._tray_icon.run()


def main():
    recorder = ScreenRecorder()
    keyboard.add_hotkey(HOTKEY, recorder.toggle)
    try:
        recorder.run_tray()
    finally:
        keyboard.remove_all_hotkeys()


if __name__ == "__main__":
    main()
