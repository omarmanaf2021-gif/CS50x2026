// Screen recorder for Windows 10/11 (x64).
// Records the whole monitor to an MP4 (H.264 + AAC) using only what ships with
// Windows. The window hides while recording; Ctrl+8 stops and brings it back.
#ifndef UNICODE
#define UNICODE
#endif
#ifndef _UNICODE
#define _UNICODE
#endif
#define NOMINMAX
#define WINVER 0x0A00
#define _WIN32_WINNT 0x0A00
#include <windows.h>
#include <windowsx.h>
#include <commctrl.h>
#include <shellapi.h>
#include <shlobj.h>
#include <mmsystem.h>
#include <d3d11.h>
#include <dxgi1_2.h>
#include <mfapi.h>
#include <mfidl.h>
#include <mfreadwrite.h>
#include <mferror.h>
#include <mmdeviceapi.h>
#include <audioclient.h>
#include <emmintrin.h>
#include <algorithm>
#include <string>
#include <vector>
#include <cstdint>
#include <cstdio>
#include <cstdlib>

#ifndef AUDCLNT_STREAMFLAGS_AUTOCONVERTPCM
#define AUDCLNT_STREAMFLAGS_AUTOCONVERTPCM 0x80000000
#endif
#ifndef AUDCLNT_STREAMFLAGS_SRC_DEFAULT_QUALITY
#define AUDCLNT_STREAMFLAGS_SRC_DEFAULT_QUALITY 0x08000000
#endif

static const int FPS = 30;
static const int RATE = 48000;
static const LONGLONG SEC = 10000000;         // 100 ns units
static const LONGLONG AUDIO_LAG = SEC / 5;    // audio is written this far behind video

template <class T> static void rel(T *&p) { if (p) { p->Release(); p = nullptr; } }

static LONGLONG now100() {
    static LARGE_INTEGER f = [] { LARGE_INTEGER x; QueryPerformanceFrequency(&x); return x; }();
    LARGE_INTEGER c;
    QueryPerformanceCounter(&c);
    return c.QuadPart / f.QuadPart * SEC + c.QuadPart % f.QuadPart * SEC / f.QuadPart;
}

// ---------------------------------------------------------------- Media Foundation
// Loaded at run time so that Windows "N" editions, which lack it, get a readable
// message instead of a missing-DLL error.
static struct {
    HRESULT (WINAPI *Startup)(ULONG, DWORD);
    HRESULT (WINAPI *Shutdown)();
    HRESULT (WINAPI *CreateMediaType)(IMFMediaType **);
    HRESULT (WINAPI *CreateSample)(IMFSample **);
    HRESULT (WINAPI *CreateMemoryBuffer)(DWORD, IMFMediaBuffer **);
    HRESULT (WINAPI *CreateAttributes)(IMFAttributes **, UINT32);
    HRESULT (WINAPI *CreateSinkWriter)(LPCWSTR, IMFByteStream *, IMFAttributes *, IMFSinkWriter **);
} mf;

static bool loadMF() {
    HMODULE p = LoadLibraryExW(L"mfplat.dll", nullptr, LOAD_LIBRARY_SEARCH_SYSTEM32);
    HMODULE r = LoadLibraryExW(L"mfreadwrite.dll", nullptr, LOAD_LIBRARY_SEARCH_SYSTEM32);
    if (!p || !r) return false;
#define GET(m, field, name) \
    if (!(mf.field = (decltype(mf.field))(void *)GetProcAddress(m, name))) return false
    GET(p, Startup, "MFStartup");
    GET(p, Shutdown, "MFShutdown");
    GET(p, CreateMediaType, "MFCreateMediaType");
    GET(p, CreateSample, "MFCreateSample");
    GET(p, CreateMemoryBuffer, "MFCreateMemoryBuffer");
    GET(p, CreateAttributes, "MFCreateAttributes");
    GET(r, CreateSinkWriter, "MFCreateSinkWriterFromURL");
#undef GET
    return true;
}

// ---------------------------------------------------------------- audio capture
// One WASAPI source (speakers via loopback, or the microphone). Packets are placed
// on the recording's timeline by timestamp, so gaps become silence and sync holds.
struct AudioSource {
    static const int CAP = RATE * 4;          // ring of 4 s, stereo
    bool loopback = false;
    std::vector<int16_t> ring = std::vector<int16_t>(CAP * 2);
    LONGLONG readPos = 0, writePos = 0;       // absolute frame index
    CRITICAL_SECTION cs;
    HANDLE thread = nullptr, stop = nullptr;
    LONGLONG t0 = 0;
    volatile bool everOpened = false; int packets = 0, breaks = 0; LONGLONG lo = 1 << 30, hi = -(1 << 30);

    AudioSource(bool lb) : loopback(lb) {
        InitializeCriticalSection(&cs);
        stop = CreateEventW(nullptr, TRUE, FALSE, nullptr);
    }
    ~AudioSource() {
        finish();
        CloseHandle(stop);
        DeleteCriticalSection(&cs);
    }
    void start(LONGLONG start) {
        t0 = start;
        thread = CreateThread(nullptr, 0, proc, this, 0, nullptr);
    }
    void finish() {
        if (!thread) return;
        SetEvent(stop);
        WaitForSingleObject(thread, INFINITE);
        CloseHandle(thread);
        thread = nullptr;
    }

    void put(const int16_t *s, int frames, LONGLONG t) {
        EnterCriticalSection(&cs);
        LONGLONG pos = (t - t0) * RATE / SEC;
        // Small timestamp jitter: stay contiguous. Real gap: jump.
        if (std::llabs(pos - writePos) < RATE / 20) pos = writePos;
        for (int i = 0; i < frames; i++, pos++) {
            if (pos < readPos || pos >= readPos + CAP) continue;
            int k = int(pos % CAP) * 2;
            ring[k] = s ? s[i * 2] : 0;
            ring[k + 1] = s ? s[i * 2 + 1] : 0;
        }
        writePos = pos;
        LeaveCriticalSection(&cs);
    }
    void mixInto(int32_t *out, LONGLONG from, int frames) {
        EnterCriticalSection(&cs);
        for (int i = 0; i < frames; i++) {
            int k = int((from + i) % CAP) * 2;
            out[i * 2] += ring[k];
            out[i * 2 + 1] += ring[k + 1];
            ring[k] = ring[k + 1] = 0;
        }
        readPos = from + frames;
        LeaveCriticalSection(&cs);
    }

