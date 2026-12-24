// Vachur 데스크톱 (Electron)
const { app, BrowserWindow, protocol, Menu, ipcMain, session, shell } = require('electron');
const path = require('path');
const fs = require('fs');

// 창이 가려져도(OBS 캡처 중) 계속 그리기
app.commandLine.appendSwitch('disable-renderer-backgrounding');
app.commandLine.appendSwitch('disable-background-timer-throttling');
app.commandLine.appendSwitch('disable-backgrounding-occluded-windows');
app.commandLine.appendSwitch('disable-features', 'CalculateNativeWinOcclusion');
// 그래픽 드라이버가 막혀 있어도 WebGL이 되도록
app.commandLine.appendSwitch('ignore-gpu-blocklist');
app.commandLine.appendSwitch('enable-unsafe-swiftshader');

protocol.registerSchemesAsPrivileged([
  { scheme: 'app', privileges: { standard: true, secure: true, supportFetchAPI: true, corsEnabled: true, stream: true } },
]);

const APP_DIR = path.join(__dirname, 'app');
const STATE = path.join(app.getPath('userData'), 'window.json');
let win;
let alwaysOnTop = false;

function loadState() {
  try { return JSON.parse(fs.readFileSync(STATE, 'utf8')); } catch (e) { return {}; }
}
function saveState() {
  if (!win) return;
  try { fs.writeFileSync(STATE, JSON.stringify({ ...win.getNormalBounds(), alwaysOnTop })); } catch (e) {}
}

function buildMenu() {
  const tpl = [
    {
      label: '파일',
      submenu: [{ label: '종료', role: 'quit' }],
    },
    {
      label: '보기',
      submenu: [
        { label: 'UI 숨기기/보이기 (H)', click: () => win.webContents.executeJavaScript('window.vachurToggleUi && window.vachurToggleUi()') },
        { label: '항상 위에 표시', type: 'checkbox', checked: alwaysOnTop, click: m => { alwaysOnTop = m.checked; win.setAlwaysOnTop(alwaysOnTop); saveState(); } },
        { label: '전체화면', role: 'togglefullscreen' },
        { type: 'separator' },
        { label: '창 크기: 1280×720', click: () => win.setContentSize(1280, 720) },
        { label: '창 크기: 1920×1080', click: () => win.setContentSize(1920, 1080) },
        { label: '창 크기: 1080×1080 (정사각)', click: () => win.setContentSize(1080, 1080) },
        { type: 'separator' },
        { label: '새로고침', role: 'reload' },
        { label: '개발자 도구', role: 'toggleDevTools' },
      ],
    },
    {
      label: '도움말',
      submenu: [
        { label: '사용법', click: () => win.webContents.executeJavaScript("alert('카메라 시작 → 정면 보기(자동 보정)\\nH: UI 숨기기  C: 정면 보정  G/B: 그린/블루 배경\\nOBS: 윈도우 캡처 → 크로마 키(초록)')") },
      ],
    },
  ];
  Menu.setApplicationMenu(Menu.buildFromTemplate(tpl));
}

function createWindow() {
  const st = loadState();
  alwaysOnTop = !!st.alwaysOnTop;
  win = new BrowserWindow({
    width: st.width || 1280,
    height: st.height || 760,
    x: st.x, y: st.y,
    minWidth: 320, minHeight: 320,
    backgroundColor: '#111317',
    title: 'Vachur',
    icon: path.join(__dirname, 'app', 'assets', 'icon-256.png'),
    autoHideMenuBar: true,
    alwaysOnTop,
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      backgroundThrottling: false,
    },
  });
  buildMenu();
  win.loadURL('app://local/index.html');
  win.on('close', saveState);
  if (process.env.VACHUR_SMOKE) smoke();
  win.webContents.setWindowOpenHandler(({ url }) => { shell.openExternal(url); return { action: 'deny' }; });
}

app.whenReady().then(() => {
  const MIME = { '.html': 'text/html; charset=utf-8', '.js': 'text/javascript; charset=utf-8', '.mjs': 'text/javascript; charset=utf-8', '.css': 'text/css; charset=utf-8', '.json': 'application/json', '.png': 'image/png', '.wasm': 'application/wasm', '.task': 'application/octet-stream' };
  protocol.handle('app', async req => {
    const u = new URL(req.url);
    const rel = decodeURIComponent(u.pathname).replace(/^\/+/, '');
    const file = path.normalize(path.join(APP_DIR, rel));
    if (!file.startsWith(APP_DIR)) return new Response('forbidden', { status: 403 });
    try {
      const buf = await fs.promises.readFile(file);
      return new Response(buf, { headers: { 'content-type': MIME[path.extname(file).toLowerCase()] || 'application/octet-stream' } });
    } catch (e) {
      return new Response('not found', { status: 404 });
    }
  });
  const ses = session.defaultSession;
  ses.setPermissionRequestHandler((wc, perm, cb) => cb(['media', 'fullscreen', 'clipboard-sanitized-write'].includes(perm)));
  ses.setPermissionCheckHandler((wc, perm) => ['media', 'fullscreen'].includes(perm));
  ipcMain.on('toggle-fullscreen', () => win && win.setFullScreen(!win.isFullScreen()));
  ipcMain.on('ui-hidden', (e, h) => win && win.setMenuBarVisibility(!h));
  createWindow();
});

app.on('window-all-closed', () => app.quit());

// 자동 점검용 (VACHUR_SMOKE=1)
function smoke() {
  win.webContents.on('console-message', (...a) => console.log('[page]', a[2] || (a[0] && a[0].message)));
  win.webContents.on('did-finish-load', async () => {
    await new Promise(r => setTimeout(r, 3000));
    const r = await win.webContents.executeJavaScript(`(async () => {
      const out = { title: document.title, loading: document.getElementById('loading').className };
      try {
        const m = await import('./vendor/mediapipe/vision_bundle.mjs');
        const fs = await m.FilesetResolver.forVisionTasks(new URL('./vendor/mediapipe/wasm', location.href).href);
        out.mediapipe = !!fs;
        const w = await fetch('./vendor/mediapipe/wasm/vision_wasm_internal.wasm');
        out.wasmType = w.headers.get('content-type'); out.wasmOk = w.ok;
      } catch (e) { out.err = String(e); }
      out.media = !!(navigator.mediaDevices && navigator.mediaDevices.getUserMedia);
      out.secure = window.isSecureContext;
      return out;
    })()`);
    console.log('SMOKE', JSON.stringify(r));
    const img = await win.webContents.capturePage();
    fs.writeFileSync(process.env.VACHUR_SMOKE, img.toPNG());
    app.quit();
  });
}
