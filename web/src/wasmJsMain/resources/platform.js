/*
 * Zugriff auf den Browser für den Kotlin-Teil (siehe `StickpumpJs` in Browser.kt). Alles bleibt auf dem Gerät:
 * Es gibt nur Anfragen an die eigene Adresse, das erzwingt auch die Content-Security-Policy in der .htaccess.
 */
import { zipSync, unzipSync, strToU8, strFromU8 } from './vendor/fflate.js';

const english = () => document.documentElement.lang === 'en';
const tr = (de, en) => (english() ? en : de);

/** Demo auf der Webseite: kein eigener Speicher, kein Teilen (siehe boot.js). */
const demo = 'demo' in document.documentElement.dataset;

// --- Einrichtung als App ---

/** Name aus `InstallWay` (Kotlin). `boot.js` hält das Angebot des Browsers fest, es kommt oft vor dem Start der App. */
function installWay() {
  const { app, installed, offer } = window.stickpumpInstall;
  if (app || installed()) return null;
  const agent = navigator.userAgent;
  if (/Android/.test(agent)) return 'ANDROID';
  if ('standalone' in navigator && navigator.maxTouchPoints > 0) return 'IPHONE';
  if (offer) return 'PROMPT';
  if (/Firefox\//.test(agent)) return 'FIREFOX';
  return /Macintosh.*Safari\//.test(agent) && !/Chrom/.test(agent) ? 'SAFARI_MAC' : 'ADDRESS_BAR';
}

// --- Datenbank-Worker ---

const worker = new Worker(demo ? 'db-worker.js?demo' : 'db-worker.js', { type: 'module' });
const channel = new MessageChannel();
worker.postMessage({ port: channel.port2 }, [channel.port2]);
let nextCall = 1;
const calls = new Map();
channel.port1.onmessage = ({ data }) => {
  if ('progress' in data) return showProgress(data.progress);
  const call = calls.get(data.id);
  calls.delete(data.id);
  if (data.error) call.reject(new Error(data.error)); else call.resolve(data.result);
};
const db = (cmd, args) => new Promise((resolve, reject) => {
  const id = nextCall++;
  calls.set(id, { resolve, reject });
  channel.port1.postMessage({ id, cmd, args });
});

// --- Kleine Fenster über der App ---

function showProgress(value) {
  const box = document.getElementById('progress');
  box.hidden = value == null;
  if (value == null) return;
  box.querySelector('span').textContent = tr('Lebensmittel werden einmalig geladen', 'Loading foods once');
  const bar = box.querySelector('progress');
  if (value >= 0) bar.value = value; else bar.removeAttribute('value');
}

/** Fenster mit einem Knopf. Safari erlaubt Teilen nur direkt nach einem Tipp, die fertige Datei braucht deshalb manchmal einen zweiten. */
function ask(text, button, action) {
  return new Promise((resolve) => {
    const dialog = document.createElement('dialog');
    const p = document.createElement('p');
    p.textContent = text;
    const row = document.createElement('div');
    const cancel = document.createElement('button');
    cancel.textContent = tr('Abbrechen', 'Cancel');
    const ok = document.createElement('button');
    ok.textContent = button;
    ok.className = 'primary';
    row.append(cancel, ok);
    dialog.append(p, row);
    const done = (result) => { dialog.close(); dialog.remove(); resolve(result); };
    cancel.onclick = () => done(false);
    dialog.oncancel = (e) => { e.preventDefault(); done(false); };
    ok.onclick = async () => { ok.disabled = true; done(await action()); };
    document.body.append(dialog);
    dialog.showModal();
  });
}

// --- Dateien ---

function download(file) {
  const a = document.createElement('a');
  a.href = URL.createObjectURL(file);
  a.download = file.name;
  a.click();
  setTimeout(() => URL.revokeObjectURL(a.href), 60_000);
  return true;
}

const touch = matchMedia('(pointer: coarse)').matches;

/** iPhone: Teilen-Blatt mit „In Dateien sichern“ (iCloud Drive). Am Computer: normaler Download. False bei Abbruch. */
async function save(file) {
  if (!touch || !navigator.canShare?.({ files: [file] })) return download(file);
  const share = () => navigator.share({ files: [file] }).then(() => true);
  try {
    return await share();
  } catch (e) {
    if (e.name === 'AbortError') return false;
  }
  return ask(
    tr(`„${file.name}“ ist fertig. Mit „In Dateien sichern“ landet sie zum Beispiel in iCloud Drive.`, `“${file.name}” is ready. “Save to Files” puts it in iCloud Drive, for example.`),
    tr('Sichern oder teilen', 'Save or share'),
    () => share().catch((e) => (e.name === 'AbortError' ? false : download(file))),
  );
}

let closePick = () => {};

/**
 * Dateiauswahl. Das Feld hängt in der Seite, bis die Datei da ist: WebKit räumt ein loses Feld weg, während auf dem iPhone die
 * Dateien-App offen ist, und die Auswahl geht ohne Meldung verloren. Ein Abbruch beendet das Warten nicht, weil iOS ihn auch
 * beim Wechsel vom Menü zur Dateien-App melden könnte. Null gibt es erst, wenn eine neue Auswahl die alte ablöst.
 */
const pick = (accept) => new Promise((resolve) => {
  closePick();
  const input = document.createElement('input');
  input.type = 'file';
  input.className = 'pick';
  input.tabIndex = -1;
  input.setAttribute('aria-hidden', 'true');
  // iOS graut Dateien mit unbekannten Endungen aus, wenn hier ein Typ steht. Nur Videos und Bilder lassen sich sinnvoll eingrenzen.
  if (/^(video|image)\//.test(accept)) input.accept = accept;
  const done = (file) => { input.remove(); closePick = () => {}; resolve(file); };
  closePick = () => done(null);
  // Manche Fassungen melden nur `input`, andere nur `change`.
  const chosen = () => { if (input.files[0]) done(input.files[0]); };
  input.addEventListener('input', chosen);
  input.addEventListener('change', chosen);
  document.body.append(input);
  input.click();
});

// --- Eigene Videos: Kopien im Browser-Speicher ---

const VIDEOS = 'stickpump-videos';
const videoKey = (uri) => '/videos/' + encodeURIComponent(uri.slice('video:'.length));

async function keepVideo(file) {
  if (demo) throw new Error(tr('Die Demo speichert keine Videos.', 'The demo does not store videos.'));
  const uri = 'video:' + crypto.randomUUID();
  await (await caches.open(VIDEOS)).put(videoKey(uri), new Response(file, { headers: { 'Content-Type': file.type || 'video/mp4' } }));
  return uri;
}

async function playVideo(uri) {
  const hit = await (await caches.open(VIDEOS)).match(videoKey(uri));
  if (!hit) return;
  const url = URL.createObjectURL(await hit.blob());
  const dialog = document.createElement('dialog');
  dialog.className = 'video';
  const video = document.createElement('video');
  Object.assign(video, { src: url, controls: true, playsInline: true, autoplay: true });
  const close = document.createElement('button');
  close.textContent = tr('Schließen', 'Close');
  close.onclick = () => dialog.close();
  dialog.onclose = () => { dialog.remove(); URL.revokeObjectURL(url); };
  dialog.append(video, close);
  document.body.append(dialog);
  dialog.showModal();
}

const VIDEO_TYPES = { mp4: 'video/mp4', mov: 'video/quicktime', webm: 'video/webm' };

/** Alle Videokopien als Einträge `videos/<Kennung>.<Endung>` für die Sicherung. Videos sind schon komprimiert, daher ohne Kompression abgelegt. */
async function readVideos() {
  const cache = await caches.open(VIDEOS);
  const files = {};
  for (const request of await cache.keys()) {
    const id = decodeURIComponent(new URL(request.url).pathname.slice('/videos/'.length));
    const response = await cache.match(request);
    if (!response || !/^[A-Za-z0-9-]{1,100}$/.test(id)) continue;
    const type = response.headers.get('Content-Type') || 'video/mp4';
    const extension = Object.keys(VIDEO_TYPES).find((e) => VIDEO_TYPES[e] === type) || 'mp4';
    files[`videos/${id}.${extension}`] = [new Uint8Array(await response.arrayBuffer()), { level: 0 }];
  }
  return files;
}

/** Videos der zuletzt geöffneten Sicherung, bis [commitRestore] sie in den Speicher legt. */
let pendingVideos = [];

async function restoreVideos() {
  const cache = await caches.open(VIDEOS);
  for (const [name, bytes] of pendingVideos) {
    const file = name.slice('videos/'.length);
    const dot = file.lastIndexOf('.');
    if (dot <= 0) continue;
    const uri = 'video:' + file.slice(0, dot);
    const type = VIDEO_TYPES[file.slice(dot + 1)] || 'video/mp4';
    await cache.put(videoKey(uri), new Response(bytes, { headers: { 'Content-Type': type } }));
  }
  pendingVideos = [];
}

/** Löscht Kopien, die keine Übung mehr nutzt. */
async function deleteUnusedVideos(used) {
  if (demo) return;
  const cache = await caches.open(VIDEOS);
  const keep = new Set(used.split('\n').filter((u) => u.startsWith('video:')).map(videoKey));
  for (const request of await cache.keys()) if (!keep.has(new URL(request.url).pathname)) await cache.delete(request);
}

// --- Bildschirm und Ton ---

let wantLock = false;
let lock = null;
async function updateLock() {
  if (wantLock && !lock && document.visibilityState === 'visible') {
    try {
      lock = await navigator.wakeLock.request('screen');
      lock.onrelease = () => { lock = null; };
      if (!wantLock) lock.release();
    } catch { /* Stromsparmodus oder nicht unterstützt */ }
  } else if (!wantLock) {
    lock?.release();
  }
}
document.addEventListener('visibilitychange', updateLock);

let audio = null;
// Ton ist erst nach einer Berührung erlaubt. „transient“ macht Musik kurz leiser, statt sie anzuhalten.
document.addEventListener('pointerdown', () => {
  if (audio) { if (audio.state !== 'running') audio.resume(); return; }
  if (!wantLock || !window.AudioContext) return;
  try { if (navigator.audioSession) navigator.audioSession.type = 'transient'; } catch { /* nur Safari */ }
  audio = new AudioContext();
}, { capture: true });

// --- Mitteilung beim Training ---
// Ohne Server geht nur eine Mitteilung, die die offene App selbst über den Service Worker zeigt (iOS ab 16.4, nur als installierte App).
// Sie steht auf dem Sperrbildschirm, solange das Training läuft; ein Tipp öffnet die App. Sie zählt nicht mit und meldet kein Pausenende.
let lastNotice = '';
const noticeAllowed = () => !demo && 'Notification' in window && Notification.permission === 'granted' && !!navigator.serviceWorker;
// Die Abfrage ist nur nach einer Berührung erlaubt. Sie kommt einmal, beim ersten Tippen im Training.
document.addEventListener('pointerup', () => {
  if (wantLock && !demo && 'Notification' in window && Notification.permission === 'default' && installWay() === null) {
    try { Notification.requestPermission(); } catch { /* alte Browser */ }
  }
}, { capture: true });
async function workoutNotice(title, text) {
  if (!noticeAllowed() || lastNotice === title + '\n' + text) return;
  lastNotice = title + '\n' + text;
  try {
    const reg = await navigator.serviceWorker.ready;
    await reg.showNotification(title, { body: text, tag: 'workout', icon: 'icons/icon-192.png', silent: true, data: { open: './' } });
  } catch { /* Mitteilung ist nur ein Zusatz */ }
}
async function closeWorkoutNotice() {
  lastNotice = '';
  try {
    const reg = await navigator.serviceWorker?.getRegistration();
    for (const n of await reg?.getNotifications({ tag: 'workout' }) ?? []) n.close();
  } catch { /* nichts zu schließen */ }
}

function restFinished() {
  navigator.vibrate?.([200, 100, 200]);
  if (!audio) return;
  [0, 0.22].forEach((delay, i) => {
    const tone = audio.createOscillator();
    const volume = audio.createGain();
    const at = audio.currentTime + delay;
    tone.frequency.value = i ? 1175 : 880;
    volume.gain.setValueAtTime(0.0001, at);
    volume.gain.exponentialRampToValueAtTime(0.5, at + 0.02);
    volume.gain.exponentialRampToValueAtTime(0.0001, at + 0.2);
    tone.connect(volume).connect(audio.destination);
    tone.start(at);
    tone.stop(at + 0.21);
  });
}

// --- Barcode ---

let decoder = null;
async function loadDecoder() {
  if (!decoder) {
    const zxing = await import('./vendor/zxing/es/reader/index.js');
    zxing.prepareZXingModule({ overrides: { locateFile: () => new URL('vendor/zxing/zxing_reader.wasm', document.baseURI).href } });
    decoder = zxing.readBarcodes;
  }
  return decoder;
}

/** Taschenlampe, nur wo die Kamera sie meldet (meist Android-Chrome, nicht Safari). Der Knopf sitzt rechts oben im Kamerabild. */
function addTorchButton(video, track) {
  if (!track?.getCapabilities?.().torch || !video.parentElement) return null;
  const german = (document.documentElement.lang || navigator.language || '').startsWith('de');
  const label = german ? 'Taschenlampe' : 'Flashlight';
  const button = document.createElement('button');
  button.type = 'button';
  button.textContent = '\u{1F526}';
  button.setAttribute('aria-label', label);
  button.setAttribute('aria-pressed', 'false');
  button.style.cssText = 'position:absolute;bottom:24px;left:50%;transform:translateX(-50%);width:56px;height:56px;border-radius:28px;border:2px solid #fff;' +
    'background:rgba(0,0,0,.5);color:#fff;font-size:22px;line-height:1;cursor:pointer;z-index:2';
  let on = false;
  button.addEventListener('click', async () => {
    try {
      await track.applyConstraints({ advanced: [{ torch: !on }] });
      on = !on;
      button.setAttribute('aria-pressed', String(on));
      button.style.background = on ? '#d9503f' : 'rgba(0,0,0,.5)';
    } catch { /* Lampe nicht verfügbar: Knopf bleibt aus */ }
  });
  video.parentElement.append(button);
  return button;
}

/** Zeigt die Kamera in [video] und meldet jeden gelesenen EAN-Code. Liefert die Funktion zum Beenden. */
async function startCamera(video, onCode) {
  const stream = await navigator.mediaDevices.getUserMedia({
    audio: false, video: { facingMode: 'environment', width: { ideal: 1280 }, height: { ideal: 720 } },
  });
  let torchButton = null;
  const stop = () => { running = false; torchButton?.remove(); stream.getTracks().forEach((t) => t.stop()); video.srcObject = null; };
  let running = true;
  try {
    video.srcObject = stream;
    await video.play();
    torchButton = addTorchButton(video, stream.getVideoTracks()[0]);
    const read = await loadDecoder();
    const canvas = document.createElement('canvas');
    const context = canvas.getContext('2d', { willReadFrequently: true });
    (async () => {
      while (running) {
        await new Promise((r) => setTimeout(r, 120));
        if (!running || !video.videoWidth || document.hidden) continue;
        const scale = Math.min(1, 960 / Math.max(video.videoWidth, video.videoHeight));
        canvas.width = video.videoWidth * scale;
        canvas.height = video.videoHeight * scale;
        context.drawImage(video, 0, 0, canvas.width, canvas.height);
        try {
          const found = await read(context.getImageData(0, 0, canvas.width, canvas.height), { formats: ['EAN-13', 'EAN-8'], tryHarder: true, maxNumberOfSymbols: 1 });
          if (running && found[0]?.isValid) onCode(found[0].text);
        } catch { /* nächstes Bild */ }
      }
    })();
    return stop;
  } catch (e) {
    stop();
    throw e;
  }
}

// --- Mitgelieferte Texte ---

const assets = new Map();
async function loadAssets(names) {
  await Promise.all(names.split('\n').map(async (name) => {
    const response = await fetch('data/' + name);
    if (!response.ok) throw new Error(`${name}: HTTP ${response.status}`);
    assets.set(name, await response.text());
  }));
}

/** Foto aus der Galerie, auf 1600 Pixel verkleinert, als JPEG in Base64. Das Neuzeichnen entfernt auch Ort und Kameradaten. */
async function readPhoto(file) {
  const image = await createImageBitmap(file, { imageOrientation: 'from-image' });
  const scale = Math.min(1, 1600 / Math.max(image.width, image.height));
  const canvas = document.createElement('canvas');
  canvas.width = Math.max(1, Math.round(image.width * scale));
  canvas.height = Math.max(1, Math.round(image.height * scale));
  canvas.getContext('2d').drawImage(image, 0, 0, canvas.width, canvas.height);
  return canvas.toDataURL('image/jpeg', 0.8).split(',')[1];
}

/** Liefert `Statuscode`, Zeilenumbruch und Antwort, oder null ohne Verbindung. */
async function postJson(url, body) {
  if (demo) return null;
  try {
    const response = await fetch(url, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body, signal: AbortSignal.timeout(60_000) });
    return response.status + '\n' + await response.text();
  } catch {
    return null;
  }
}

globalThis.stickpump = {
  worker,
  loadAssets,
  asset: (name) => assets.get(name) ?? null,
  setLanguage: (tag) => { document.documentElement.lang = tag; },
  language: () => navigator.language,

  saveText: (name, mime, text) => save(new File([text], name, { type: mime })),
  pick,
  readText: (file) => file.text(),
  readBytes: async (file) => new Uint8Array(await file.arrayBuffer()),
  keepVideo,
  playVideo,
  deleteUnusedVideos,
  readPhoto,
  postJson,
  openLink: (uri) => { window.open(uri, '_blank', 'noopener'); },

  demo,
  installWay,
  onInstallChange: (callback) => addEventListener('stickpump-install', () => callback()),
  install: () => window.stickpumpInstall.offer?.prompt(),

  isIphone: () => /iPhone|iPad/.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1),
  /** Startet einen Kurzbefehl der Kurzbefehle-App mit [text] als Eingabe. */
  runShortcut: (name, text) => {
    location.href = 'shortcuts://run-shortcut?name=' + encodeURIComponent(name) + '&input=text&text=' + encodeURIComponent(text);
  },

  // Mehrzeiliger Text: nur die Zwischenablage behält die Zeilen.
  copyText: (text) => { navigator.clipboard?.writeText(text); },
  readClipboard: (hint, ok, cancel, done) => {
    const ask = () => {
      const dialog = document.createElement('dialog');
      dialog.style.cssText = 'width:min(90vw,420px);border-radius:16px;font:16px sans-serif';
      dialog.innerHTML = '<form method="dialog"><p></p><textarea rows="8" style="width:100%;box-sizing:border-box"></textarea>'
        + '<p style="text-align:right"><button value="no"></button> <button value="yes"></button></p></form>';
      dialog.querySelector('p').textContent = hint;
      const [no, yes] = dialog.querySelectorAll('button');
      no.textContent = cancel;
      yes.textContent = ok;
      dialog.addEventListener('close', () => {
        if (dialog.returnValue === 'yes') done(dialog.querySelector('textarea').value);
        dialog.remove();
      });
      document.body.append(dialog);
      dialog.showModal();
    };
    if (navigator.clipboard?.readText) navigator.clipboard.readText().then(done, ask);
    else ask();
  },

  updateReady: () => !!window.stickpumpUpdate?.ready,
  onUpdateReady: (callback) => addEventListener('stickpump-update', () => callback()),
  /** Schaltet die fertig geladene Fassung frei und lädt neu. Ist keine da, lädt es nur neu. */
  applyUpdate: async () => {
    const waiting = (await navigator.serviceWorker?.getRegistration())?.waiting;
    if (!waiting) { location.reload(); return; }
    navigator.serviceWorker.addEventListener('controllerchange', () => location.reload(), { once: true });
    waiting.postMessage('activate');
  },

  setAwake: (on) => { wantLock = on; updateLock(); },
  restFinished,
  workoutNotice,
  closeWorkoutNotice,
  startCamera,
  hasCamera: () => !!navigator.mediaDevices?.getUserMedia,

  /** Baut die Sicherung. Der Inhalt entspricht der von Android und iOS (BackupFormat). */
  async exportBackup(manifest, preferences) {
    const bytes = await db('export');
    return zipSync({ 'manifest.json': strToU8(manifest), 'gymtracker.db': bytes, 'preferences.json': strToU8(preferences), ...(await readVideos()) });
  },
  saveBackup: (name, zip) => save(new File([zip], name, { type: 'application/zip' })),
  keepSafetyCopy: (name, zip) => db('write', { name, bytes: zip }),
  size: (bytes) => bytes.length,
  /** [limit] prüft Name und entpackte Größe jedes Eintrags und wirft bei Verstoß. */
  async openBackup(bytes, limit) {
    const entries = unzipSync(bytes, { filter: (f) => { limit(f.name, f.originalSize); return true; } });
    pendingVideos = Object.entries(entries).filter(([name]) => name.startsWith('videos/'));
    return {
      text: (name) => (entries[name] ? strFromU8(entries[name]) : null),
      header: (name) => (entries[name] ? strFromU8(entries[name].subarray(0, 16), true) : null),
      size: (name) => entries[name]?.length ?? 0,
      stage: (name) => db('stage', { bytes: entries[name] }),
    };
  },
  inspect: async (fileName, queries) => JSON.stringify(await db('inspect', { fileName, queries: queries.split('\n') })),
  unstage: () => { pendingVideos = []; return db('unstage'); },
  commitRestore: async () => { await db('commitRestore'); await restoreVideos(); },

  persist: async () => !!(await navigator.storage?.persist?.()),
  reload: () => location.reload(),
};