    // Captures until told to stop or the device goes away.
    void session(IMMDeviceEnumerator *en) {
        IMMDevice *dev = nullptr;
        IAudioClient *ac = nullptr;
        IAudioCaptureClient *cap = nullptr;
        WAVEFORMATEX wf = {WAVE_FORMAT_PCM, 2, RATE, RATE * 4, 4, 16, 0};
        DWORD flags = AUDCLNT_STREAMFLAGS_AUTOCONVERTPCM | AUDCLNT_STREAMFLAGS_SRC_DEFAULT_QUALITY |
                      (loopback ? AUDCLNT_STREAMFLAGS_LOOPBACK : 0);
        HRESULT hr = en->GetDefaultAudioEndpoint(loopback ? eRender : eCapture, eConsole, &dev);
        if (SUCCEEDED(hr)) hr = dev->Activate(__uuidof(IAudioClient), CLSCTX_ALL, nullptr, (void **)&ac);
        if (SUCCEEDED(hr)) hr = ac->Initialize(AUDCLNT_SHAREMODE_SHARED, flags, SEC, 0, &wf, nullptr);
        if (SUCCEEDED(hr)) hr = ac->GetService(__uuidof(IAudioCaptureClient), (void **)&cap);
        if (SUCCEEDED(hr)) hr = ac->Start();
        if (SUCCEEDED(hr)) everOpened = true;
        while (SUCCEEDED(hr) && WaitForSingleObject(stop, 10) == WAIT_TIMEOUT) {
            UINT32 n = 0;
            while (SUCCEEDED(hr = cap->GetNextPacketSize(&n)) && n) {
                BYTE *data;
                DWORD fl;
                UINT64 qpc = 0;
                if (FAILED(hr = cap->GetBuffer(&data, &n, &fl, nullptr, &qpc))) break;
                LONGLONG now = now100(), t = (LONGLONG)qpc;
                if ((fl & AUDCLNT_BUFFERFLAGS_TIMESTAMP_ERROR) || t > now || t < now - 2 * SEC)
                    t = now - (LONGLONG)n * SEC / RATE;
                packets++; if (fl & AUDCLNT_BUFFERFLAGS_DATA_DISCONTINUITY) breaks++;
                { LONGLONG e = (t - t0) * RATE / SEC - writePos; if (packets > 5) { lo = std::min(lo, e); hi = std::max(hi, e); } }
                put(fl & AUDCLNT_BUFFERFLAGS_SILENT ? nullptr : (int16_t *)data, n, t);
                cap->ReleaseBuffer(n);
            }
        }
        if (ac) ac->Stop();
        rel(cap); rel(ac); rel(dev);
    }
    static DWORD WINAPI proc(void *p) {
        auto *a = (AudioSource *)p;
        CoInitializeEx(nullptr, COINIT_MULTITHREADED);
        SetThreadPriority(GetCurrentThread(), THREAD_PRIORITY_HIGHEST);
        IMMDeviceEnumerator *en = nullptr;
        if (SUCCEEDED(CoCreateInstance(__uuidof(MMDeviceEnumerator), nullptr, CLSCTX_ALL,
                                       __uuidof(IMMDeviceEnumerator), (void **)&en))) {
            // Reopen after e.g. headphones are plugged in and the default device changes.
            do a->session(en); while (WaitForSingleObject(a->stop, 500) == WAIT_TIMEOUT);
        }
        rel(en);
        CoUninitialize();
        return 0;
    }
};

// ---------------------------------------------------------------- pixels
// BGRA (top-down) -> NV12, BT.709 limited range. w and h are even.
static void toNV12(const uint8_t *src, int w, int h, uint8_t *dst) {
    const __m128i kY = _mm_setr_epi16(8, 79, 23, 0, 8, 79, 23, 0);       // B G R, /128
    const __m128i rnd = _mm_set1_epi32(64 + (16 << 7)), z = _mm_setzero_si128();
    const int stride = w * 4;
    for (int y = 0; y < h; y++) {
        const uint8_t *s = src + (size_t)y * stride;
        uint8_t *d = dst + (size_t)y * w;
        int x = 0;
        for (; x + 8 <= w; x += 8) {
            __m128i q[2];
            for (int k = 0; k < 2; k++) {
                __m128i p = _mm_loadu_si128((const __m128i *)(s + x * 4 + k * 16));
                __m128i a = _mm_madd_epi16(_mm_unpacklo_epi8(p, z), kY);
                __m128i b = _mm_madd_epi16(_mm_unpackhi_epi8(p, z), kY);
                __m128i sum = _mm_add_epi32(
                    _mm_castps_si128(_mm_shuffle_ps(_mm_castsi128_ps(a), _mm_castsi128_ps(b), 0x88)),
                    _mm_castps_si128(_mm_shuffle_ps(_mm_castsi128_ps(a), _mm_castsi128_ps(b), 0xDD)));
                q[k] = _mm_srai_epi32(_mm_add_epi32(sum, rnd), 7);
            }
            __m128i r = _mm_packs_epi32(q[0], q[1]);
            _mm_storel_epi64((__m128i *)(d + x), _mm_packus_epi16(r, r));
        }
        for (; x < w; x++)
            d[x] = uint8_t((8 * s[x * 4] + 79 * s[x * 4 + 1] + 23 * s[x * 4 + 2] + 64 + (16 << 7)) >> 7);
    }
    uint8_t *uv = dst + (size_t)w * h;
    for (int y = 0; y < h; y += 2) {
        const uint8_t *a = src + (size_t)y * stride, *b = a + stride;
        for (int x = 0; x < w; x += 2, a += 8, b += 8, uv += 2) {
            int B = a[0] + a[4] + b[0] + b[4], G = a[1] + a[5] + b[1] + b[5], R = a[2] + a[6] + b[2] + b[6];
            uv[0] = uint8_t((450 * B - 347 * G - 103 * R + (128 << 12) + 2048) >> 12);
            uv[1] = uint8_t((450 * R - 409 * G - 41 * B + (128 << 12) + 2048) >> 12);
        }
    }
}

