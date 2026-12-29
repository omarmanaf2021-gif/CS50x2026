'use strict';
const { app, BrowserWindow, protocol, shell, Menu, dialog } = require('electron');
const path = require('path');
const fs = require('fs');
const crypto = require('crypto');
const zlib = require('zlib');

const OBF = Buffer.from('__OBF__', 'hex');
const MASK = Buffer.from('__MASK__', 'hex');
const SCHEME = 'gazalab';
const HOST = 'app';
const ED = '__ED__';
const STAGE = { upper: 'المرحلة الأساسية العليا', lower: 'المرحلة الأساسية الدنيا', secondary: 'المرحلة الثانوية' }[ED];
// لكل تطبيق بياناته الخاصة حتى لا تختلط التطبيقات الثلاثة
app.setPath('userData', path.join(app.getPath('appData'), 'Mukhtabari-' + ED));

protocol.registerSchemesAsPrivileged([{
  scheme: SCHEME,
  privileges: { standard: true, secure: true, supportFetchAPI: true, corsEnabled: true, stream: true }
}]);

const MIME = {
  html: 'text/html; charset=utf-8', htm: 'text/html; charset=utf-8', js: 'application/javascript; charset=utf-8',
  css: 'text/css; charset=utf-8', svg: 'image/svg+xml', png: 'image/png', jpg: 'image/jpeg', jpeg: 'image/jpeg',
  gif: 'image/gif', webp: 'image/webp', woff2: 'font/woff2', woff: 'font/woff', ttf: 'font/ttf',
  json: 'application/json; charset=utf-8', webmanifest: 'application/manifest+json', ico: 'image/x-icon',
  mp3: 'audio/mpeg', mp4: 'video/mp4', wav: 'audio/wav'
};

function secureRoot() {
  return app.isPackaged ? path.join(process.resourcesPath, 'secure') : path.join(__dirname, '..', 'secure');
}

function decrypt(rel) {
  const base = secureRoot();
  const file = path.normalize(path.join(base, rel));
  if (!file.startsWith(base + path.sep)) return null;
  if (!fs.existsSync(file) || !fs.statSync(file).isFile()) return null;
  const all = fs.readFileSync(file);
  const key = Buffer.alloc(OBF.length);
  for (let i = 0; i < OBF.length; i++) key[i] = OBF[i] ^ MASK[i % MASK.length];
  const d = crypto.createDecipheriv('aes-256-cbc', key, all.subarray(0, 16));
  const out = Buffer.concat([d.update(all.subarray(16)), d.final()]);
  key.fill(0);
  return zlib.gunzipSync(out);
}

function createWindow() {
  const win = new BrowserWindow({
    width: 1280, height: 820, minWidth: 360, minHeight: 500,
    backgroundColor: '#071226',
    title: 'مختبري — ' + STAGE,
    icon: path.join(__dirname, '..', 'build', 'icon.png'),
    autoHideMenuBar: true,
    show: false,
    webPreferences: {
      contextIsolation: true, nodeIntegration: false, sandbox: true,
      devTools: !app.isPackaged, spellcheck: false
    }
  });
  win.once('ready-to-show', () => { win.maximize(); win.show(); });
  win.on('page-title-updated', (e) => { e.preventDefault(); win.setTitle('مختبري — ' + STAGE); });
  win.webContents.setWindowOpenHandler(({ url }) => {
    if (url.startsWith(SCHEME + '://')) { win.loadURL(url); return { action: 'deny' }; }
    if (/^https?:/i.test(url)) shell.openExternal(url);
    return { action: 'deny' };
  });
  win.webContents.on('will-navigate', (e, url) => {
    if (!url.startsWith(SCHEME + '://')) { e.preventDefault(); if (/^https?:/i.test(url)) shell.openExternal(url); }
  });
  win.webContents.on('before-input-event', (e, input) => {
    if (input.type !== 'keyDown') return;
    const k = input.key;
    if (k === 'F11') { win.setFullScreen(!win.isFullScreen()); e.preventDefault(); }
    else if (k === 'Escape' && win.isFullScreen()) { win.setFullScreen(false); }
    else if (input.alt && k === 'ArrowLeft') { if (win.webContents.navigationHistory.canGoBack()) win.webContents.navigationHistory.goBack(); e.preventDefault(); }
    else if (app.isPackaged && (k === 'F12' || ((input.control || input.meta) && input.shift && /^[ijc]$/i.test(k)) || ((input.control || input.meta) && /^u$/i.test(k)))) e.preventDefault();
  });
  win.webContents.on('context-menu', (e) => e.preventDefault());
  win.loadURL(SCHEME + '://' + HOST + '/index.html');
}

if (!app.requestSingleInstanceLock()) app.quit();
else {
  app.on('second-instance', () => {
    const w = BrowserWindow.getAllWindows()[0];
    if (w) { if (w.isMinimized()) w.restore(); w.focus(); }
  });
  app.whenReady().then(() => {
    Menu.setApplicationMenu(null);
    protocol.handle(SCHEME, (req) => {
      try {
        const u = new URL(req.url);
        let p = decodeURIComponent(u.pathname).replace(/^\/+/, '');
        if (!p || p.endsWith('/')) p += 'index.html';
        const data = decrypt(p);
        if (!data) return new Response('Not Found', { status: 404 });
        const ext = (p.split('.').pop() || '').toLowerCase();
        return new Response(data, { status: 200, headers: { 'content-type': MIME[ext] || 'application/octet-stream' } });
      } catch (e) {
        return new Response('Error', { status: 500 });
      }
    });
    createWindow();
  });
  app.on('window-all-closed', () => app.quit());
}
