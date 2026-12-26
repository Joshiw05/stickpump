/* Startet die Web-App: prüft den Browser, erklärt auf dem iPhone das Hinzufügen zum Home-Bildschirm und lädt dann die App. */
import { patchWebAssembly } from './wasm-fix.js';

const en = navigator.language.toLowerCase().startsWith('en');
const tr = (de, english) => (en ? english : de);
const status = document.getElementById('status');
const start = document.getElementById('start');
if (en) document.documentElement.lang = 'en';

/*
 * Demo für die Webseite (scripts/build_demo.py setzt `data-demo`): Beispieldaten, alles nur im Arbeitsspeicher.
 * Auch der localStorage ist dann eine Attrappe, die Demo hinterlässt nichts auf dem Gerät.
 */
const demo = 'demo' in document.documentElement.dataset;
if (demo) {
  const values = new Map();
  const storage = {
    get length() { return values.size; },
    key: (i) => [...values.keys()][i] ?? null,
    getItem: (key) => values.get(key) ?? null,
    setItem: (key, value) => { values.set(key, String(value)); },
    removeItem: (key) => { values.delete(key); },
  };
  // Kotlin liest die Werte wie Eigenschaften, `localStorage[key]`.
  Object.defineProperty(window, 'localStorage', { value: new Proxy(storage, { get: (target, key) => (key in target ? target[key] : values.get(key)) }) });
  // Im Telefonrahmen der Webseite steht der Hinweis daneben, allein geöffnet braucht ihn die Demo selbst.
  if (window.top === window) {
    const bar = Object.assign(document.createElement('aside'), { id: 'demo' });
    // Die Startseite bietet beides an: die APK für Android und die Web-App fürs iPhone.
    const link = Object.assign(document.createElement('a'), { href: '../', textContent: tr('Zur echten App', 'Get the real app') });
    bar.append(Object.assign(document.createElement('span'), { textContent: tr('Demo, nichts wird gespeichert', 'Demo, nothing is saved') }), link);
    document.body.prepend(bar);
    document.body.classList.add('demo');
  }
}

if (!demo && 'serviceWorker' in navigator) {
  navigator.serviceWorker.register('sw.js', { updateViaCache: 'none' }).then(watchForUpdate).catch(() => {});
  // Das iPhone hält die App oft tagelang im Hintergrund. Darum auch bei jeder Rückkehr nach einer neuen Fassung fragen.
  document.addEventListener('visibilitychange', async () => {
    if (document.visibilityState === 'visible') (await navigator.serviceWorker.getRegistration())?.update().catch(() => {});
  });
}

/*
 * Wird eine neue Fassung fertig geladen, während die App offen ist, sagt die App es an (AppUpdate) und wechselt erst auf Wunsch.
 * Beim Start wechselt switchVersion von allein. Die allererste Installation gilt nicht als Update (noch kein Controller).
 */
window.stickpumpUpdate = { ready: false };
function watchForUpdate(registration) {
  registration.addEventListener('updatefound', () => {
    const worker = registration.installing;
    worker?.addEventListener('statechange', () => {
      if (worker.state === 'installed' && navigator.serviceWorker.controller) {
        window.stickpumpUpdate.ready = true;
        window.dispatchEvent(new Event('stickpump-update'));
      }
    });
  });
}

/** Wechselt vor dem Start auf eine schon vollständig geladene neue Fassung. Liefert true, wenn die Seite dafür neu lädt. */
async function switchVersion() {
  const waiting = (await navigator.serviceWorker?.getRegistration())?.waiting;
  if (!waiting) return false;
  const changed = await new Promise((resolve) => {
    navigator.serviceWorker.addEventListener('controllerchange', () => resolve(true), { once: true });
    setTimeout(() => resolve(false), 3000);
    waiting.postMessage('activate');
  });
  if (changed) location.reload();
  return changed;
}

/*
 * Compose 1.13 setzt die Markierung manchmal auf den alten, längeren Text, wenn man markierten Text schnell überschreibt.
 * Der Browser wirft dann einen Fehler, und die ganze Oberfläche friert ein. Deshalb höchstens bis ans Textende markieren.
 */