// ---------------------------------------------------------------- timing
// Ordinary waits are ~15 ms coarse and Windows 11 slows down programs without a
// visible window; both would cost frames while we are hidden.
static void runAtFullSpeed() {
    struct { ULONG version, control, state; } off = {1, 1 | 4, 0};   // speed + timer throttling off
    typedef BOOL(WINAPI * Fn)(HANDLE, int, LPVOID, DWORD);
    auto f = (Fn)(void *)GetProcAddress(GetModuleHandleW(L"kernel32.dll"), "SetProcessInformation");
    if (f) f(GetCurrentProcess(), 4 /* ProcessPowerThrottling */, &off, sizeof off);
}
struct Pacer {
    HANDLE timer = CreateWaitableTimerExW(nullptr, nullptr, 2 /* high resolution */, TIMER_ALL_ACCESS);
    Pacer() { timeBeginPeriod(1); }
    ~Pacer() {
        timeEndPeriod(1);
        if (timer) CloseHandle(timer);
    }
    // Waits up to `t` (100 ns units); true when `stop` was signalled.
    bool wait(LONGLONG t, HANDLE stop) {
        if (t <= 0) return WaitForSingleObject(stop, 0) == WAIT_OBJECT_0;
        LARGE_INTEGER due;
        due.QuadPart = -t;
        if (!timer || !SetWaitableTimer(timer, &due, 0, nullptr, nullptr, FALSE))
            return WaitForSingleObject(stop, DWORD(t / 10000) + 1) == WAIT_OBJECT_0;
        HANDLE h[2] = {stop, timer};
        return WaitForMultipleObjects(2, h, FALSE, INFINITE) == WAIT_OBJECT_0;
    }
};

// ---------------------------------------------------------------- recorder
struct Options {
    bool speakers = true, mic = false;
    std::wstring monitor;                     // device name, e.g. \\.\DISPLAY1
    std::wstring file;
};
struct Result {
    HRESULT hr = S_OK;
    LONGLONG duration = 0;
    bool speakersMissing = false, micMissing = false;
};

static bool monitorRect(const std::wstring &name, RECT &r) {
    DEVMODEW dm = {};
    dm.dmSize = sizeof dm;
    if (!name.empty() && EnumDisplaySettingsW(name.c_str(), ENUM_CURRENT_SETTINGS, &dm) && dm.dmPelsWidth) {
        r = {dm.dmPosition.x, dm.dmPosition.y, dm.dmPosition.x + (LONG)dm.dmPelsWidth,
             dm.dmPosition.y + (LONG)dm.dmPelsHeight};
        return true;
    }
    r = {0, 0, GetSystemMetrics(SM_CXSCREEN), GetSystemMetrics(SM_CYSCREEN)};
    return r.right > 0;
}

// A top-down 32-bit picture GDI can draw on.
struct Canvas {
    int w = 0, h = 0;
    HDC dc = nullptr;
    HBITMAP bmp = nullptr;
    HGDIOBJ old = nullptr;
    uint8_t *bits = nullptr;

    bool resize(int nw, int nh) {
        if (dc && nw == w && nh == h) return true;
        clear();
        BITMAPINFO bi = {};
        bi.bmiHeader = {sizeof(BITMAPINFOHEADER), nw, -nh, 1, 32, BI_RGB};
        dc = CreateCompatibleDC(nullptr);
        bmp = CreateDIBSection(nullptr, &bi, DIB_RGB_COLORS, (void **)&bits, nullptr, 0);
        if (!dc || !bmp) { clear(); return false; }
        old = SelectObject(dc, bmp);
        w = nw;
        h = nh;
        return true;
    }
    void clear() {
        if (old) SelectObject(dc, old);
        if (bmp) DeleteObject(bmp);
        if (dc) DeleteDC(dc);
        dc = nullptr; bmp = nullptr; old = nullptr; bits = nullptr;
    }
    ~Canvas() { clear(); }
};

// Desktop Duplication: the fast path. Screen-to-memory BitBlt waits for the
// compositor (~30 ms a frame), which is too slow for a steady 30 fps.
struct Duplicator {
    ID3D11Device *dev = nullptr;
    ID3D11DeviceContext *ctx = nullptr;
    IDXGIOutputDuplication *dup = nullptr;
    ID3D11Texture2D *staging = nullptr;
    UINT w = 0, h = 0;

    bool open(const std::wstring &monitor) {
        close();
        IDXGIFactory1 *fac = nullptr;
        if (FAILED(CreateDXGIFactory1(__uuidof(IDXGIFactory1), (void **)&fac))) return false;
        IDXGIAdapter1 *ad = nullptr;
        for (UINT i = 0; !dup && fac->EnumAdapters1(i, &ad) == S_OK; i++, rel(ad)) {
            IDXGIOutput *out = nullptr;
            for (UINT j = 0; !dup && ad->EnumOutputs(j, &out) == S_OK; j++, rel(out)) {
                DXGI_OUTPUT_DESC d;
                if (FAILED(out->GetDesc(&d)) || monitor != d.DeviceName) continue;
                if (d.Rotation > DXGI_MODE_ROTATION_IDENTITY) continue;     // GDI handles rotated screens
                IDXGIOutput1 *o1 = nullptr;
                if (SUCCEEDED(D3D11CreateDevice(ad, D3D_DRIVER_TYPE_UNKNOWN, nullptr, D3D11_CREATE_DEVICE_BGRA_SUPPORT,
                                                nullptr, 0, D3D11_SDK_VERSION, &dev, nullptr, &ctx)) &&
                    SUCCEEDED(out->QueryInterface(__uuidof(IDXGIOutput1), (void **)&o1)))
                    o1->DuplicateOutput(dev, &dup);
                rel(o1);
                if (!dup) close();
            }
            rel(out);
        }
        rel(ad);
        rel(fac);
        if (!dup) return false;
        DXGI_OUTDUPL_DESC dd;
        dup->GetDesc(&dd);
        w = dd.ModeDesc.Width;
        h = dd.ModeDesc.Height;
        D3D11_TEXTURE2D_DESC td = {};
        td.Width = w;
        td.Height = h;
        td.MipLevels = td.ArraySize = td.SampleDesc.Count = 1;
        td.Format = DXGI_FORMAT_B8G8R8A8_UNORM;
        td.Usage = D3D11_USAGE_STAGING;
        td.CPUAccessFlags = D3D11_CPU_ACCESS_READ;
        if (dd.ModeDesc.Format != DXGI_FORMAT_B8G8R8A8_UNORM || FAILED(dev->CreateTexture2D(&td, nullptr, &staging))) {
            close();
            return false;
        }
        return true;
    }
    // Updates `c` if the screen changed. False when the duplication was lost.
    bool grab(Canvas &c) {
        IDXGIResource *res = nullptr;
        DXGI_OUTDUPL_FRAME_INFO fi;
        HRESULT hr = dup->AcquireNextFrame(0, &fi, &res);
        if (hr == DXGI_ERROR_WAIT_TIMEOUT) return true;
        if (FAILED(hr)) return false;
        ID3D11Texture2D *tex = nullptr;
        D3D11_MAPPED_SUBRESOURCE m;
        if (fi.LastPresentTime.QuadPart && SUCCEEDED(res->QueryInterface(__uuidof(ID3D11Texture2D), (void **)&tex))) {
            ctx->CopyResource(staging, tex);
            if (SUCCEEDED(hr = ctx->Map(staging, 0, D3D11_MAP_READ, 0, &m))) {
                for (UINT y = 0; y < h; y++) memcpy(c.bits + (size_t)y * w * 4, (uint8_t *)m.pData + (size_t)y * m.RowPitch, w * 4);
                ctx->Unmap(staging, 0);
            }
        }
        rel(tex);
        rel(res);
        dup->ReleaseFrame();
        return SUCCEEDED(hr);
    }
    void close() { rel(staging); rel(dup); rel(ctx); rel(dev); }
    ~Duplicator() { close(); }
};

