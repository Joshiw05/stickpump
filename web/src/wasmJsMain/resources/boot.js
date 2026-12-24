/* Startet die Web-App: prüft den Browser, erklärt auf dem iPhone das Hinzufügen zum Home-Bildschirm und lädt dann die App. */
const en = navigator.language.toLowerCase().startsWith('en');
const tr = (de, english) => (en ? english : de);
const status = document.getElementById('status');
const start = document.getElementById('start');
if (en) document.documentElement.lang = 'en';

if ('serviceWorker' in navigator) {
  navigator.serviceWorker.register('sw.js', { updateViaCache: 'none' }).catch(() => {});
  // Das iPhone hält die App oft tagelang im Hintergrund. Darum auch bei jeder Rückkehr nach einer neuen Fassung fragen.
  document.addEventListener('visibilitychange', async () => {
    if (document.visibilityState === 'visible') (await navigator.serviceWorker.getRegistration())?.update().catch(() => {});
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

// Der Browser meldet nur die Fenstergröße. Auf dem iPhone verdeckt die Tastatur sonst die Eingabefelder.
const app = document.getElementById('app');
const view = window.visualViewport;
if (view) {
  const fit = () => {
    const keyboard = window.innerHeight - view.height > 120;
    app.classList.toggle('keyboard', keyboard);
    app.style.height = keyboard ? `calc(${view.height}px - env(safe-area-inset-top))` : '';
    if (view.scale === 1) window.scrollTo(0, 0);
    window.dispatchEvent(new CustomEvent('resize', { detail: 'keyboard' }));
  };
  view.addEventListener('resize', fit);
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
}

/** Kleinstes Modul mit WasmGC. Safari kann das ab iOS 18.2. */
const modern = () => WebAssembly.validate(new Uint8Array([0, 97, 115, 109, 1, 0, 0, 0, 1, 5, 1, 95, 1, 120, 0]));

async function run() {
  document.getElementById('install').hidden = true;
  status.textContent = tr('Wird geladen …', 'Loading …');
  // Eine zweite offene Seite könnte die Datenbank nicht öffnen. Beim Neuladen gibt die alte Seite die Sperre erst nach einem Moment frei.
  const free = await new Promise((resolve) => {
    if (!navigator.locks) return resolve(true);
    const abort = new AbortController();
    const timer = setTimeout(() => { abort.abort(); resolve(false); }, 3000);
    navigator.locks.request('stickpump', { signal: abort.signal }, () => {
      clearTimeout(timer);
      resolve(true);
      return new Promise(() => {}); // gehört dieser Seite, bis sie geschlossen wird
    }).catch(() => {});
  });
  if (!free) return fail(tr('Stickpump ist schon in einem anderen Fenster offen. Bitte schließe es und lade diese Seite neu.', 'Stickpump is already open in another window. Please close it and reload this page.'));
  if (await switchVersion().catch(() => false)) return;

  let started = false;
  const onError = (event) => {
    if (started) return;
    const reason = event.reason ?? event.error ?? event.message;
    fail(tr('Stickpump konnte nicht starten. Im privaten Modus von Safari geht es nicht.', 'Stickpump could not start. It does not work in Safari private browsing.') + '\n' + (reason?.message ?? reason));
  };
  window.addEventListener('unhandledrejection', onError);
  window.addEventListener('error', onError);
  window.addEventListener('stickpump-ready', () => {
    started = true;
    start.hidden = true;
    globalThis.stickpump.persist().catch(() => {});
  }, { once: true });
  await import('./platform.js');
  const script = document.createElement('script');
  script.src = 'stickpump.js';
  script.onerror = () => fail(tr('Keine Verbindung. Beim ersten Start braucht Stickpump Internet.', 'No connection. Stickpump needs the internet for the first start.'));
  document.head.append(script);
}

/** Safari und die App auf dem Home-Bildschirm haben getrennte Speicher. Wer hier anfängt, fängt dort wieder bei null an. */
function explainInstall() {
  const box = document.getElementById('install');
  const steps = tr(
    ['Tippe unten (oder oben) auf „Teilen“, das Quadrat mit dem Pfeil.', 'Wähle „Zum Home-Bildschirm“.', 'Öffne Stickpump über das neue Symbol.'],
    ['Tap “Share”, the square with the arrow.', 'Choose “Add to Home Screen”.', 'Open Stickpump from the new icon.'],
  );
  const title = document.createElement('h2');
  title.textContent = tr('So kommt Stickpump auf dein iPhone', 'Get Stickpump on your iPhone');
  const list = document.createElement('ol');
  for (const step of steps) list.append(Object.assign(document.createElement('li'), { textContent: step }));
  const note = document.createElement('p');
  note.textContent = tr(
    'Danach läuft die App auch ohne Internet. Deine Daten bleiben auf dem iPhone. Safari und das Symbol speichern getrennt, fang deshalb am besten gleich mit dem Symbol an.',
    'After that the app works offline. Your data stays on your iPhone. Safari and the icon store data separately, so it is best to start with the icon.',
  );
  const anyway = document.createElement('button');
  anyway.textContent = tr('Nur kurz in Safari ansehen', 'Just take a look in Safari');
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
else if (!modern() || !navigator.storage?.getDirectory) fail(tr('Stickpump braucht mindestens iOS 18.2 oder einen aktuellen Browser.', 'Stickpump needs iOS 18.2 or later, or a current browser.'));
else if (appleTouch && !standalone) explainInstall();
else run().catch((e) => fail(String(e?.message ?? e)));