const setSelection = Selection.prototype.setBaseAndExtent;
Selection.prototype.setBaseAndExtent = function (anchor, from, focus, to) {
  const end = (node, offset) => (node ? Math.min(offset, node.data?.length ?? node.childNodes.length) : offset);
  return setSelection.call(this, anchor, end(anchor, from), focus, end(focus, to));
};

// Der Browser meldet nur die Fenstergröße. Auf dem iPhone verdeckt die Tastatur sonst die Eingabefelder.
const app = document.getElementById('app');
const view = window.visualViewport;
if (view) {
  // iOS blendet über dem Ziffernblock eine schwebende Leiste (Pfeile, Haken) ein. Sie zählt nicht zum visualViewport und verdeckt sonst die Zeile.
  const ios = /iPhone|iPad|iPod/.test(navigator.userAgent);
  const accessory = ios ? 56 : 0;
  // „Weiter“-Leiste: Der iOS-Ziffernblock hat keine Weiter-Taste. Sie schickt Enter ans Feld (wie „Weiter“ auf Android) und lässt die Tastatur offen.
  const next = document.createElement('button');
  next.id = 'next-field';
  next.hidden = true;
  next.type = 'button';
  next.textContent = tr('Weiter', 'Next');
  const keep = (e) => e.preventDefault();
  for (const type of ['pointerdown', 'mousedown', 'touchstart']) next.addEventListener(type, keep, { passive: false });
  // Ein preventDefault auf touchstart unterdrückt den Klick, darum zählt das Loslassen.
  next.addEventListener('pointerup', () => {
    const field = focused();
    if (!field?.matches?.('[inputmode]')) return;
    for (const type of ['keydown', 'keyup']) field.dispatchEvent(new KeyboardEvent(type, { key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true, composed: true, cancelable: true }));
  });
  document.body.append(next);
  const barHeight = 52;
  /** Das Eingabefeld von Compose ist ein <span contenteditable> in einem Shadow-DOM, `document.activeElement` liefert nur den Rahmen. */
  const focused = () => { let a = document.activeElement; while (a?.shadowRoot?.activeElement) a = a.shadowRoot.activeElement; return a; };
  const numeric = () => focused()?.matches?.('[inputmode=numeric], [inputmode=decimal]');
  const fit = () => {
    const keyboard = window.innerHeight - view.height > 120;
    app.classList.toggle('keyboard', keyboard);
    const editing = keyboard && numeric();
    const height = view.height - (editing ? accessory + (ios ? barHeight : 0) : 0);
    next.hidden = !(ios && editing);
    next.style.bottom = `${window.innerHeight - view.offsetTop - view.height + accessory + 6}px`;
    app.style.height = keyboard ? `calc(${height}px - env(safe-area-inset-top) - var(--bar))` : '';
    if (view.scale === 1) window.scrollTo(0, 0);
    window.dispatchEvent(new CustomEvent('resize', { detail: 'keyboard' }));
  };
  view.addEventListener('resize', fit);
  // Wechselt der Fokus bei offener Tastatur (Pfeile, Weiter), ändert sich das Viewport nicht, die Höhe aber ggf. doch.
  document.addEventListener('focusin', () => { if (app.classList.contains('keyboard')) fit(); });
  document.addEventListener('focusout', () => setTimeout(() => { if (app.classList.contains('keyboard')) fit(); }, 50));
}

/*
 * Zwei Lücken von Compose 1.13 im Browser, beide laufen über setAttribute:
 * - inputmode="number" gibt es nicht, das iPhone zeigt dann Buchstaben statt Ziffern.
 * - Hat ein Knopf Text und ein beschriftetes Symbol, ersetzt die Beschriftung für VoiceOver den Text ("gewählt" statt "Halten, gewählt").
 */
