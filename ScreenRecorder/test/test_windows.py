"""Drives ScreenRecorder.exe on a real Windows desktop and checks the video."""
import base64, ctypes, glob, io, os, re, subprocess, sys, threading, time, wave, winsound
from ctypes import wintypes
import imageio_ffmpeg, numpy as np, psutil, sounddevice as sd
from PIL import Image, ImageGrab

u = ctypes.windll.user32
u.SetProcessDpiAwarenessContext(ctypes.c_void_p(-4))
u.FindWindowW.restype = u.GetDlgItem.restype = wintypes.HWND
u.SendMessageW.argtypes = u.PostMessageW.argtypes = [wintypes.HWND, wintypes.UINT, ctypes.c_size_t, ctypes.c_ssize_t]
EXE = os.path.abspath(sys.argv[1])
FF = imageio_ffmpeg.get_ffmpeg_exe()
VID = os.path.join(os.environ["USERPROFILE"], "Videos")
REC, SPK, MIC = 10, 11, 12
HAVE_SOUND = "sound" in sys.argv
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

def picture(title, im, width):              # annotations hold 4096 characters each
    im = im.convert("RGB"); im.thumbnail((width, width))
    for q in range(80, 5, -5):
        b = io.BytesIO(); im.save(b, "WEBP", quality=q); s = base64.b64encode(b.getvalue()).decode()
        if len(s) <= (8000 if title == 'frame' else 12000): break
    for i in range(0, len(s), 4000): notice(f"{title}.{i // 4000}", s[i:i + 4000])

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

def tone_at(delay):
    """Flash the screen patch and start a 3 s tone at the same moment."""
    time.sleep(delay)
    open(FLASH, "w").close()
    winsound.PlaySound(TONE, winsound.SND_FILENAME)
    os.remove(FLASH)

