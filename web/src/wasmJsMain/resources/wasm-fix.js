/*
 * Umgehung für einen Fehler in Safari 27.2 (alle Browser auf iOS 27.2, https://bugs.webkit.org/show_bug.cgi?id=329421):
 * Ruft WebAssembly eine JavaScript-Funktion auf, die als letzten Schritt direkt ins WebAssembly zurückspringt, kommen Kommazahlen
 * falsch an. Genau so ruft die App die Zeichenfunktionen von Skia auf. Skia zeichnet dann nichts, und die Seite bleibt weiß.
 * Eine Funktion dazwischen, die das Ergebnis erst in einer Variable ablegt, vermeidet den Sprung.
 * Kann weg, sobald niemand mehr iOS 27.2 nutzt oder WebKit den Fehler behoben hat. `scripts/build_pwa.py` warnt, wenn Compose steigt
 * (WASM_FIX_CHECKED_COMPOSE), damit das nicht vergessen wird.
 */
const SKIA = './skiko.mjs';

const direct = (f) => (...args) => {
  const result = f(...args); // nicht zu `return f(...args)` kürzen, das wäre wieder der fehlerhafte Sprung
  return result;
};

function withFix(imports) {
  if (!imports?.[SKIA]) return imports;
  const skia = {};
  for (const name of Object.keys(imports[SKIA])) {
    const value = imports[SKIA][name];
    skia[name] = typeof value === 'function' ? direct(value) : value;
  }
  return { ...imports, [SKIA]: skia };
}

/** Vor dem Laden von `stickpump.js` aufrufen. Andere Browser als die mit WebKit bleiben unverändert. */
export function patchWebAssembly() {
  if (!/AppleWebKit/.test(navigator.userAgent) || /Chrom(e|ium)\//.test(navigator.userAgent)) return;
  for (const name of ['instantiate', 'instantiateStreaming']) {
    const original = WebAssembly[name];
    WebAssembly[name] = (source, imports, ...options) => original.call(WebAssembly, source, withFix(imports), ...options);
  }
}