function addText(element, label) {
  const text = [...element.childNodes].filter((n) => !n.getAttribute?.('role') && !n.ariaLabel).map((n) => n.textContent.trim()).filter(Boolean);
  // Nennt die Beschriftung den Text schon selbst, bleibt sie allein.
  if (text.length && !label.includes(text[0].split('\n')[0])) setAttribute.call(element, 'aria-label', [...text, label].join(', '));
}
const setAttribute = Element.prototype.setAttribute;
Element.prototype.setAttribute = function (name, value) {
  if (name === 'inputmode' && value === 'number') value = 'numeric';
  // Compose schreibt den Text erst nach der Beschriftung, deshalb danach ergänzen.
  if (name === 'aria-label' && value && this.style?.whiteSpace === 'pre') queueMicrotask(() => addText(this, value));
  return setAttribute.call(this, name, value);
};

function fail(text) {
  start.hidden = false;
  status.className = 'error';
  status.textContent = text;
  offerReload();
}

function offerReload() {
  if (document.getElementById('reload')) return;
  const button = Object.assign(document.createElement('button'), { id: 'reload', textContent: tr('Neu laden', 'Reload') });
  button.onclick = () => location.reload();
  status.after(button);
}

/** Erklärt einen Fehler beim Start. Der private Modus wird nur genannt, wenn der Browser den Speicher ganz verweigert. */
function explain(reason) {
  const detail = String(reason?.message ?? reason);
  // So melden WebKit („The object is in an invalid state.“) und Chrome („Access Handle…“) einen belegten Speicher.
  if (/invalid state|access handle/i.test(detail)) {
    return tr('Eine andere Stickpump-Seite hält den Speicher noch fest. Schließe andere Tabs mit Stickpump und lade neu.', 'Another Stickpump page is still using the storage. Close other tabs with Stickpump and reload.') + '\n' + detail;
  }
  const denied = /not support|security|not allowed|denied|unknown transient/i.test(detail);
  return tr('Stickpump konnte nicht starten.', 'Stickpump could not start.')
    + (denied ? ' ' + tr('In einem privaten Tab geht es nicht.', 'It does not work in a private tab.') : '') + '\n' + detail;
}

/**
 * Meldet, wenn die App läuft, aber nichts zu sehen ist: Der Browser zeichnet nicht (so äußert sich ein Fehler in Safari 27.2)
 * oder er hat die Grafik verworfen. Liefert die Funktion, die nach dem Start prüft.
 */
function watchGraphics() {
  const gl = window.WebGL2RenderingContext?.prototype;
  const names = ['drawArrays', 'drawElements', 'drawArraysInstanced', 'drawElementsInstanced', 'drawRangeElements'].filter((name) => gl?.[name]);
  const original = Object.fromEntries(names.map((name) => [name, gl[name]]));
  let drawn = names.length === 0;
  for (const name of names) {
    gl[name] = function (...args) {
      drawn = true;
      Object.assign(gl, original); // ab jetzt ohne Umweg
      return original[name].apply(this, args);
    };
  }
  return () => {
    const canvas = findCanvas(document.body);
    // preventDefault erlaubt dem Browser, die Grafik später wiederherzustellen. Ohne Ereignis auf dem iPhone prüft revive() beim Zurückkehren.
    canvas?.addEventListener('webglcontextlost', (event) => { event.preventDefault(); if (document.visibilityState === 'visible') revive(); });
    document.addEventListener('visibilitychange', () => { if (document.visibilityState === 'visible') revive(); });
    setTimeout(() => { if (!drawn) lost(); }, 4000);
  };
}
/**
 * Nach dem Entsperren hat iOS die Grafik der Seite oft verworfen: Die Seite bleibt grau, bis die App neu startet.
 * Erst wird ein Neuzeichnen angestoßen. Ist die Grafik wirklich weg, lädt die Seite einmal neu (Daten liegen in der Datenbank).
 */