def audio_checks(tag, path, ref):
    a = np.frombuffer(ff("-i", path, "-vn", "-ac", "1", "-ar", "48000", "-f", "s16le", "-").stdout, np.int16) / 32768
    env = np.sqrt(np.mean(a[:len(a) // 480 * 480].reshape(-1, 480) ** 2, 1))       # 10 ms steps
    on = np.where(env > .05)[0]
    check(f"{tag}: sound recorded", len(on) > 0, f"peak {abs(a).max():.2f}")
    if not len(on): return
    first, last = on[0] / 100, on[-1] / 100
    check(f"{tag}: tone length", abs(last - first - 3) < .1, f"{last - first:.2f}s of 3s")
    body = a[int((first + .1) * 48000):int((last - .1) * 48000)]
    gaps = int((env[on[0] + 5:on[-1] - 5] < .14).sum())
    allowed = max(0, gaps_in(ref[1][:, 0], ref[0])) if ref else 0
    f = abs(np.fft.rfft(body * np.hanning(len(body)))); hz = f.argmax() * 48000 / len(body)
    check(f"{tag}: pitch, no gaps", abs(hz - 440) < 1 and gaps <= allowed + (allowed > 0) * 2, f"{hz:.1f} Hz, {gaps} gaps, {allowed} in the reference, lowest {env[on[0] + 5:on[-1] - 5].min() / env[on].mean():.2f}")
    raw = ff("-i", path, "-vf", "crop=60:60:420:20,scale=1:1,format=gray", "-fps_mode", "passthrough", "-f", "rawvideo", "-").stdout
    tm = [float(x) for x in re.findall(r"pts_time:([\d.]+)", ff("-i", path, "-vf", "showinfo", "-an", "-f", "null", "-").stderr.decode("utf8", "replace"))]
    lit = [t for t, g in zip(tm, raw) if g < 100]
    check(f"{tag}: sound in sync", bool(lit) and abs(first - lit[0]) < .2, f"sound {first:.2f}s, picture {lit[0] if lit else -1:.2f}s")

def reference():
    """The same microphone, recorded at the same time by an unrelated library."""
    api = next(i for i, h in enumerate(sd.query_hostapis()) if "WASAPI" in h["name"])
    dev = sd.query_hostapis(api)["default_input_device"]; rate = int(sd.query_devices(dev)["default_samplerate"])
    return rate, sd.rec(int(6.5 * rate), rate, 1, "float32", device=dev)

def gaps_in(a, rate):
    n = rate // 100; env = np.sqrt(np.mean(a[:len(a) // n * n].reshape(-1, n) ** 2, 1)); on = np.where(env > .05)[0]
    return int((env[on[0] + 5:on[-1] - 5] < .14).sum()) if len(on) > 20 else -1

def recording(tag, seconds, key, sound=False):
    old = set(glob.glob(VID + r"\*.mp4"))
    p = psutil.Process(app.pid)
    u.PostMessageW(u.GetDlgItem(w, REC), 0xF5, 0, 0)
    check(f"{tag}: window hides", wait(lambda: not visible_windows(app.pid), 3))
    if sound: threading.Thread(target=tone_at, args=(2,)).start()
    ref = reference() if tag == "mic" and sound else None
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
    check(f"{tag}: duration", -.7 < d - seconds - 1 < 1, f"{d}s, started {seconds + 1 - d:.2f}s after the click")
    check(f"{tag}: frame rate", n / d > 27, f"{n} frames = {n/d:.1f} fps, cpu {cpu:.0f}% of one core ({psutil.cpu_count()} cores)")
    check(f"{tag}: no decode errors", "rror" not in r)
    if os.path.exists(new[0] + ".txt"): log.append(open(new[0] + ".txt").read())
    if sound: audio_checks(tag, new[0], ref)
    # Windows 10's encoder writes no colour tag, so name the matrix explicitly.
    raw = ff("-ss", str(d / 2), "-i", new[0], "-frames:v", "1", "-vf", "scale=in_color_matrix=bt709:in_range=tv", "-f", "image2pipe", "-c:v", "png", "-").stdout
    fr = Image.open(io.BytesIO(raw)).convert("RGB"); shot = shot.convert("RGB")
    check(f"{tag}: full screen size", fr.size == (shot.width & ~1, shot.height & ~1), f"{fr.size} vs {shot.size}")
    # The still colour patches at the top left must match a plain screenshot.
    a, b = (np.asarray(i.crop((0, 0, 400, 100)), float) for i in (fr, shot))
    check(f"{tag}: picture and colours match", abs(a - b).mean() < 6, f"mean error {abs(a-b).mean():.2f}/255")
    p = wintypes.POINT(); u.GetCursorPos(ctypes.byref(p))
    class CI(ctypes.Structure): _fields_ = [("n", wintypes.DWORD), ("flags", wintypes.DWORD), ("h", ctypes.c_void_p), ("x", wintypes.LONG), ("y", wintypes.LONG)]
    ci = CI(ctypes.sizeof(CI)); u.GetCursorInfo(ctypes.byref(ci))
    a, b = (np.asarray(i.crop((p.x, p.y, p.x + 12, p.y + 18)), float) for i in (fr, shot))
    check(f"{tag}: pointer drawn when shown", abs(a - b).mean() > 5 or not (ci.flags & 1 or "trace" in EXE.lower()), f"difference {abs(a-b).mean():.0f}, at {p.x},{p.y}, flags {ci.flags}")
    return fr

TMP = os.environ["TEMP"]; FLASH = os.path.join(TMP, "flash"); TONE = os.path.join(TMP, "tone.wav")
with wave.open(TONE, "wb") as f:
    f.setparams((2, 2, 48000, 0, "NONE", ""))
    f.writeframes((np.repeat(np.sin(np.arange(3 * 48000) * 2 * np.pi * 440 / 48000), 2) * 9000).astype("<i2").tobytes())
scene = subprocess.Popen([sys.executable, "-c", """
import tkinter as tk, time, os, sys
r = tk.Tk(); r.overrideredirect(1); r.geometry('800x300+0+0'); r.attributes('-topmost', 1)
c = tk.Canvas(r, width=800, height=300, bg='white', highlightthickness=0); c.pack()
for i, k in enumerate(['red', '#00ff00', 'blue', '#808080']): c.create_rectangle(i*100, 0, i*100+100, 100, fill=k, width=0)
b = c.create_oval(0, 150, 100, 250, fill='orange'); t = c.create_text(600, 60, font=('Arial', 40))
p = c.create_rectangle(400, 0, 500, 100, fill='white', width=0)
def f():
    c.itemconfig(p, fill='black' if os.path.exists(sys.argv[1]) else 'white')
    x = time.time() * 300 % 700; c.coords(b, x, 150, x+100, 250); c.itemconfig(t, text='%.2f' % (time.time() % 100)); r.after(15, f)
f(); r.mainloop()""", FLASH])
time.sleep(2)
class MK(ctypes.Structure): _fields_ = [(n, wintypes.DWORD) for n in "size flags max accel ctl r1 r2".split()]
u.SystemParametersInfoW(0x37, ctypes.sizeof(MK), ctypes.byref(MK(28, 0x83, 40, 1000)), 0)   # MouseKeys: shows the pointer on a PC with no mouse
u.SetCursorPos(250, 130)                              # on plain white, away from the moving parts
app = subprocess.Popen([EXE])
w = None
def find():
    global w
    w = u.FindWindowW("SimpleScreenRecorderWindow", None); return w
check("window opens", wait(find, 10))
u.SetWindowPos(w, None, 560, 310, 0, 0, 5)
time.sleep(1)
def ui():
    r = wintypes.RECT(); u.GetWindowRect(w, ctypes.byref(r)); return ImageGrab.grab((r.left, r.top, r.right, r.bottom))
ui1 = ui()
fr = recording("speakers", 7, 0x38, HAVE_SOUND)
time.sleep(.7); ui2 = ui()
def tick(i, on): u.SendMessageW(u.GetDlgItem(w, i), 0xF1, int(on), 0)
tick(SPK, False); tick(MIC, True)
recording("mic", 7, 0x38, HAVE_SOUND)               # the virtual cable feeds the tone back as a microphone
tick(MIC, False)
recording("silent + numpad", 3, 0x68)
if "trace" in EXE.lower():
    for f in (0, 2): u.keybd_event(0x14, 0, f, 0)
    time.sleep(.3); recording("GDI", 3, 0x38)
    for f in (0, 2): u.keybd_event(0x14, 0, f, 0)
second = subprocess.run([EXE], timeout=10)
check("second launch exits, first stays", app.poll() is None)
u.PostMessageW(w, 0x10, 0, 0)
check("closes cleanly", wait(lambda: app.poll() is not None, 5), str(app.poll()))
scene.kill()
notice("results", "\n".join(l for l in log if len("".join(log)) < 3900 or not re.match("PASS.*(hides|nothing|returns|one file|decode|screen size)", l)))
picture("ui1", ui1, 480); picture("ui2", ui2, 480)
if fr: picture("frame", fr.crop((150, 60, 550, 260)), 400)
sys.exit(bool(failed))