struct Screen {
    std::wstring monitor;
    Canvas out, desk;                         // the video frame; the bare desktop
    Duplicator dup;
    bool canDup = false;
    LONGLONG retryAt = 0;

    bool open(const std::wstring &m) {
        monitor = m;
        RECT r;
        if (!monitorRect(m, r)) return false;
        // Stay inside what the Windows H.264 encoder accepts.
        double k = std::min({1.0, 4096.0 / (r.right - r.left), 2304.0 / (r.bottom - r.top)});
        if (!out.resize(int((r.right - r.left) * k) & ~1, int((r.bottom - r.top) * k) & ~1)) return false;
        SetStretchBltMode(out.dc, HALFTONE);
        canDup = dup.open(m);
#ifdef TRACE
        if (GetKeyState(VK_CAPITAL) & 1) { dup.close(); canDup = false; }
#endif
        grabGdi(r);                           // Duplication only reports changes, so start from a full picture
        return desk.dc != nullptr;
    }
    // On failure (lock screen, UAC prompt) the previous picture is kept.
    void grabGdi(const RECT &r) {
        if (!desk.resize(r.right - r.left, r.bottom - r.top)) return;
        if (HDC dc = GetDC(nullptr)) {
            BitBlt(desk.dc, 0, 0, desk.w, desk.h, dc, r.left, r.top, SRCCOPY);
            ReleaseDC(nullptr, dc);
            GdiFlush();
        }
    }
    void grab() {
        RECT r;
        if (!monitorRect(monitor, r)) return;
        if (canDup && !dup.dup && now100() >= retryAt) {    // lost, e.g. resolution change or UAC
            dup.open(monitor);
            retryAt = now100() + SEC / 2;
        }
        bool ok = false;
        if (dup.dup) {
            GdiFlush();
            bool resized = desk.w != (int)dup.w || desk.h != (int)dup.h;
            if (!resized) ok = dup.grab(desk);
            if (!ok && !resized) { dup.close(); retryAt = now100() + SEC / 10; }
        }
        if (!ok) grabGdi(r);
        if (!desk.dc) return;
        if (desk.w - out.w <= 1 && desk.h - out.h <= 1 && desk.w >= out.w && desk.h >= out.h)
            BitBlt(out.dc, 0, 0, out.w, out.h, desk.dc, 0, 0, SRCCOPY);
        else
            StretchBlt(out.dc, 0, 0, out.w, out.h, desk.dc, 0, 0, desk.w, desk.h, SRCCOPY);
        drawCursor(r);
        GdiFlush();
    }
    void drawCursor(const RECT &r) {
        CURSORINFO ci = {sizeof ci};
        ICONINFO ii;
        GetCursorInfo(&ci); ci.flags = CURSOR_SHOWING; ci.hCursor = LoadCursorW(nullptr, (LPCWSTR)IDC_ARROW);
        if ( !(ci.flags & CURSOR_SHOWING) || !ci.hCursor || !GetIconInfo(ci.hCursor, &ii)) return;
        int x = MulDiv(ci.ptScreenPos.x - r.left, out.w, desk.w & ~1) - (int)ii.xHotspot;
        int y = MulDiv(ci.ptScreenPos.y - r.top, out.h, desk.h & ~1) - (int)ii.yHotspot;
        DrawIconEx(out.dc, x, y, ci.hCursor, 0, 0, 0, nullptr, DI_NORMAL);
        if (ii.hbmMask) DeleteObject(ii.hbmMask);
        if (ii.hbmColor) DeleteObject(ii.hbmColor);
    }
};

struct Writer {
    IMFSinkWriter *sw = nullptr;
    DWORD vs = 0, as = 0;
    bool audio = false;