function revive() {
  const canvas = findCanvas(document.body);
  if (!canvas) return;
  window.dispatchEvent(new CustomEvent('resize', { detail: 'revive' }));
  setTimeout(() => {
    const gl = canvas.getContext('webgl2') ?? canvas.getContext('webgl');
    if (!gl?.isContextLost()) return;
    const last = Number(sessionStorage.getItem('stickpump-revive') ?? 0);
    if (Date.now() - last < 10_000) return lost(); // keine Schleife
    sessionStorage.setItem('stickpump-revive', String(Date.now()));
    sessionStorage.setItem('stickpump-resume', '1'); // die App springt danach zurück ins laufende Training
    location.reload();
  }, 400);
}
/** Die Zeichenfläche liegt in einem Schatten-DOM von Compose, `querySelector` allein findet sie nicht. */
function findCanvas(root) {
  for (const element of root.querySelectorAll('*')) {
    const found = element.tagName === 'CANVAS' ? element : element.shadowRoot && findCanvas(element.shadowRoot);
    if (found) return found;
  }
  return null;
}
function lost() {
  fail(demo ? tr('Dein Browser zeigt die Demo gerade nicht an. Lade sie neu.', 'Your browser is not showing the demo right now. Please reload it.') : tr('Dein Browser zeigt die App gerade nicht an. Deine Daten sind gespeichert. Lade neu, und installiere ein iOS-Update, falls das nicht hilft.', 'Your browser is not showing the app right now. Your data is saved. Reload, and install an iOS update if that does not help.'));
}

/** Kleinstes Modul mit WasmGC. Safari kann das ab iOS 18.2. */
const modern = () => WebAssembly.validate(new Uint8Array([0, 97, 115, 109, 1, 0, 0, 0, 1, 5, 1, 95, 1, 120, 0]));

async function run() {
  document.getElementById('install').hidden = true;
  status.textContent = demo ? tr('Demo wird geladen …', 'Loading the demo …') : tr('Wird geladen …', 'Loading …');
  // Eine zweite offene Seite könnte die Datenbank nicht öffnen. Beim Neuladen gibt die alte Seite die Sperre erst nach einem Moment frei.
  const free = await new Promise((resolve) => {
    if (demo || !navigator.locks) return resolve(true); // die Demo teilt keinen Speicher
    const abort = new AbortController();
    const timer = setTimeout(() => { abort.abort(); resolve(false); }, 3000);
    navigator.locks.request('stickpump', { signal: abort.signal }, () => {
      clearTimeout(timer);
      resolve(true);
      return new Promise(() => {}); // gehört dieser Seite, bis sie geschlossen wird
    }).catch(() => {});
  });
  if (!free) return fail(tr('Stickpump ist schon in einem anderen Fenster offen. Bitte schließe es und lade diese Seite neu.', 'Stickpump is already open in another window. Please close it and reload this page.'));
  if (!demo && await switchVersion().catch(() => false)) return;

  let started = false;
  const slow = setTimeout(() => {
    status.textContent = tr('Das dauert ungewöhnlich lange. Beim ersten Start lädt Stickpump einige Megabyte.', 'This is taking unusually long. On the first start Stickpump loads several megabytes.');
    offerReload();
  }, 45_000);
  patchWebAssembly();
  const checkGraphics = watchGraphics();
  const onError = (event) => {
    if (started) return;
    clearTimeout(slow);
    fail(explain(event.reason ?? event.error ?? event.message));
  };
  window.addEventListener('unhandledrejection', onError);
  window.addEventListener('error', onError);
  window.addEventListener('stickpump-ready', () => {
    started = true;
    clearTimeout(slow);
    start.hidden = true;
    checkGraphics();
    if (!demo) globalThis.stickpump.persist().catch(() => {});
  }, { once: true });
  await import('./platform.js');
  // Wer vor oder zurück geht, lässt die Seite im Speicher des Browsers stehen. Ihr Worker hielte die Datenbank dort weiter fest,
  // und die nächste Stickpump-Seite könnte nicht starten. Er endet deshalb hier; kommt die Seite wieder, startet sie frisch.
  window.addEventListener('pagehide', (event) => { if (event.persisted) globalThis.stickpump.worker.terminate(); });
  window.addEventListener('pageshow', (event) => { if (event.persisted) location.reload(); });
  const script = document.createElement('script');
  script.src = 'stickpump.js';
  script.onerror = () => fail(tr('Keine Verbindung. Beim ersten Start braucht Stickpump Internet.', 'No connection. Stickpump needs the internet for the first start.'));
  document.head.append(script);
}

