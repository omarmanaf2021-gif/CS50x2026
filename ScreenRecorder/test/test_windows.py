"""Drives ScreenRecorder.exe on a real Windows desktop and checks the video."""
import base64, ctypes, glob, io, os, re, subprocess, sys, time
from ctypes import wintypes
import imageio_ffmpeg, numpy as np, psutil
from PIL import Image, ImageGrab

u = ctypes.windll.user32
u.SetProcessDpiAwarenessContext(ctypes.c_void_p(-4))
u.FindWindowW.restype = u.GetDlgItem.restype = wintypes.HWND
u.SendMessageW.argtypes = u.PostMessageW.argtypes = [wintypes.HWND, wintypes.UINT, ctypes.c_size_t, ctypes.c_ssize_t]
EXE = os.path.abspath(sys.argv[1])
FF = imageio_ffmpeg.get_ffmpeg_exe()
VID = os.path.join(os.environ["USERPROFILE"], "Videos")
REC, SPK, MIC = 10, 11, 12
log, failed = [], []

def check(name, ok, info=""):
    log.append(f"{'PASS' if ok else 'FAIL'} {name} {info}")
    print(log[-1], flush=True)
    if not ok: failed.append(name)

def notice(title, msg):
    print(f"::notice title={title}::" + msg.replace("%", "%25").replace("\r", "").replace("\n", "%0A"), flush=True)

def wait(f, s):
    end = time.time() + s
    while time.time() < end:
        if f(): return True
        time.sleep(.05)
    return False

def picture(title, im, width):
    im = im.convert("RGB"); im.thumbnail((width, width))
    b = io.BytesIO(); im.save(b, "JPEG", quality=60)
    notice(title, base64.b64encode(b.getvalue()).decode())

def visible_windows(pid):
    out = []
    @ctypes.WINFUNCTYPE(wintypes.BOOL, wintypes.HWND, wintypes.LPARAM)
    def cb(h, _):
        p = wintypes.DWORD(); u.GetWindowThreadProcessId(wintypes.HWND(h), ctypes.byref(p))
        if p.value == pid and u.IsWindowVisible(wintypes.HWND(h)): out.append(h)
        return True
    u.EnumWindows(cb, 0)
    return out

def ctrl(vk):
    for k, f in ((0x11, 0), (vk, 0), (vk, 2), (0x11, 2)): u.keybd_event(k, 0, f, 0); time.sleep(.03)

def ff(*a):
    return subprocess.run([FF, "-hide_banner", *a], capture_output=True)

def recording(tag, seconds, key):
    old = set(glob.glob(VID + r"\*.mp4"))
    p = psutil.Process(app.pid)
    u.PostMessageW(u.GetDlgItem(w, REC), 0xF5, 0, 0)
    check(f"{tag}: window hides", wait(lambda: not visible_windows(app.pid), 3))
    time.sleep(1); c0 = sum(p.cpu_times()[:2]); t0 = time.time()
    time.sleep(seconds / 2); shot = ImageGrab.grab(); still = not visible_windows(app.pid)
    time.sleep(seconds / 2); cpu = (sum(p.cpu_times()[:2]) - c0) / (time.time() - t0) * 100
    check(f"{tag}: nothing visible while recording", still)
    ctrl(key)
    check(f"{tag}: hotkey stops, window returns", wait(lambda: visible_windows(app.pid), 8))
    new = list(set(glob.glob(VID + r"\*.mp4")) - old)
    check(f"{tag}: one file saved", len(new) == 1, str([os.path.getsize(f) for f in new]))
    if not new: return
    info = ff("-i", new[0]).stderr.decode("utf8", "replace")
    log.extend("   " + l.strip() for l in info.splitlines() if "Duration" in l or "Stream" in l)
    r = ff("-i", new[0], "-map", "0", "-f", "null", "-").stderr.decode("utf8", "replace")
    n = int(re.findall(r"frame=\s*(\d+)", r)[-1]); h, m, s = re.search(r"Duration: (\d+):(\d+):([\d.]+)", info).groups()
    d = int(h) * 3600 + int(m) * 60 + float(s)
    check(f"{tag}: duration", abs(d - seconds - 1) < 1.5, f"{d}s")
    check(f"{tag}: frame rate", n / d > 27, f"{n} frames = {n/d:.1f} fps, cpu {cpu:.0f}% of one core ({psutil.cpu_count()} cores)")
    check(f"{tag}: no decode errors", "rror" not in r)
    raw = ff("-ss", str(d / 2), "-i", new[0], "-frames:v", "1", "-f", "image2pipe", "-c:v", "png", "-").stdout
    fr = Image.open(io.BytesIO(raw)).convert("RGB"); shot = shot.convert("RGB")
    check(f"{tag}: full screen size", fr.size == (shot.width & ~1, shot.height & ~1), f"{fr.size} vs {shot.size}")
    # The still colour patches at the top left must match a plain screenshot.
    a, b = (np.asarray(i.crop((0, 0, 400, 100)), float) for i in (fr, shot))
    check(f"{tag}: picture and colours match", abs(a - b).mean() < 6, f"mean error {abs(a-b).mean():.2f}/255")
    return fr

scene = subprocess.Popen([sys.executable, "-c", """
import tkinter as tk, time
r = tk.Tk(); r.overrideredirect(1); r.geometry('800x300+0+0'); r.attributes('-topmost', 1)
c = tk.Canvas(r, width=800, height=300, bg='white', highlightthickness=0); c.pack()
for i, k in enumerate(['red', '#00ff00', 'blue', '#808080']): c.create_rectangle(i*100, 0, i*100+100, 100, fill=k, width=0)
b = c.create_oval(0, 150, 100, 250, fill='orange'); t = c.create_text(600, 60, font=('Arial', 40))
def f():
    x = time.time() * 300 % 700; c.coords(b, x, 150, x+100, 250); c.itemconfig(t, text='%.2f' % (time.time() % 100)); r.after(15, f)
f(); r.mainloop()"""])
time.sleep(2)
app = subprocess.Popen([EXE])
w = None
def find():
    global w
    w = u.FindWindowW("SimpleScreenRecorderWindow", None); return w
check("window opens", wait(find, 10))
time.sleep(1)
def ui():
    r = wintypes.RECT(); u.GetWindowRect(w, ctypes.byref(r)); return ImageGrab.grab((r.left, r.top, r.right, r.bottom))
ui1 = ui()
fr = recording("with sound", 8, 0x38)
time.sleep(.7); ui2 = ui()
for i in (SPK,): u.SendMessageW(u.GetDlgItem(w, i), 0xF1, 0, 0)
recording("silent + numpad", 4, 0x68)
second = subprocess.run([EXE], timeout=10)
check("second launch exits, first stays", app.poll() is None)
u.PostMessageW(w, 0x10, 0, 0)
check("closes cleanly", wait(lambda: app.poll() is not None, 5), str(app.poll()))
scene.kill()
notice("results", "\n".join(log))
picture("ui1", ui1, 480); picture("ui2", ui2, 480)
if fr: picture("frame", fr, 640)
sys.exit(bool(failed))