    HRESULT open(const std::wstring &file, int w, int h, bool withAudio, bool hardware) {
        IMFAttributes *at = nullptr;
        IMFMediaType *out = nullptr, *in = nullptr, *aout = nullptr, *ain = nullptr;
        UINT32 rate = (UINT32)std::min(30e6, std::max(3e6, (double)w * h * FPS * 0.11));
        HRESULT hr = mf.CreateAttributes(&at, 3);
#define TRY(e) if (SUCCEEDED(hr)) hr = (e)
        TRY(at->SetUINT32(MF_READWRITE_ENABLE_HARDWARE_TRANSFORMS, hardware));
        TRY(at->SetUINT32(MF_SINK_WRITER_DISABLE_THROTTLING, TRUE));
        TRY(mf.CreateSinkWriter(file.c_str(), nullptr, at, &sw));

        auto size = ((UINT64)w << 32) | (UINT32)h;
        auto colour = [&](IMFMediaType *t) {
            t->SetUINT32(MF_MT_INTERLACE_MODE, MFVideoInterlace_Progressive);
            t->SetUINT64(MF_MT_FRAME_SIZE, size);
            t->SetUINT64(MF_MT_FRAME_RATE, ((UINT64)FPS << 32) | 1);
            t->SetUINT64(MF_MT_PIXEL_ASPECT_RATIO, (1ULL << 32) | 1);
            t->SetUINT32(MF_MT_YUV_MATRIX, MFVideoTransferMatrix_BT709);
            t->SetUINT32(MF_MT_VIDEO_PRIMARIES, MFVideoPrimaries_BT709);
            t->SetUINT32(MF_MT_TRANSFER_FUNCTION, MFVideoTransFunc_709);
            t->SetUINT32(MF_MT_VIDEO_NOMINAL_RANGE, MFNominalRange_16_235);
        };
        TRY(mf.CreateMediaType(&out));
        TRY(out->SetGUID(MF_MT_MAJOR_TYPE, MFMediaType_Video));
        TRY(out->SetGUID(MF_MT_SUBTYPE, MFVideoFormat_H264));
        TRY(out->SetUINT32(MF_MT_AVG_BITRATE, rate));
        TRY(out->SetUINT32(MF_MT_MPEG2_PROFILE, 77));   // Main
        if (SUCCEEDED(hr)) colour(out);
        TRY(sw->AddStream(out, &vs));
        TRY(mf.CreateMediaType(&in));
        TRY(in->SetGUID(MF_MT_MAJOR_TYPE, MFMediaType_Video));
        TRY(in->SetGUID(MF_MT_SUBTYPE, MFVideoFormat_NV12));
        TRY(in->SetUINT32(MF_MT_DEFAULT_STRIDE, w));
        if (SUCCEEDED(hr)) colour(in);
        TRY(sw->SetInputMediaType(vs, in, nullptr));

        if (withAudio) {
            auto common = [&](IMFMediaType *t, const GUID &sub, UINT32 bytes) {
                t->SetGUID(MF_MT_MAJOR_TYPE, MFMediaType_Audio);
                t->SetGUID(MF_MT_SUBTYPE, sub);
                t->SetUINT32(MF_MT_AUDIO_BITS_PER_SAMPLE, 16);
                t->SetUINT32(MF_MT_AUDIO_SAMPLES_PER_SECOND, RATE);
                t->SetUINT32(MF_MT_AUDIO_NUM_CHANNELS, 2);
                t->SetUINT32(MF_MT_AUDIO_AVG_BYTES_PER_SECOND, bytes);
            };
            TRY(mf.CreateMediaType(&aout));
            if (SUCCEEDED(hr)) common(aout, MFAudioFormat_AAC, 20000);
            TRY(sw->AddStream(aout, &as));
            TRY(mf.CreateMediaType(&ain));
            if (SUCCEEDED(hr)) {
                common(ain, MFAudioFormat_PCM, RATE * 4);
                ain->SetUINT32(MF_MT_AUDIO_BLOCK_ALIGNMENT, 4);
                ain->SetUINT32(MF_MT_ALL_SAMPLES_INDEPENDENT, TRUE);
            }
            TRY(sw->SetInputMediaType(as, ain, nullptr));
        }
        audio = withAudio;
        TRY(sw->BeginWriting());
#undef TRY
        rel(at); rel(out); rel(in); rel(aout); rel(ain);
        return hr;
    }
    template <class F> HRESULT write(DWORD stream, DWORD bytes, LONGLONG t, LONGLONG dur, F fill) {
        IMFMediaBuffer *b = nullptr;
        IMFSample *s = nullptr;
        BYTE *p = nullptr;
        HRESULT hr = mf.CreateMemoryBuffer(bytes, &b);
        if (SUCCEEDED(hr)) hr = b->Lock(&p, nullptr, nullptr);
        if (SUCCEEDED(hr)) {
            fill(p);
            b->Unlock();
            b->SetCurrentLength(bytes);
            hr = mf.CreateSample(&s);
        }
        if (SUCCEEDED(hr)) hr = s->AddBuffer(b);
        if (SUCCEEDED(hr)) hr = s->SetSampleTime(t);
        if (SUCCEEDED(hr)) hr = s->SetSampleDuration(dur);
        if (SUCCEEDED(hr)) hr = sw->WriteSample(stream, s);
        rel(s); rel(b);
        return hr;
    }
    DWORD queuedVideoBytes() {
        MF_SINK_WRITER_STATISTICS st = {};
        st.cb = sizeof st;
        return SUCCEEDED(sw->GetStatistics(vs, &st)) ? st.dwByteCountQueued : 0;
    }
    ~Writer() { rel(sw); }
};

static Result recordOnce(const Options &o, HANDLE stop, bool hardware) {
    Result res;
    Screen scr;
    Writer out;
    if (!scr.open(o.monitor)) { res.hr = E_FAIL; return res; }
    bool audio = o.speakers || o.mic;
    if (FAILED(res.hr = out.open(o.file, scr.out.w, scr.out.h, audio, hardware))) return res;

    Pacer pacer;
    const LONGLONG t0 = now100();
    AudioSource spk(true), mic(false);
    if (o.speakers) spk.start(t0);
    if (o.mic) mic.start(t0);

    const DWORD frameBytes = scr.out.w * scr.out.h * 3 / 2;
    LONGLONG frame = -1, audioPos = 0;
    int skipped = 0;
#ifdef TRACE
    std::vector<int> late, grabT, writeT;
#endif
    std::vector<int32_t> mix;
    auto pumpAudio = [&](LONGLONG until) {          // `until` relative to t0
        const int CHUNK = RATE / 50;
        LONGLONG target = until * RATE / SEC;
        while (audio && SUCCEEDED(res.hr) && audioPos + CHUNK <= target) {
            mix.assign(CHUNK * 2, 0);
            if (o.speakers) spk.mixInto(mix.data(), audioPos, CHUNK);
            if (o.mic) mic.mixInto(mix.data(), audioPos, CHUNK);
            res.hr = out.write(out.as, CHUNK * 4, audioPos * SEC / RATE, (LONGLONG)CHUNK * SEC / RATE, [&](BYTE *p) {
                auto *q = (int16_t *)p;
                for (int i = 0; i < CHUNK * 2; i++) q[i] = (int16_t)std::max(-32768, std::min(32767, mix[i]));
            });
            audioPos += CHUNK;
        }
    };

    while (SUCCEEDED(res.hr)) {
        LONGLONG t = now100() - t0;
        LONGLONG n = t * FPS / SEC;
        if (n > frame) {
            frame = n;
            // If the encoder cannot keep up, drop frames rather than eat memory.
            if (out.queuedVideoBytes() / frameBytes >= 10 && skipped < FPS) {
                skipped++;
            } else {
                skipped = 0;
#ifdef TRACE
                LONGLONG q0 = now100(); late.push_back(int((q0 - t0 - n * SEC / FPS) / 10));
#endif
                scr.grab();
#ifdef TRACE
                LONGLONG q1 = now100(); grabT.push_back(int((q1 - q0) / 10));
#endif
                res.hr = out.write(out.vs, frameBytes, n * SEC / FPS, SEC / FPS,
                                   [&](BYTE *p) { toNV12(scr.out.bits, scr.out.w, scr.out.h, p); });
#ifdef TRACE
                writeT.push_back(int((now100() - q1) / 10));
#endif
            }
        }
        pumpAudio(now100() - t0 - AUDIO_LAG);
        LONGLONG wait = (frame + 1) * SEC / FPS - (now100() - t0);
        if (pacer.wait(wait, stop)) break;
    }
    res.duration = now100() - t0;
#ifdef TRACE
    if (FILE *f = _wfopen((o.file + L".txt").c_str(), L"w")) {
        auto st = [&](const char *n, std::vector<int> v) { std::sort(v.begin(), v.end()); size_t k = v.size();
            fprintf(f, "%s us: n=%d p50=%d p90=%d p99=%d max=%d\n", n, (int)k, v[k / 2], v[k * 9 / 10], v[k * 99 / 100], v[k - 1]); };
        for (auto *a : {&spk, &mic}) fprintf(f, "audio packets=%d breaks=%d position error=%d..%d samples\n", a->packets, a->breaks, (int)a->lo, (int)a->hi); fprintf(f, "duplication=%d\n", (int)(scr.dup.dup != nullptr)); st("late", late); st("grab", grabT); st("write", writeT); fclose(f);
    }
#endif
    if (audio && SUCCEEDED(res.hr)) {
        Sleep(100);                                 // let the last packets arrive
        pumpAudio(res.duration);
    }
    spk.finish();
    mic.finish();
    HRESULT fin = out.sw->Finalize();
    if (SUCCEEDED(res.hr)) res.hr = fin;
    res.speakersMissing = o.speakers && !spk.everOpened;
    res.micMissing = o.mic && !mic.everOpened;
    return res;
}