/** Der Browser und die App auf dem Home-Bildschirm haben getrennte Speicher. Wer hier anfängt, fängt dort wieder bei null an. */
function explainInstall() {
  const box = document.getElementById('install');
  // Seit iOS 16.4 können das auch Chrome, Edge und andere. Sie nennen sich in der Kennung CriOS, EdgiOS, FxiOS …
  const safari = !/(CriOS|EdgiOS|FxiOS|OPT|DuckDuckGo|GSA)\//.test(navigator.userAgent);
  const steps = tr(
    [
      safari ? 'Tippe auf „Teilen“, das Quadrat mit dem Pfeil. Siehst du es nicht, liegt es im Menü neben der Adresse (drei Striche oder drei Punkte).'
        : 'Tippe auf „Teilen“, das Quadrat mit dem Pfeil in der Adresszeile oder im Menü deines Browsers.',
      'Wähle „Zum Home-Bildschirm“. Der Eintrag steht weiter unten, manchmal erst nach dem Aufklappen der Liste.',
      'Öffne Stickpump über das neue Symbol.',
    ],
    [
      safari ? 'Tap “Share”, the square with the arrow. If you do not see it, look in the menu next to the address (three lines or three dots).'
        : 'Tap “Share”, the square with the arrow in the address bar or in your browser’s menu.',
      'Choose “Add to Home Screen”. It is further down, sometimes only after expanding the list.',
      'Open Stickpump from the new icon.',
    ],
  );
  const title = document.createElement('h2');
  title.textContent = tr('So kommt Stickpump auf dein iPhone', 'Get Stickpump on your iPhone');
  const list = document.createElement('ol');
  for (const step of steps) list.append(Object.assign(document.createElement('li'), { textContent: step }));
  const note = document.createElement('p');
  note.textContent = tr(
    'Danach läuft die App auch ohne Internet. Deine Daten bleiben auf dem iPhone. Der Browser und das Symbol speichern getrennt, fang deshalb am besten gleich mit dem Symbol an.',
    'After that the app works offline. Your data stays on your iPhone. The browser and the icon store data separately, so it is best to start with the icon.',
  );
  const anyway = document.createElement('button');
  anyway.textContent = tr('Nur kurz im Browser ansehen', 'Just take a look in the browser');
  anyway.onclick = run;
  box.append(title, list, note, anyway);
  box.hidden = false;
}

const standalone = navigator.standalone === true || ['standalone', 'minimal-ui', 'window-controls-overlay'].some((mode) => matchMedia(`(display-mode: ${mode})`).matches);
const appleTouch = 'standalone' in navigator && navigator.maxTouchPoints > 0;

// Chrome und Edge bieten die Installation nur an, solange die App fehlt. Wer sie wieder entfernt, bekommt den Hinweis also zurück.
const INSTALLED = 'stickpump-installed';
const install = { app: standalone, offer: null, installed: () => localStorage.getItem(INSTALLED) === '1' };
window.stickpumpInstall = install;
if (standalone && 'onbeforeinstallprompt' in window) localStorage.setItem(INSTALLED, '1'); // gilt auch für den normalen Tab im selben Browser
window.addEventListener('beforeinstallprompt', (event) => {
  install.offer = event;
  localStorage.removeItem(INSTALLED);
  window.dispatchEvent(new Event('stickpump-install'));
});
window.addEventListener('appinstalled', () => {
  install.offer = null;
  localStorage.setItem(INSTALLED, '1');
  window.dispatchEvent(new Event('stickpump-install'));
});

if (!window.isSecureContext) location.replace(location.href.replace(/^http:/, 'https:')); // ohne HTTPS kein Speicher und kein Offline-Start
else if (!modern() || !(demo || navigator.storage?.getDirectory)) fail(tr('Stickpump braucht mindestens iOS 18.2 oder einen aktuellen Browser.', 'Stickpump needs iOS 18.2 or later, or a current browser.'));
else if (appleTouch && !standalone && !demo) explainInstall();
else run().catch((e) => fail(String(e?.message ?? e)));