static Result record(const Options &o, HANDLE stop) {
    Result r;
    RECT m;
    // The software encoder is the most predictable; use the GPU for big screens only.
    bool hw = monitorRect(o.monitor, m) && (LONGLONG)(m.right - m.left) * (m.bottom - m.top) > 1920 * 1200;
    r = recordOnce(o, stop, hw);
    // Try the other encoder only when this one failed right at the start.
    if (SUCCEEDED(r.hr) || r.duration > 3 * SEC || WaitForSingleObject(stop, 0) == WAIT_OBJECT_0) return r;
    DeleteFileW(o.file.c_str());
    Result second = recordOnce(o, stop, !hw);
    if (SUCCEEDED(second.hr) || second.duration > 3 * SEC) return second;
    DeleteFileW(o.file.c_str());
    return r;                                       // the first error is the telling one
}

// ---------------------------------------------------------------- window
enum { ID_REC = 10, ID_SPK, ID_MIC, ID_OPEN, ID_FOLDER, HK_MAIN = 1, HK_NUMPAD };
static const UINT WM_DONE = WM_APP + 1, WM_SHOWUP = WM_APP + 2;
static const wchar_t *CLASS_NAME = L"SimpleScreenRecorderWindow";
static const wchar_t *TITLE = L"مسجّل الشاشة";

static HINSTANCE inst;
static HWND wnd, bRec, bSpk, bMic, bOpen, bFolder;
static HFONT fTitle, fBody, fButton, fSmall;
static HBRUSH bgBrush;
static UINT dpi = 96;
static bool recording = false, haveFile = false, statusError = false;
static std::wstring status;
static Options opt;
static HANDLE stopEvent, recThread;
static const COLORREF BG = RGB(250, 250, 251), INK = RGB(28, 30, 36), MUTED = RGB(98, 103, 115),
                      RED = RGB(208, 38, 48), RED_DOWN = RGB(168, 26, 36), LINE = RGB(214, 217, 224),
                      GREEN = RGB(22, 120, 70);

static int px(int v) { return MulDiv(v, dpi, 96); }
static RECT box(int x, int y, int w, int h) { return {px(x), px(y), px(x + w), px(y + h)}; }

static void text(HDC dc, const std::wstring &s, RECT r, HFONT f, COLORREF c, UINT fl) {
    SelectObject(dc, f);
    SetTextColor(dc, c);
    SetBkMode(dc, TRANSPARENT);
    DrawTextW(dc, s.c_str(), -1, &r, fl | DT_RTLREADING | DT_NOPREFIX);
}

static void makeFonts() {
    auto mk = [](int size, int weight) {
        return CreateFontW(-px(size), 0, 0, 0, weight, 0, 0, 0, DEFAULT_CHARSET, 0, 0, CLEARTYPE_QUALITY, 0, L"Segoe UI");
    };
    for (HFONT f : {fTitle, fBody, fButton, fSmall}) if (f) DeleteObject(f);
    fTitle = mk(24, FW_SEMIBOLD);
    fBody = mk(15, FW_NORMAL);
    fButton = mk(19, FW_SEMIBOLD);
    fSmall = mk(14, FW_NORMAL);
}

static const int W = 420, H = 372;
static void layout() {
    auto place = [](HWND h, int x, int y, int w, int ht, HFONT f) {
        MoveWindow(h, px(x), px(y), px(w), px(ht), TRUE);
        SendMessageW(h, WM_SETFONT, (WPARAM)f, TRUE);
    };
    place(bRec, 28, 104, W - 56, 60, fButton);
    place(bSpk, 28, 180, W - 56, 28, fBody);
    place(bMic, 28, 210, W - 56, 28, fBody);
    place(bOpen, W / 2 + 6, 316, W / 2 - 34, 36, fBody);
    place(bFolder, 28, 316, W / 2 - 34, 36, fBody);
}

static void setStatus(const std::wstring &s, bool error) {
    status = s;
    statusError = error;
    ShowWindow(bOpen, haveFile ? SW_SHOW : SW_HIDE);
    ShowWindow(bFolder, haveFile ? SW_SHOW : SW_HIDE);
    InvalidateRect(wnd, nullptr, TRUE);
}

static std::wstring newFileName() {
    PWSTR p = nullptr;
    std::wstring dir;
    if (SUCCEEDED(SHGetKnownFolderPath(FOLDERID_Videos, KF_FLAG_CREATE, nullptr, &p))) dir = p;
    CoTaskMemFree(p);
    if (dir.empty()) {
        wchar_t t[MAX_PATH];
        GetTempPathW(MAX_PATH, t);
        dir = t;
    }
    if (dir.back() != L'\\') dir += L'\\';
    SYSTEMTIME s;
    GetLocalTime(&s);
    wchar_t n[80];
    swprintf(n, 80, L"ScreenRecord_%04d-%02d-%02d_%02d-%02d-%02d.mp4", s.wYear, s.wMonth, s.wDay, s.wHour, s.wMinute, s.wSecond);
    return dir + n;
}

static DWORD WINAPI recordProc(void *) {
    CoInitializeEx(nullptr, COINIT_MULTITHREADED);
    Result *r = new Result;
    // Give the window time to disappear so it is not in the first frames.
    WaitForSingleObject(stopEvent, 350);
    r->hr = mf.Startup(MF_VERSION, MFSTARTUP_FULL);
    if (SUCCEEDED(r->hr)) {
        *r = record(opt, stopEvent);
        mf.Shutdown();
    }
    CoUninitialize();
    PostMessageW(wnd, WM_DONE, 0, (LPARAM)r);
    return 0;
}

static void startRecording() {
    if (recording) return;
    if (!mf.Startup && !loadMF()) {
        setStatus(L"نسختك من ويندوز (N) تنقصها حزمة الوسائط. ثبّت Media Feature Pack من الميزات الاختيارية ثم أعد المحاولة.", true);
        return;
    }
    // Never start a recording that the promised shortcut could not stop.
    if (!RegisterHotKey(wnd, HK_MAIN, MOD_CONTROL | MOD_NOREPEAT, '8')) {
        setStatus(L"لم يبدأ التسجيل: برنامج آخر يستخدم Ctrl + 8. أغلقه ثم أعد المحاولة.", true);
        return;
    }
    RegisterHotKey(wnd, HK_NUMPAD, MOD_CONTROL | MOD_NOREPEAT, VK_NUMPAD8);

    MONITORINFOEXW mi;
    mi.cbSize = sizeof mi;
    GetMonitorInfoW(MonitorFromWindow(wnd, MONITOR_DEFAULTTOPRIMARY), &mi);
    opt.monitor = mi.szDevice;
    opt.speakers = Button_GetCheck(bSpk) == BST_CHECKED;
    opt.mic = Button_GetCheck(bMic) == BST_CHECKED;
    opt.file = newFileName();
    recording = true;
    haveFile = false;
    ResetEvent(stopEvent);
    ShowWindow(wnd, SW_HIDE);
    SetThreadExecutionState(ES_CONTINUOUS | ES_SYSTEM_REQUIRED | ES_DISPLAY_REQUIRED);
    recThread = CreateThread(nullptr, 0, recordProc, nullptr, 0, nullptr);
}

static void showUp() {
    ShowWindow(wnd, SW_SHOWNORMAL);
    SetForegroundWindow(wnd);
}

static void recordingDone(Result *r) {
    WaitForSingleObject(recThread, INFINITE);
    CloseHandle(recThread);
    recThread = nullptr;
    recording = false;
    UnregisterHotKey(wnd, HK_MAIN);
    UnregisterHotKey(wnd, HK_NUMPAD);
    SetThreadExecutionState(ES_CONTINUOUS);
    wchar_t b[300];
    if (SUCCEEDED(r->hr)) {
        haveFile = true;
        int s = int(r->duration / SEC);
        swprintf(b, 300, L"تم الحفظ في مجلد الفيديو (المدة %02d:%02d:%02d)", s / 3600, s / 60 % 60, s % 60);
        std::wstring m = b;
        if (r->speakersMissing) m += L"\nلم يُسجَّل صوت الجهاز: لا يوجد مخرج صوت متاح.";
        if (r->micMissing) m += L"\nلم يُسجَّل الميكروفون: تأكد من توصيله ومن إذن الخصوصية.";
        setStatus(m, false);
    } else {
        bool full = r->hr == HRESULT_FROM_WIN32(ERROR_DISK_FULL) || r->hr == HRESULT_FROM_WIN32(ERROR_HANDLE_DISK_FULL);
        if (full) wcscpy(b, L"توقف التسجيل: القرص ممتلئ. وفّر مساحة ثم أعد المحاولة.");
        else swprintf(b, 300, L"تعذّر إكمال التسجيل (رمز الخطأ 0x%08X).", (unsigned)r->hr);
        setStatus(b, true);
    }
    delete r;
    showUp();
}

static void drawButton(const DRAWITEMSTRUCT *d) {
    bool main = d->CtlID == ID_REC, down = d->itemState & ODS_SELECTED;
    RECT r = d->rcItem;
    FillRect(d->hDC, &r, bgBrush);
    HBRUSH br = CreateSolidBrush(main ? (down ? RED_DOWN : RED) : (down ? LINE : RGB(255, 255, 255)));
    HPEN pen = CreatePen(PS_SOLID, 1, main ? (down ? RED_DOWN : RED) : LINE);
    HGDIOBJ ob = SelectObject(d->hDC, br), op = SelectObject(d->hDC, pen);
    RoundRect(d->hDC, r.left, r.top, r.right, r.bottom, px(12), px(12));
    SelectObject(d->hDC, ob);
    SelectObject(d->hDC, op);
    DeleteObject(br);
    DeleteObject(pen);
    wchar_t t[80];
    GetWindowTextW(d->hwndItem, t, 80);
    text(d->hDC, t, r, main ? fButton : fBody, main ? RGB(255, 255, 255) : INK, DT_CENTER | DT_VCENTER | DT_SINGLELINE);
    if ((d->itemState & ODS_FOCUS) && !(d->itemState & ODS_NOFOCUSRECT)) {
        InflateRect(&r, -px(5), -px(5));
        SetTextColor(d->hDC, main ? RGB(255, 255, 255) : INK);
        DrawFocusRect(d->hDC, &r);
    }
}

static LRESULT CALLBACK proc(HWND h, UINT m, WPARAM w, LPARAM l) {
    switch (m) {
    case WM_CREATE: {
        wnd = h;
        auto btn = [&](const wchar_t *t, DWORD st, int id, DWORD ex = 0) {
            return CreateWindowExW(ex, L"BUTTON", t, WS_CHILD | WS_TABSTOP | st, 0, 0, 0, 0, h, (HMENU)(INT_PTR)id, inst, nullptr);
        };
        bRec = btn(L"بدء التسجيل", WS_VISIBLE | BS_OWNERDRAW, ID_REC);
        const DWORD rtl = WS_EX_LAYOUTRTL;
        bSpk = btn(L"تسجيل صوت الجهاز", WS_VISIBLE | BS_AUTOCHECKBOX, ID_SPK, rtl);
        bMic = btn(L"تسجيل الميكروفون", WS_VISIBLE | BS_AUTOCHECKBOX, ID_MIC, rtl);
        bOpen = btn(L"تشغيل الفيديو", BS_OWNERDRAW, ID_OPEN);
        bFolder = btn(L"فتح المجلد", BS_OWNERDRAW, ID_FOLDER);
        Button_SetCheck(bSpk, BST_CHECKED);
        makeFonts();
        layout();
        return 0;
    }
    case WM_DPICHANGED: {
        dpi = HIWORD(w);
        makeFonts();
        layout();
        RECT *r = (RECT *)l;
        SetWindowPos(h, nullptr, r->left, r->top, r->right - r->left, r->bottom - r->top, SWP_NOZORDER | SWP_NOACTIVATE);
        InvalidateRect(h, nullptr, TRUE);
        return 0;
    }
    case WM_PAINT: {
        PAINTSTRUCT ps;
        HDC dc = BeginPaint(h, &ps);
        text(dc, L"تسجيل الشاشة كاملة", box(28, 18, W - 56, 36), fTitle, INK, DT_RIGHT | DT_SINGLELINE | DT_VCENTER);
        text(dc, L"تختفي هذه النافذة أثناء التسجيل. للإيقاف اضغط Ctrl + 8", box(28, 58, W - 56, 28), fBody, MUTED, DT_RIGHT | DT_SINGLELINE | DT_VCENTER);
        text(dc, status, box(28, 248, W - 56, 64), fSmall, statusError ? RED : GREEN, DT_RIGHT | DT_WORDBREAK);
        EndPaint(h, &ps);
        return 0;
    }
    case WM_CTLCOLORSTATIC:
    case WM_CTLCOLORBTN:
        SetBkColor((HDC)w, BG);
        SetTextColor((HDC)w, INK);
        return (LRESULT)bgBrush;
    case WM_DRAWITEM:
        drawButton((DRAWITEMSTRUCT *)l);
        return TRUE;
    case WM_COMMAND:
        switch (LOWORD(w)) {
        case ID_REC: startRecording(); break;
        case ID_OPEN: ShellExecuteW(h, L"open", opt.file.c_str(), nullptr, nullptr, SW_SHOWNORMAL); break;
        case ID_FOLDER: ShellExecuteW(h, nullptr, L"explorer.exe", (L"/select,\"" + opt.file + L"\"").c_str(), nullptr, SW_SHOWNORMAL); break;
        }
        return 0;
    case WM_HOTKEY:
        SetEvent(stopEvent);
        return 0;
    case WM_DONE:
        recordingDone((Result *)l);
        return 0;
    case WM_SHOWUP:                                 // the program was opened a second time
        if (recording) MessageBoxW(nullptr, L"التسجيل يعمل الآن. للإيقاف اضغط Ctrl + 8", TITLE,
                                   MB_OK | MB_ICONINFORMATION | MB_SETFOREGROUND | MB_RTLREADING | MB_RIGHT);
        else showUp();
        return 0;
    case WM_ENDSESSION:                             // sign-out or shutdown: keep the video playable
        if (w && recThread) {
            SetEvent(stopEvent);
            WaitForSingleObject(recThread, 4500);
        }
        return 0;
    case WM_CLOSE:
        if (recording) { SetEvent(stopEvent); return 0; }
        DestroyWindow(h);
        return 0;
    case WM_DESTROY:
        PostQuitMessage(0);
        return 0;
    }
    return DefWindowProcW(h, m, w, l);
}

int WINAPI wWinMain(HINSTANCE hi, HINSTANCE, PWSTR, int) {
    inst = hi;
    CreateMutexW(nullptr, FALSE, L"Local\\SimpleScreenRecorderMutex");
    if (GetLastError() == ERROR_ALREADY_EXISTS) {
        if (HWND o = FindWindowW(CLASS_NAME, nullptr)) {
            DWORD pid = 0;
            GetWindowThreadProcessId(o, &pid);
            AllowSetForegroundWindow(pid);
            PostMessageW(o, WM_SHOWUP, 0, 0);
        }
        return 0;
    }
    CoInitializeEx(nullptr, COINIT_APARTMENTTHREADED);
    INITCOMMONCONTROLSEX ic = {sizeof ic, ICC_STANDARD_CLASSES};
    InitCommonControlsEx(&ic);
    runAtFullSpeed();
    stopEvent = CreateEventW(nullptr, TRUE, FALSE, nullptr);
    bgBrush = CreateSolidBrush(BG);
    dpi = GetDpiForSystem();

    WNDCLASSEXW wc = {sizeof wc};
    wc.lpfnWndProc = proc;
    wc.hInstance = hi;
    wc.hIcon = LoadIconW(hi, MAKEINTRESOURCEW(1));
    wc.hCursor = LoadCursorW(nullptr, (LPCWSTR)IDC_ARROW);
    wc.hbrBackground = bgBrush;
    wc.lpszClassName = CLASS_NAME;
    RegisterClassExW(&wc);
    const DWORD st = WS_OVERLAPPED | WS_CAPTION | WS_SYSMENU | WS_MINIMIZEBOX | WS_CLIPCHILDREN;
    RECT r = {0, 0, px(W), px(H)}, wa;
    AdjustWindowRectExForDpi(&r, st, FALSE, 0, dpi);
    SystemParametersInfoW(SPI_GETWORKAREA, 0, &wa, 0);
    int ww = r.right - r.left, wh = r.bottom - r.top;
    CreateWindowExW(0, CLASS_NAME, TITLE, st, (wa.left + wa.right - ww) / 2, (wa.top + wa.bottom - wh) / 2, ww, wh, nullptr, nullptr, hi, nullptr);
    ShowWindow(wnd, SW_SHOWNORMAL);
    SetFocus(bRec);
    MSG m;
    while (GetMessageW(&m, nullptr, 0, 0) > 0) {
        if (IsDialogMessageW(wnd, &m)) continue;
        TranslateMessage(&m);
        DispatchMessageW(&m);
    }
    CoUninitialize();
    return 0;
}
