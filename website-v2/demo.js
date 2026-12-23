/* Stickpump-Demo: vereinfachte Nachbildung der App (Version 4.4.0) mit erfundenen Beispieldaten. */
(function () {
const ph = document.getElementById("ph");
const $ = (s) => ph.querySelector(s);
const fmt = (n, d = 0) => Number(n).toLocaleString("de-DE", { minimumFractionDigits: d, maximumFractionDigits: d });
const mm = (t) => Math.floor(t / 60) + ":" + String(t % 60).padStart(2, "0");
const esc = (s) => String(s).replace(/[&<>"]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" }[c]));

/* ---------- Daten (alles erfunden) ---------- */
const DAYS = [
  ["Brust Workout", "Dienstag", ["Schrägbankdrücken an der Multipresse", "Brustpresse sitzend", "Butterfly (Brustmaschine)", "Kabel-Crossover", "Schrägbank-Hammercurls", "Bauchmuskelmaschine (Crunch)"]],
  ["Rücken Workout", "Mittwoch", ["Latziehen – weiter Griff", "Hohes Rudern an der Hebelmaschine", "Rudern sitzend am Kabelzug", "Rückenstrecker (Hyperextensions)", "Stirndrücken liegend", "Trizepsdrücken am Kabel", "Seitheben einarmig am Kabelzug", "Schulterdrücken mit Kurzhanteln"]],
  ["Beine Workout", "Sonntag", ["Kniebeuge an der Multipresse", "Beinbeuger sitzend", "Beinstrecker", "Abduktoren an der Maschine", "Adduktoren an der Maschine", "Wadenheben stehend"]],
];
const KINDS = ["bench", "pull", "fly", "rfly", "curl", "row"];
const kindOf = (name, i) => (/Latzieh/.test(name) ? "pull" : /Rudern/.test(name) ? "row" : /Butterfly|Crossover/.test(name) ? "fly" : /curl/i.test(name) ? "curl" : /bank/i.test(name) ? "bench" : KINDS[i % KINDS.length]);
const W0 = [62.5, 45, 55, 30, 40, 35, 12.5, 18, 60, 40];
const S = {
  tab: "dash", stack: [], modal: null, toast: "",
  lev: "ov", levSex: "m", volWeek: 51,
  sets: null, ex: 0, t: 0, rest: 0, spind: "214", day: 1,
  goal: 2230, exQ: "", calSel: 19, bodyRange: 90,
  meal: 0, q: "", item: null, grams: 40, nutri: false, allN: false, coachDone: false,
  food: [[["Haferflocken", 40], ["Skyr Natur", 150]], [["Reis gekocht", 180], ["Hähnchenbrustfilet", 150]], [], [["Apfel roh", 180]]],
};
const MEALS = ["Frühstück", "Mittagessen", "Abendessen", "Snacks"];
/* je 100 g: kcal, Eiweiß, Kohlenhydrate, Fett, gesättigt, Zucker, Ballaststoffe, Salz */
const DB = {
  "Haferflocken": [372, 13.5, 58.7, 7, 1.3, 1.2, 10, 0.02], "Skyr Natur": [63, 11, 4, 0.2, 0.1, 4, 0, 0.1], "Reis gekocht": [130, 2.7, 28, 0.3, 0.1, 0, 0.4, 0],
  "Hähnchenbrustfilet": [110, 23, 0, 1.5, 0.4, 0, 0, 0.1], "Apfel roh": [52, 0.3, 14, 0.2, 0, 10, 2.4, 0], "Banane": [89, 1.1, 23, 0.3, 0.1, 12, 2.6, 0],
  "Vollkornbrot": [215, 7.5, 38, 1.5, 0.3, 3, 8, 1.2], "Magerquark": [67, 12, 4, 0.3, 0.2, 4, 0, 0.1], "Ei (gekocht)": [137, 12.5, 1, 9.3, 3, 0.6, 0, 0.4],
  "Erdnussmus": [620, 26, 10, 50, 10, 6, 7, 0.9], "Milch 1,5 %": [47, 3.4, 4.8, 1.5, 1, 4.8, 0, 0.1], "Olivenöl": [884, 0, 0, 100, 14, 0, 0, 0],
  "Haselnuss-Creme": [557, 6.8, 50.1, 35.6, 12, 48, 3, 0.1], "Cola-Mix-Limonade": [37, 0, 11, 0, 0, 10.5, 0, 0],
};
const RECENT = ["Haferflocken", "Skyr Natur", "Hähnchenbrustfilet", "Reis gekocht", "Banane", "Erdnussmus", "Vollkornbrot", "Apfel roh"];
const nut = (n, g) => DB[n].map((v) => (v * g) / 100);
const tot = () => { const t = [0, 0, 0, 0]; S.food.forEach((m) => m.forEach(([n, g]) => nut(n, g).slice(0, 4).forEach((v, i) => (t[i] += v)))); return t; };
const mealK = (i) => S.food[i].reduce((a, [n, g]) => a + nut(n, g)[0], 0);
const GP = [168, 250, 64];
function quality(n) {
  const d = DB[n], pros = [], cons = [];
  if (d[6] >= 4) pros.push("viele Ballaststoffe"); else if (d[6] >= 3) pros.push("Ballaststoffe");
  if (d[1] >= 10 && d[0] < 200) pros.push("gutes Eiweiß");
  if (d[5] > 12) cons.push("viel Zucker");
  if (d[4] > 8) cons.push("viel gesättigtes Fett"); else if (d[4] > 2.5) cons.push("etwas gesättigtes Fett");
  if (d[7] > 1) cons.push("viel Salz");
  const bad = cons.filter((c) => /viel/.test(c)).length;
  const l = bad >= 2 || d[0] > 500 ? ["Eher selten", "#d9304f"] : bad === 1 ? ["Mittel", "#f7b731"] : ["Hochwertig", "#2e9e5b"];
  return [l[0], l[1], pros, cons];
}
const seed = (n) => { let s = n; return () => ((s = (s * 16807) % 2147483647) / 2147483647); };
const series = (n, base, amp, sd) => { const r = seed(sd); let v = base; return Array.from({ length: n }, (_, i) => (v += (r() - 0.5) * amp - (v - base) * 0.06)); };

/* ---------- Bausteine ---------- */
const man = (k) => {
  const o = "#e8845f", st = (d, c = "#fff") => `<path d="${d}" stroke="${c}" stroke-width="5" stroke-linecap="round" fill="none"/>`;
  const g = {
    bench: '<rect x="8" y="48" width="48" height="4" fill="#777"/><circle cx="14" cy="38" r="6" fill="#fff"/>' + st("M20 42L44 46M44 46L54 54") + st("M26 42L30 26", o) + '<rect x="22" y="22" width="16" height="3" fill="#aaa"/>',
    pull: '<rect x="44" y="8" width="14" height="52" fill="#3c3c3c"/><circle cx="26" cy="26" r="6" fill="#fff"/>' + st("M26 32V50M26 50L18 58M26 50L36 58") + st("M26 34L38 18", o),
    fly: '<circle cx="38" cy="26" r="6" fill="#fff"/>' + st("M38 32V50M38 50L30 58M38 50L46 58") + st("M38 36L12 34M38 36L64 34", o),
    rfly: '<circle cx="38" cy="26" r="6" fill="#fff"/>' + st("M38 32V50M38 50L30 58M38 50L46 58") + st("M38 36L14 24M38 36L62 24", o),
    curl: '<path d="M12 58L42 46" stroke="#666" stroke-width="5"/><circle cx="30" cy="26" r="6" fill="#fff"/>' + st("M32 32L40 50M40 50L54 56") + st("M34 36L22 48M22 48L24 34", o),
    row: '<rect x="50" y="10" width="10" height="48" fill="#3c3c3c"/><circle cx="22" cy="24" r="6" fill="#fff"/>' + st("M24 30L30 48M30 48L46 52") + st("M26 34L44 36", o),
  };
  return `<svg viewBox="0 0 76 76" width="100%" height="100%" aria-hidden="true">${g[k]}</svg>`;
};
const I = {
  dash: '<svg width="24" height="24" viewBox="0 0 24 24" fill="currentColor"><path d="M3 3h8v10H3zM13 3h8v6h-8zM13 11h8v10h-8zM3 15h8v6H3z"/></svg>',
  work: '<svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"><path d="M7 17L17 7M4.5 14l5.5 5.5M14 4.5L19.5 10M3 16l5 5M16 3l5 5"/></svg>',
  lev: '<svg width="24" height="24" viewBox="0 0 24 24" fill="currentColor"><path d="M5 10h4v10H5zM10 4h4v16h-4zM15 13h4v7h-4z"/></svg>',
  more: '<svg width="24" height="24" viewBox="0 0 24 24" fill="currentColor"><circle cx="5" cy="12" r="2"/><circle cx="12" cy="12" r="2"/><circle cx="19" cy="12" r="2"/></svg>',
  food: '<svg width="22" height="22" viewBox="0 0 24 24" fill="currentColor"><path d="M11 9H9V2H7v7H5V2H3v7a4 4 0 003 3.9V22h2v-9.1A4 4 0 0011 9zM16 6v8h2.5v8H21V2c-2.8 0-5 2.2-5 4z"/></svg>',
  sun: '<svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><circle cx="12" cy="12" r="4"/><path d="M12 2v3M12 19v3M2 12h3M19 12h3M5 5l2 2M17 17l2 2M19 5l-2 2M7 17l-2 2"/></svg>',
  bearic: '<svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="13" r="6"/><circle cx="6.5" cy="6.5" r="2.5"/><circle cx="17.5" cy="6.5" r="2.5"/><path d="M10 14q2 2 4 0" stroke-linecap="round"/></svg>',
  cal: '<svg width="26" height="26" viewBox="0 0 24 24" fill="#f08d68"><path d="M5 3h14a2 2 0 012 2v14a2 2 0 01-2 2H5a2 2 0 01-2-2V5a2 2 0 012-2zm0 6v10h14V9zm2 2h2v2H7zm4 0h2v2h-2zm4 0h2v2h-2zM7 15h2v2H7zm4 0h2v2h-2z"/></svg>',
  body: '<svg width="26" height="26" viewBox="0 0 24 24" fill="#f08d68"><rect x="4" y="3" width="16" height="18" rx="3"/><circle cx="12" cy="8" r="1.6" fill="#262626"/></svg>',
  gear: '<svg width="26" height="26" viewBox="0 0 24 24" fill="#f08d68"><path d="M19.4 13a7.5 7.5 0 000-2l2-1.5-2-3.4-2.3.9a7 7 0 00-1.7-1L15 3.5h-4l-.4 2.5a7 7 0 00-1.7 1l-2.3-.9-2 3.4 2 1.5a7.5 7.5 0 000 2l-2 1.5 2 3.4 2.3-.9a7 7 0 001.7 1l.4 2.5h4l.4-2.5a7 7 0 001.7-1l2.3.9 2-3.4zM12 15.5a3.5 3.5 0 110-7 3.5 3.5 0 010 7z"/></svg>',
  chev: '<span class="dim" style="font-size:22px">›</span>',
};
const bear = () => `<svg viewBox="0 0 120 130" width="140" height="150" aria-hidden="true"><g stroke="#f2f2f2" stroke-width="5" stroke-linecap="round" fill="none"><circle cx="60" cy="30" r="16" fill="#2a2a2a"/><circle cx="46" cy="16" r="7" fill="#2a2a2a"/><circle cx="74" cy="16" r="7" fill="#2a2a2a"/><path d="M60 46V92M60 92L44 124M60 92L76 124"/><path d="M60 56L30 36M60 56L92 34"/><path d="M54 32q6 5 12 0" stroke-width="3"/></g><g stroke="#f2f2f2" stroke-width="4" stroke-linecap="round"><path d="M20 20h14M27 13v14M96 12h14M103 5v14M18 56h14M25 49v14M98 60h14M105 53v14"/></g></svg>`;
const bearWave = () => `<svg viewBox="0 0 100 130" width="110" height="140" aria-hidden="true"><g stroke="#f2f2f2" stroke-width="4.5" stroke-linecap="round" fill="none"><circle cx="48" cy="30" r="15" fill="#2a2a2a"/><circle cx="35" cy="17" r="7" fill="#2a2a2a"/><circle cx="61" cy="17" r="7" fill="#2a2a2a"/><path d="M48 45V92M48 92L32 124M48 92L64 124"/><path d="M48 56L24 70M48 56L68 38"/><path d="M42 32q6 5 12 0" stroke-width="3"/></g></svg>`;
const chart = (vals, color, w = 300, h = 130, dots = true, extra = "") => {
  const mn = Math.min(...vals), mx = Math.max(...vals), r = mx - mn || 1;
  const pts = vals.map((v, i) => [(i / (vals.length - 1)) * (w - 20) + 10, h - 12 - ((v - mn) / r) * (h - 24)]);
  return `<svg viewBox="0 0 ${w} ${h}" width="100%" role="img" aria-label="Verlaufsdiagramm"><g stroke="#3a3a3a" stroke-width="1">${[0.25, 0.5, 0.75].map((f) => `<path d="M10 ${h * f}H${w - 10}"/>`).join("")}</g>${extra}<polyline fill="none" stroke="${color}" stroke-width="2" stroke-linejoin="round" points="${pts.map((p) => p.join(",")).join(" ")}"/>${dots ? pts.map((p) => `<circle cx="${p[0]}" cy="${p[1]}" r="2.6" fill="${color}"/>`).join("") : ""}</svg>`;
};
const avg7 = (v) => v.map((_, i) => { const s = v.slice(Math.max(0, i - 6), i + 1); return s.reduce((a, b) => a + b, 0) / s.length; });
const WT = series(60, 77.4, 0.9, 7), BF = series(60, 16.9, 0.22, 3);
const topbar = (title, right = "") => `<div class="top" style="margin-top:6px"><button data-back aria-label="Zurück" style="font-size:26px;width:36px">←</button><span style="font-size:22px;flex:1">${title}</span>${right}</div>`;
const chipsRow = (items, cur, attr) => `<div class="chips" style="margin:6px -16px 12px">${items.map(([k, l]) => `<button class="chip ${k === cur ? "sel" : ""}" ${attr}="${k}" style="height:40px">${l}</button>`).join("")}</div>`;
const row = (a, b, sub = "") => `<div style="display:flex;justify-content:space-between;align-items:center;padding:13px 0;border-bottom:1px solid #3a3a3a"><div style="font-size:16px">${a}${sub ? `<div style="color:#4cc38a;font-size:13px">${sub}</div>` : ""}</div><div style="font-size:16px">${b}</div></div>`;
const listItem = (ic, t, s, go, tgl) => `<button class="li" ${go ? `data-go="${go}"` : ""} ${tgl ? `data-toast="${tgl}"` : ""}><span class="lic">${ic}</span><span style="flex:1;text-align:left"><b>${t}</b><span class="dim">${s}</span></span>${I.chev}</button>`;
const orange = (svg) => `<span style="color:#f08d68;display:flex">${svg}</span>`;

/* ---------- Körperkarte (Pfade: react-native-body-highlighter, MIT) ---------- */
const FRONT = { chest: "chest", abs: "abs", obliques: "abs", biceps: "arms", triceps: "arms", deltoids: "shoulders", quadriceps: "legs", adductors: "legs", calves: "legs", tibialis: "legs", forearm: "arms", trapezius: "back" };
const BACK = { trapezius: "back", deltoids: "shoulders", "upper-back": "back", triceps: "arms", "lower-back": "back", forearm: "arms", gluteal: "legs", adductors: "legs", hamstring: "legs", calves: "legs" };
const LCOL = { chest: "#4b69b8", arms: "#6f8fd6", shoulders: "#4b69b8", legs: "#a9bdf0", back: "#3c5aa8", abs: "#2f4a92" };
const VCOL = { chest: "#2e9e5b", arms: "#2e9e5b", shoulders: "#8fd0a5", legs: "#f0a830", back: "#f0a830", abs: "#2e9e5b" };
function bodyMap(cols) {
  const side = (name, vb) => `<svg viewBox="${vb}" style="width:50%" aria-hidden="true">${Object.entries(window.BODYMAP[name]).map(([slug, ps]) => { const g = (name === "front" ? FRONT : BACK)[slug]; return ps.map((d) => `<path d="${d}" fill="${(g && cols[g]) || "#3a3a3a"}" stroke="#555" stroke-width="1.5"/>`).join(""); }).join("")}</svg>`;
  return `<div style="display:flex;gap:4px;margin:10px 0">${side("front", "0 0 724 1448")}${side("back", "724 0 724 1448")}</div><div class="dim" style="font-size:11px;margin-bottom:10px">Körperkarte: react-native-body-highlighter © 2022 ELABBASSI Hicham (MIT-Lizenz)</div>`;
}

/* ---------- Bildschirme ---------- */
const scr = {};
scr.dash = () => {
  const d = DAYS[S.day];
  const steps = [3200, 5400, 7900, 6100, 9800, 4100, 6482], lbl = ["Do", "Fr", "Sa", "So", "Mo", "Di", "Heute"];
  const trained = [[2, 3], [3, 0], [3, 2], [2, 4], [2, 5], [1, 1], [1, 3], [0, 5]];
  let g = ""; for (let r = 0; r < 5; r++) for (let c = 0; c < 7; c++) g += `<i style="background:${trained.some((x) => x[0] === r && x[1] === c) ? "#ff8a65" : "#3a3a3a"}"></i>`;
  return `<div style="display:flex;align-items:center;justify-content:space-between"><h2>Dashboard</h2><button class="sw" style="width:48px;height:48px;margin-top:8px" data-nutri aria-label="Zur Ernährung wechseln">${I.food}</button></div>
  <div class="card" style="padding:18px 16px"><div style="font-weight:500">Heute · Mittwoch</div><div style="font-size:24px;margin:10px 0 2px">${d[0]}</div><div class="dim sm">Trainingswoche (Push/Pull/Beine) · Woche 1/1 · ${d[2].length} Übungen</div><button class="pill" data-modal="start">Training starten</button><button style="display:block;margin:16px 4px 4px;font-weight:500" data-modal="start">Anderes Training wählen</button></div>
  <div class="dim" style="margin:4px 8px 10px;font-size:13px">Gym: Mein Gym</div><button class="pill out" data-modal="start" style="margin:0 0 20px">Freies Training</button>
  <div style="font-size:20px;font-weight:500;margin:0 6px 10px">Überblick</div>
  <div class="tiles"><div class="tile"><b>Trainings</b><span class="dim sm">Letzte 5 Wochen</span><div class="wk">${"MoDiMiDoFrSaSo".match(/../g).map((x) => `<span>${x}</span>`).join("")}${g}</div><div class="sp"></div><div class="tfoot"><b style="font-size:22px">0</b> <span class="dim">diese Woche</span> <span style="float:right" class="dim">›</span></div></div>
  <div class="tile" data-go="bodydata" role="button" tabindex="0"><b>Gewichtstrend</b><span class="dim sm">Körpergewicht</span>${chart(WT.slice(-10), "#9d8df0", 120, 70)}<div class="sp"></div><div class="tfoot"><b style="font-size:22px">${fmt(WT[59], 1)}</b> <span class="dim">kg</span> <span style="float:right" class="dim">›</span></div></div></div>
  <div class="card" style="margin-top:12px" data-go="body" role="button" tabindex="0"><b style="font-size:19px;font-weight:500">Körperzusammensetzung</b><div class="dim sm" style="margin-bottom:10px">Letzte Messung · 23.12.2026</div><div style="display:flex;gap:30px"><div><div class="dim sm">Fettanteil</div><div style="font-size:30px">${fmt(BF[59], 1)} %</div><div style="color:#4cc38a;font-size:12px">−0,2 %</div></div><div><div class="dim sm">Muskelmasse*</div><div style="font-size:30px">78,9 %</div><div style="color:#4cc38a;font-size:12px">+0,1 %</div></div></div><div style="display:flex;gap:3px;margin:12px 0 6px"><i style="flex:79;height:12px;border-radius:6px;background:#6fcf97"></i><i style="flex:17;height:12px;border-radius:6px;background:#9d8df0"></i><i style="flex:4;height:12px;border-radius:6px;background:#888"></i></div><div class="dim sm">Muskeln · Fett · Knochen<br>*geschätzt</div></div>
  <div class="card"><b style="font-size:19px;font-weight:500">Schritte</b><div style="font-size:30px;margin-top:4px">6.482</div><div class="dim sm">heute · Ziel 10.000</div><div class="bar2" style="height:5px"><i style="width:65%"></i></div><div style="display:flex;align-items:flex-end;gap:8px;height:90px;margin:10px 0 4px">${steps.map((v, i) => `<i style="flex:1;height:${(v / 10000) * 90}px;border-radius:5px;background:${i === 6 ? "#f08d68" : "#9d8df0"}"></i>`).join("")}</div><div style="display:flex;gap:8px" class="dim sm">${lbl.map((l) => `<span style="flex:1;text-align:center">${l}</span>`).join("")}</div><div class="dim sm" style="margin-top:8px">Ø 7 Tage: 6.140 · Quelle: Health Connect</div></div>
  <div style="display:flex;justify-content:space-between;margin:14px 6px 10px"><b style="font-size:17px;font-weight:500">Verlauf</b><button data-toast="Demo: Hier trägst du ein Training nachträglich ein." style="font-weight:500">Training nachtragen</button></div>
  <div class="card" data-go="cal" role="button" tabindex="0" style="display:flex;align-items:center"><div style="flex:1"><b style="font-size:19px;font-weight:500">8 Trainings</b><div class="dim sm">Zuletzt: Sa · Beine Workout · 19.12.2026</div></div>${I.chev}</div>`;
};
scr.plan = () => `<div style="display:flex;gap:12px;margin:14px 0"><button class="pill" style="margin:0;flex:1" data-toast="Demo: Der Plan-Generator erstellt einen Plan aus Ziel, Tagen und Gym-Profil.">Plan generieren</button><button class="pill out" style="margin:0;flex:1" data-modal="tmpl">Vorlage wählen</button></div>
  <div style="display:flex;gap:8px;align-items:center;margin-bottom:16px"><span class="chip sel" style="height:36px">Aktuell</span><span class="chip" style="height:36px">Archiv</span><span style="flex:1"></span><button class="chip" style="height:42px;background:none;border:1px solid #6b6b6b" data-toast="Demo: Pläne importierst du als JSON.">Importieren</button></div>
  <div class="card" data-go="planDetail" role="button" tabindex="0" style="background:#47302a;position:relative;padding:18px"><div style="font-size:19px;color:#ffdacd">Trainingswoche (Push/Pull/Beine)</div><div class="dim sm" style="margin:6px 0 12px">Muskelaufbau · Importiert</div><span class="chip" style="height:34px;background:none;border:1px solid #8a7a75;display:inline-flex">Aktiv</span><span style="position:absolute;right:18px;top:60px;font-size:22px">⋮</span></div>
  <button class="fabx" data-toast="Demo: Hier legst du einen eigenen Plan an." aria-label="Neuer Plan">+</button>`;
scr.planDetail = () => `${topbar("Trainingswoche (Push/Pull/Beine)", '<span style="font-size:22px">⋮</span>')}<div class="dim sm" style="margin:2px 4px 10px">Muskelaufbau</div><span class="chip" style="height:32px;display:inline-flex;margin-bottom:12px">W1</span>${DAYS.map((d) => `<div class="card" style="padding:10px 12px"><b>${d[0]}</b><div class="dim sm">${d[1]} · ${d[2].length} Übungen</div>${d[2].map((e, i) => `<div style="display:flex;gap:12px;align-items:center;padding:8px 0"><span class="thumb">${man(kindOf(e, i))}</span><span style="flex:1;font-size:14px">${e}<div class="dim sm">2×8–12</div></span><span>⋮</span></div>`).join("")}</div>`).join("")}`;
scr.lev = () => {
  const tabs = [["ov", "Übersicht"], ["vol", "Volumen"], ["lvl", "Levels"], ["ex", "Übungen"], ["rec", "Rekorde"]];
  const bar = `<div class="tabsx">${tabs.map(([k, l]) => `<button data-lev="${k}" class="${S.lev === k ? "on" : ""}">${l}</button>`).join("")}</div>`;
  const vals = [18, 22, 26, 24, 31, 34, 29, 36, 40, 38, 46, 20];
  if (S.lev === "ov") return bar + `<div class="card" style="margin-top:14px"><b style="font-size:19px;font-weight:500">Diese Woche</b><div style="display:flex;justify-content:space-between;margin:12px 0 6px"><div><div style="font-size:26px">2</div><div class="dim sm">Trainings<br>−2 ↔</div></div><div><div style="font-size:26px">26</div><div class="dim sm">Sätze<br>−6 ↔</div></div><div><div style="font-size:26px">9,8 t</div><div class="dim sm">Volumen<br>−2,1 t ↔</div></div><div><div style="font-size:26px">1:32</div><div class="dim sm">Dauer</div></div></div><div class="dim" style="font-size:14px">Serie: 3 Wochen in Folge mit Training</div></div><div class="card"><b style="font-size:19px;font-weight:500">Letzte 12 Wochen</b><div style="display:flex;gap:8px;margin:12px 0"><span class="chip sel" style="height:36px">Sätze</span><span class="chip" style="height:36px">Volumen</span><span class="chip" style="height:36px">Trainings</span></div><div style="display:flex;align-items:flex-end;gap:6px;height:130px;border-bottom:1px solid #555">${vals.map((v) => `<i style="flex:1;height:${v * 2.6}px;border-radius:4px;background:#757575"></i>`).join("")}</div><div class="dim sm" style="display:flex;justify-content:space-between;margin-top:4px"><span>KW 41</span><span>KW 45</span><span>KW 49</span><span>KW 52</span></div></div>`;
  if (S.lev === "vol") {
    const reg = [["Brust", 14], ["Rücken", 16], ["Schultern", 12], ["Arme", 18], ["Rumpf", 6], ["Beine", 20]];
    const mus = [["Brust", 14, "Aufbau", 70], ["Latissimus", 8, "Erhalt", 40], ["Oberer Rücken", 8, "Erhalt", 38], ["Vordere Schulter", 6, "Aufbau", 50], ["Seitliche Schulter", 8, "Aufbau", 55], ["Bizeps", 10, "Aufbau", 60], ["Trizeps", 9, "Aufbau", 55], ["Bauch", 6, "Aufbau", 35], ["Quadrizeps", 4, "Unter Erhalt", 25], ["Beinbeuger", 5, "Erhalt", 35], ["Gesäß", 4, "Aufbau", 30], ["Waden", 3, "Unter Erhalt", 20]];
    const colr = { "Unter Erhalt": "#f0a830", Erhalt: "#a9d6b8", Aufbau: "#2e9e5b" };
    return bar + `<div style="display:flex;justify-content:space-between;align-items:center;margin:12px 4px"><button data-wk="-1" style="font-size:24px" aria-label="Vorherige Woche">‹</button><div style="text-align:center"><b style="font-size:17px">KW ${S.volWeek}</b><div class="dim sm">14.12.–20.12.</div></div><button data-wk="1" style="font-size:24px" aria-label="Nächste Woche">›</button></div>${bodyMap(VCOL)}<div style="display:flex;flex-wrap:wrap;gap:6px 12px;font-size:12px;margin-bottom:12px">${[["Unter Erhalt", "#f0a830"], ["Erhalt", "#a9d6b8"], ["Aufbau", "#2e9e5b"], ["Hoch", "#1f6a3c"]].map(([l, c]) => `<span><i style="display:inline-block;width:12px;height:12px;border-radius:3px;background:${c};vertical-align:-2px;margin-right:4px"></i>${l}</span>`).join("")}</div><b style="font-size:17px">Nach Körperregion</b>${reg.map(([a, b]) => `<div style="display:flex;justify-content:space-between;padding:8px 0;font-size:15px"><span>${a}</span><span class="dim">${b} Sätze</span></div>`).join("")}<b style="font-size:17px;display:block;margin-top:8px">Nach Muskel</b><div class="dim sm" style="margin:6px 0 10px">Gewichtete Arbeitssätze: Hauptmuskel 1, Nebenmuskel 0,5. Aufwärmsätze zählen nicht.</div>${mus.map(([n, s, st, p]) => `<div style="margin-bottom:12px"><div style="display:flex;justify-content:space-between;font-size:15px"><span>${n}</span><span class="dim sm">${s} · ${st}</span></div><div class="bar2" style="height:7px;margin:5px 0"><i style="width:${p}%;background:${colr[st]}"></i></div></div>`).join("")}`;
  }
  if (S.lev === "lvl") {
    const L = [["Beinbeuger", "Fortgeschritten (Level 3)", 62, "Seated Leg Curl · geschätztes 1RM 88 kg · nächstes Level ab 104 kg"], ["Latissimus", "Fortgeschritten (Level 3)", 55, "Wide-Grip Lat Pulldown · geschätztes 1RM 92 kg · nächstes Level ab 118 kg"], ["Trizeps", "Geübt (Level 2)", 48, "Lying Triceps Press · geschätztes 1RM 31 kg · nächstes Level ab 38 kg"], ["Quadrizeps", "Anfänger (Level 1)", 85, "Smith Machine Squat · geschätztes 1RM 70 kg · nächstes Level ab 79 kg"]];
    return bar + `<div class="card" style="margin-top:14px"><b style="font-size:19px;font-weight:500">Körperdaten</b><div style="font-size:17px;margin-top:6px">Gewicht: ${fmt(WT[59], 1)} kg</div><div class="dim sm">Health Connect, 23.12.2026</div><div style="font-size:17px;margin-top:6px">Körperfett: ${fmt(BF[59], 1)} %</div><div class="dim sm">Health Connect, 23.12.2026</div></div><div style="display:flex;gap:12px;align-items:center;margin:4px 0 12px"><div class="fld2"><span>Körpergewicht (kg)</span>${fmt(WT[59], 1)}</div><div><div class="dim sm">Referenz</div><button class="chip ${S.levSex === "m" ? "sel" : ""}" data-sex="m" style="height:36px;margin-right:6px">Männer</button><button class="chip ${S.levSex === "f" ? "sel" : ""}" data-sex="f" style="height:36px">Frauen</button></div></div><div style="margin-bottom:6px"><button class="chip sel" style="height:36px;margin-right:8px">Level</button><button class="chip" style="height:36px" data-toast="Demo: Die Erholungsansicht zeigt, wie ausgeruht jeder Muskel ist.">Erholung</button></div>${bodyMap(LCOL)}<div style="display:flex;align-items:center;gap:8px;font-size:12px;margin:6px 0 14px"><span>Level 0</span><i style="flex:1;height:8px;border-radius:4px;background:linear-gradient(90deg,#e8ecff,#2a4bb0)"></i><span>Level 5</span></div>${L.map(([m, l, p, d]) => `<div style="margin-bottom:14px"><div style="display:flex;justify-content:space-between;font-size:16px"><span>${m}</span><span>${l}</span></div><div class="bar2" style="height:5px;margin:7px 0"><i style="width:${p}%"></i></div><div class="dim sm">${d}</div></div>`).join("")}<div class="dim sm" style="margin-top:8px;line-height:1.5">Level sind eine grobe Einordnung: geschätztes 1RM (Epley, mit RIR) im Verhältnis zum Körpergewicht, nach einer eigenen, editierbaren Tabelle. Muskeln ohne passende Übung bleiben grau.</div>`;
  }
  if (S.lev === "ex") return bar + `<div style="display:flex;gap:10px;margin:16px 0"><span class="chip" style="height:44px;background:#383559;border:1px solid #9d8df0"><i style="width:12px;height:12px;border-radius:50%;background:#9d8df0;margin-right:8px"></i>Adduktoren ▾</span><span class="chip" style="height:44px;background:#47302a;border:1px solid #f08d68"><i style="width:12px;height:12px;border-radius:50%;background:#f08d68;margin-right:8px"></i>Geschätztes 1RM ▾</span></div><div class="card"><b style="font-size:19px;font-weight:500">Adduktoren an der Maschine</b><div class="dim sm" style="margin:6px 0 10px">4 Trainings · zuletzt 19.12.2026</div>${chart([62, 66, 68, 71], "#f08d68", 300, 110)}</div><div style="display:flex;gap:10px"><div class="card" style="flex:1;padding:12px"><div class="dim sm">Aktuell</div><b>71 kg</b></div><div class="card" style="flex:1;padding:12px"><div class="dim sm">Bestwert</div><b>71 kg</b></div><div class="card" style="flex:1;padding:12px"><div class="dim sm">Veränderung</div><b style="color:#4cc38a">+9 kg</b></div></div>`;
  const rec = [["Wadenheben stehend", "92 kg × 12", [["Geschätztes 1RM", "129 kg", "+8 kg"], ["Schwerstes Gewicht", "92 kg", "+6 kg"], ["Satzvolumen", "1.104 kg", "+72 kg"]]], ["Abduktoren an der Maschine", "70 kg × 12", [["Geschätztes 1RM", "98 kg", "+11 kg"], ["Schwerstes Gewicht", "70 kg", "+5 kg"]]], ["Beinstrecker", "62,5 kg × 10", [["Geschätztes 1RM", "83 kg", "+4 kg"], ["Satzvolumen", "625 kg", "+30 kg"]]]];
  return bar + `<div style="display:flex;gap:12px;align-items:center;margin:16px 0"><span class="chip" style="height:44px;border:1px solid #c9a227;background:none"><i style="width:12px;height:12px;border-radius:50%;background:#f0c040;margin-right:8px"></i>Alle Rekorde ▾</span><span class="dim">${rec.length * 7} Rekorde</span></div><div class="dim" style="margin:6px 4px 10px">19.12.2026</div>${rec.map(([n, s, rs]) => `<div class="card"><div style="display:flex;gap:12px"><span style="width:38px;height:38px;border-radius:50%;background:#e8b84a;display:flex;align-items:center;justify-content:center;flex:none">🏆</span><div><b style="font-size:17px;font-weight:500">${n}</b><div class="dim sm">${s}</div></div></div>${rs.map(([a, b, c]) => `<div style="display:flex;justify-content:space-between;margin-top:10px"><span class="dim">${a}</span><span>${b} <span style="color:#4cc38a;font-size:12px">${c}</span></span></div>`).join("")}</div>`).join("")}`;
};
scr.more = () => `<h2>Mehr</h2>${listItem(orange(I.work), "Übungen", "Übungen und Geräte durchsuchen", "exlist")}${listItem(orange(I.cal), "Kalender", "Vergangene Trainings ansehen", "cal")}${listItem(orange(I.body), "Körperdaten", "Gewicht und Körperfett im Verlauf", "bodydata")}${listItem(orange(I.gear), "Einstellungen", "Einheiten, Gym-Profile, Sicherung", "settings")}`;
scr.settings = () => {
  const s = (ic, t, d) => listItem(`<span style="color:#f08d68">${ic}</span>`, t, d, "", "Demo: Diese Einstellung gibt es in der echten App.");
  const sec = (t) => `<div style="margin:16px 4px 8px">${t}</div>`;
  return `${topbar("Einstellungen")}${listItem("<span style='color:#f08d68;font-size:22px'>✱</span>", "Stickpump 4.4.0 (Beta)", "Versionsübersicht und Patchnotes", "", "Demo: Hier stehen die Patchnotes.")}${sec("Training")}${s(I.work, "Gym-Profile", "Equipment, Scheiben, Hanteln, Gewichtsstapel")}${s("⏱", "Training und Timer", "RIR aus, Standardpause 1:00")}${s(I.lev, "Volumen", "Nebenmuskel-Faktor 0,5, Richtwerte")}${sec("Ernährung")}${s(I.food, "Angaben und Ziel", "Aufbauen · 180 cm · Etwas aktiv")}${s("🍔", "Eigene Lebensmittel", "2 angelegt, exportieren")}${sec("App")}${s("⚙", "Allgemein und Einheit", "Start: Zuletzt benutzt, kg")}${s("💾", "Daten und Sicherung", "Sicherung, CSV, automatische Sicherung")}${s("♡", "Health Connect", "Gewicht, Körperfett und Trainings abgleichen")}${s("ⓘ", "Lizenzen und Quellen", "Übungsdaten, Körperkarte und verwendete Bibliotheken")}<div class="dim sm" style="margin:12px 4px">Eigene Lizenz: privates Projekt. Die Anzeige der Level und Volumen-Bereiche sind grobe Richtwerte, keine Trainingsberatung.</div>`;
};
scr.cal = () => {
  const done = [3, 4, 10, 11, 15, 17, 19], names = { 3: "Push", 4: "Pull", 10: "Push", 11: "Pull", 15: "Push", 17: "Pull", 19: "Beine" };
  const cells = [`<span style="opacity:.35">30</span>`];
  for (let d = 1; d <= 31; d++) cells.push(`<button class="cd ${done.includes(d) ? "on" : ""} ${S.calSel === d ? "sel" : ""} ${d === 23 ? "today" : ""}" data-cd="${d}">${d}</button>`);
  for (let d = 1; d <= 3; d++) cells.push(`<span style="opacity:.35">${d}</span>`);
  const sel = names[S.calSel];
  return `${topbar("Kalender")}<div style="text-align:center;margin-top:6px"><div style="font-size:24px">Dezember 2026</div><div class="dim">7 Trainings</div></div><div class="card" style="margin-top:14px;padding:14px 10px"><div class="calg">${"MoDiMiDoFrSaSo".match(/../g).map((x) => `<span class="dim sm">${x}</span>`).join("")}${cells.join("")}</div></div><div style="font-size:19px;margin:14px 4px 10px">Dezember ${S.calSel}</div>${sel ? `<div class="card"><b style="font-size:18px;font-weight:500">${sel}</b><div class="dim">18:00 · 46 min · 14 Arbeitssätze · 6,2 t</div></div>` : `<div class="dim" style="margin:0 4px">Kein Training an diesem Tag.</div>`}`;
};
scr.bodydata = () => `${topbar("Körperdaten", '<span style="font-size:26px">+</span>')}${chipsRow([[30, "30 Tage"], [90, "90 Tage"], [365, "1 Jahr"], [0, "Alles"]], S.bodyRange, "data-br")}<div class="card"><b style="font-size:19px;font-weight:500">Körperanalyse</b><div class="dim sm">Phasen erkennen und vergleichen: Körperfett und Kraft bei gleichem Gewicht.</div></div><div class="card"><b style="font-size:19px;font-weight:500">Gewicht</b><div style="font-size:30px;font-weight:500">${fmt(WT[59], 1)} kg <span class="dim sm">+1,4 kg im Zeitraum</span></div>${chart(WT, "#9d8df0", 300, 150, true, `<polyline fill="none" stroke="#f08d68" stroke-width="3" points="${avg7(WT).map((v, i) => `${(i / 59) * 280 + 10},${150 - 12 - ((v - Math.min(...WT)) / (Math.max(...WT) - Math.min(...WT))) * 126}`).join(" ")}"/>`)}<div class="dim sm"><span style="color:#9d8df0">●</span> Messung &nbsp; <span style="color:#f08d68">━</span> 7-Tage-Schnitt</div></div><div class="card"><b style="font-size:19px;font-weight:500">Körperfett</b><div style="font-size:30px;font-weight:500">${fmt(BF[59], 1)} % <span class="dim sm">+0,6 %-Pkt. im Zeitraum</span></div>${chart(BF, "#6fcf97", 300, 150)}</div><div style="display:flex;justify-content:space-between;margin:14px 4px"><b style="font-size:21px;font-weight:500">Messungen</b><button data-toast="Demo: Hier trägst du dein Gewicht ein." style="font-weight:500">Gewicht eintragen</button></div>${["23.12.2026", "22.12.2026", "21.12.2026"].map((d) => `<div class="card"><b>${d}</b><div class="dim sm" style="margin-top:8px">Health Connect</div></div>`).join("")}`;
scr.body = () => `${topbar("Körperzusammensetzung")}${chipsRow([[30, "30 Tage"], [90, "90 Tage"], [365, "1 Jahr"], [0, "Alles"]], S.bodyRange, "data-br")}<div class="card"><b style="font-size:17px">Fettanteil</b><div style="font-size:32px;font-weight:500">${fmt(BF[59], 1)} % <span class="dim sm">−0,2 % seit der Messung davor</span></div>${chart(BF, "#9d8df0", 300, 150)}</div><div class="card"><b style="font-size:17px">Letzte Messung · 23.12.2026</b>${row("Body-Mass-Index", "23,4", "Normal")}${row("Grundumsatz", "1.840 kcal")}${row("Magermasse", "83,1 %")}${row("Muskelmasse*", "78,9 %")}${row("Knochenmasse", "4,2 %")}${row("Körperwasser", "59,3 %")}</div><div class="dim sm" style="margin:6px 4px;line-height:1.5">* geschätzt: Magermasse minus Knochenmasse. Anteile beziehen sich auf das Körpergewicht der Messung. Eine Einstufung zeigt die App nur beim BMI (WHO-Grenzen für Erwachsene).</div>`;
scr.exlist = () => {
  const all = [["Around the Worlds", "Brust", "fly"], ["Bankdrücken", "Brust · 5 Varianten", "bench"], ["Bankdrücken an der Maschine", "Brust · 1 Gerät", "bench"], ["Bodendrücken", "Brust · 2 Varianten", "bench"], ["Brust-Crossover sitzend", "Brust · 1 Gerät", "fly"], ["Brustpresse", "Brust · 2 Ausführungen", "bench"], ["Butterfly", "Brust · 2 Ausführungen", "fly"], ["Dips", "Brust", "pull"], ["Fliegende auf der Flachbank", "Brust", "fly"], ["Kabelzug-Crossover", "Brust · 2 Varianten", "fly"], ["Latziehen – weiter Griff", "Rücken", "pull"], ["Rudern sitzend am Kabelzug", "Rücken", "row"], ["Schrägbank-Hammercurls", "Bizeps", "curl"]];
  const q = S.exQ.toLowerCase(), list = all.filter((e) => !q || e[0].toLowerCase().includes(q));
  return `${topbar("Übungen")}<div class="search"><span style="font-size:20px">⌕</span><input id="exq" placeholder="Übung suchen" value="${esc(S.exQ)}" aria-label="Übung suchen"></div><div class="chips" style="margin:12px -16px 8px"><span class="chip sel" style="height:36px;border:1px solid #f08d68;background:#47302a">Brust ▾</span><span class="chip" style="height:36px;border:1px solid #888;background:none">Gerät ▾</span></div><div class="dim sm" style="margin:0 4px 8px">${list.length} Übungen</div>${list.map(([n, s, k]) => `<div style="display:flex;gap:12px;align-items:center;padding:8px 0"><span class="thumb" style="width:56px;height:56px">${man(k)}</span><span style="flex:1;font-size:15px">${n}<div class="dim sm">${s}</div></span></div>`).join("") || '<div class="dim" style="margin:20px 4px">Keine Übung gefunden.</div>'}`;
};
scr.work = () => {
  const d = DAYS[S.day], ex = d[2], done = (i) => S.sets[i].filter((s) => s[2]).length;
  const sets = S.sets[S.ex];
  return `<div class="top"><button data-back aria-label="Zurück" style="font-size:26px">←</button><span style="font-size:17px" id="clk">${mm(S.t)}</span><span class="sp"></span><span style="display:flex;gap:6px;align-items:center">⏱ <span class="dim">Aus</span></span><button class="end" data-finish>Beenden</button><button style="font-size:22px" data-toast="Demo: Weitere Optionen">⋮</button></div>
  <div class="strip">${ex.map((e, i) => `<button class="st ${i === S.ex ? "sel" : ""}" data-ex="${i}" aria-label="${esc(e)}"><div class="im">${man(kindOf(e, i))}</div><div class="bar"><i style="width:${(done(i) / S.sets[i].length) * 100}%"></i></div></button>`).join("")}</div>
  <div style="font-size:26px;line-height:1.25;margin:22px 0 4px;font-weight:500">${esc(ex[S.ex])}</div><div class="dim" style="font-size:17px">Satz ${Math.min(sets.length, done(S.ex) + 1)} von ${sets.length}</div>
  <div class="chips"><button class="chip" data-toast="Demo: Übungs-Info mit Anleitung">▮▮ Info</button><button class="chip" data-toast="Demo: Übung tauschen (gleiche Muskeln, passend zum Gym)">⇄ Tauschen</button><button class="chip" data-toast="Demo: Verlauf der Übung">↺ Verlauf</button><button class="chip" data-toast="Demo: Notiz">✎</button></div>
  <div class="dim sm" style="margin-top:6px">Letztes Mal: ${W0[S.ex % 10]}×10 · ${W0[S.ex % 10]}×10</div><div style="font-size:12px;margin:6px 0 4px">Smart Progression: Wdh. steigern · ${W0[S.ex % 10]} kg × 2×12 ⓘ</div>
  <button class="adopt" style="margin:6px 4px 10px" data-sug>Vorschlag übernehmen</button>
  <div class="fld3"><span>Notizen</span>Zurückgelehnt</div>
  <div class="tbl dim sm" style="margin-bottom:0"><span>Satz</span><span>Auto</span><span>kg</span><span>Wdh.</span><span></span></div>${sets.map((s, i) => `<div class="tbl"><span class="n">${i + 1}</span><span class="dim" style="font-size:13px">${W0[S.ex % 10]} kg × 11<br><button class="adopt" style="color:#f2f2f2" data-use="${i}">Übernehmen</button></span><input class="fld" inputmode="decimal" value="${String(s[0]).replace(".", ",")}" data-kg="${i}" aria-label="Gewicht Satz ${i + 1}"><input class="fld" inputmode="numeric" value="${s[1]}" data-rp="${i}" aria-label="Wiederholungen Satz ${i + 1}"><button class="cb ${s[2] ? "on" : ""}" data-chk="${i}" aria-label="Satz ${i + 1} erledigt">${s[2] ? "✓" : ""}</button></div>`).join("")}<button class="addset" data-add><span style="font-size:26px">+</span> Satz hinzufügen</button>${S.rest > 0 ? `<div class="rest"><span>Pause</span><b style="font-size:18px" id="rst">${mm(S.rest)}</b><button data-skip style="font-weight:500">Überspringen</button></div>` : ""}`;
};
/* Ernährung */
scr.food = () => {
  const t = tot(), e = t[0], left = Math.max(0, S.goal - e);
  const mac = [["Eiweiß", t[1], GP[0], "#ff8a65"], ["Kohlenh.", t[2], GP[1], "#2f6bff"], ["Fett", t[3], GP[2], "#9d8df0"]];
  return `<div style="display:flex;justify-content:space-between;align-items:flex-start;margin-top:14px"><div><div style="font-size:28px;font-weight:600">Heute</div><div class="dim" style="margin-top:10px;font-size:15px">‹ &nbsp;&nbsp; Mi. 23. Dez. &nbsp;&nbsp; ›</div></div><button class="sw" data-nutri="off" aria-label="Zum Training wechseln">${I.work}</button></div>
  <div class="card" style="margin-top:18px;border-radius:26px;padding:20px 18px"><div style="display:flex;justify-content:space-between;align-items:baseline"><div><span style="font-size:40px;font-weight:700">${fmt(left)}</span> <span class="dim" style="font-size:17px">kcal übrig</span></div><span class="dim">${fmt(e)} / ${fmt(S.goal)}</span></div><div class="bar2"><i style="width:${Math.min(100, (e / S.goal) * 100)}%"></i></div><div class="mac">${mac.map(([n, v, g, c]) => `<div>${n}<div class="b"><i style="width:${Math.min(100, (v / g) * 100)}%;background:${c}"></i></div><span class="dim sm">${fmt(v)}/${g} g</span></div>`).join("")}</div></div>
  ${MEALS.map((m, i) => `<div class="meal"><div style="min-width:0"><b>${m}</b><span class="dim">${S.food[i].map((x) => x[0]).join(", ") || "Noch nichts eingetragen"}</span></div><div class="r">${S.food[i].length ? fmt(mealK(i)) + " kcal" : ""}<button class="plus" data-addmeal="${i}" aria-label="${m} hinzufügen">+</button></div></div>`).join("")}`;
};
scr.search = () => {
  const q = S.q.toLowerCase(), res = q ? Object.keys(DB).filter((n) => n.toLowerCase().includes(q)) : RECENT;
  return `<div class="top" style="margin-top:6px"><button data-back aria-label="Zurück" style="font-size:26px">←</button><b style="font-size:22px">${MEALS[S.meal]} ▾</b></div><div class="search" style="margin-top:8px"><input id="fq" placeholder="Lebensmittel suchen" value="${esc(S.q)}" aria-label="Lebensmittel suchen">${S.q ? '<button data-clr aria-label="Leeren" style="font-size:20px">✕</button>' : ""}<button class="sw" style="width:40px;height:40px" data-scan aria-label="Barcode scannen"><svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M3 8V4h4M17 4h4v4M21 16v4h-4M7 20H3v-4M8 8h3v3H8zM13 8h3v3h-3zM8 13h3v3H8zM14 14h2v2h-2z"/></svg></button></div>${q ? "" : '<div class="dim" style="margin:18px 6px 4px">Zuletzt gegessen</div>'}<div style="margin-top:6px">${res.map((n) => `<button class="res" data-pick="${esc(n)}"><span style="flex:1;text-align:left;font-size:17px">${n}</span><span style="text-align:right">${fmt(DB[n][0])} kcal<br><span class="dim sm">je 100 g</span></span></button>`).join("") || '<div class="dim" style="padding:16px 4px">Nichts gefunden.</div>'}</div><button style="margin:14px 8px;font-weight:500" data-toast="Demo: Hier legst du ein eigenes Lebensmittel an.">Eigenes Lebensmittel anlegen</button>`;
};
scr.scan = () => `<div class="cam"><div class="top" style="margin:6px 0 0;position:relative;z-index:2"><button data-back aria-label="Zurück" style="font-size:26px;width:36px">←</button><span style="font-size:22px;flex:1">Barcode scannen</span></div><div class="prod"><svg viewBox="0 0 240 260" width="250" aria-hidden="true"><rect x="62" y="6" width="116" height="40" rx="10" fill="#ececec"/><rect x="40" y="40" width="160" height="210" rx="22" fill="#5a3a2a"/><rect x="40" y="110" width="160" height="110" fill="#eeeae0"/><text x="120" y="140" text-anchor="middle" fill="#a33" font-size="17" font-weight="700" font-family="sans-serif">HASELNUSS-CREME</text><g fill="#222">${Array.from({ length: 34 }, (_, i) => `<rect x="${70 + i * 3.6}" y="154" width="${i % 3 === 0 ? 2.6 : i % 4 === 0 ? 1.8 : 1.2}" height="50"/>`).join("")}</g></svg></div><div class="frame2"></div>${S.modal ? "" : '<button class="pill" data-scanhit style="position:absolute;left:16px;right:16px;bottom:70px;margin:0;width:auto">Beispiel-Produkt scannen</button>'}<div class="dim sm" style="text-align:center;position:absolute;left:0;right:0;bottom:24px">Gezeichnetes Beispielprodukt. Die App liest echte Barcodes offline mit der Kamera.</div></div>`;
scr.coach = () => {
  const ok = S.coachDone, wt = WT.slice(-28), cal = [0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1980, 2230];
  return `<div style="display:flex;justify-content:space-between;align-items:flex-start;margin-top:14px"><div><div style="font-size:28px;font-weight:600">Coach</div><div class="dim">Wochen-Check-in</div></div><button class="sw" data-nutri="off" aria-label="Zum Training wechseln">${I.work}</button></div>
  <div style="display:flex;align-items:center;gap:10px;margin:8px 0">${bearWave()}<div style="background:#fff;color:#111;border-radius:22px;padding:16px 18px;font-size:17px;line-height:1.35;flex:1">${ok ? "Nächster Check-in in 6 Tagen." : "Iss etwas mehr: 2.350 kcal pro Tag."}</div></div>
  ${ok ? "" : `<div class="card"><b style="font-size:18px;font-weight:500">Warum?</b><p style="margin:10px 0;line-height:1.5">Du isst im Schnitt 2.230 kcal pro Tag, dein Gewicht sinkt im Trend um 0,4 kg (0,5 %) pro Woche. Daraus ergibt sich ein Bedarf von etwa 2.700 kcal.</p><p style="margin:10px 0;line-height:1.5">Deine Kraft ist um 4,0 % gefallen. Ich nehme Tempo raus, um Muskeln zu schützen.</p><div class="dim sm">Neu: 170 g Eiweiß · 262 g Kohlenhydrate · 66 g Fett</div><button class="pill" data-coach="2350">2.350 kcal übernehmen</button><button class="pill out" data-coach="0">Bei ${fmt(S.goal)} bleiben</button></div>`}
  <div class="card"><div style="display:flex;justify-content:space-between"><b style="font-size:18px;font-weight:500">Dein Tagesziel: Abnehmen</b><span style="font-weight:500">Ändern</span></div><div style="font-size:32px;font-weight:600;margin:14px 0 8px">${fmt(S.goal)} kcal</div><div>170 g Eiweiß · 250 g Kohlenhydrate · 64 g Fett</div><div class="dim sm">Geschätzter Bedarf: 2.700 kcal</div></div>
  <div class="card"><div style="display:flex;justify-content:space-between"><b style="font-size:18px;font-weight:500">Gewicht, letzte 4 Wochen</b><span style="font-weight:500">Eintragen</span></div><div style="margin:8px 0">${fmt(WT[59], 1)} kg am 23.12.</div>${chart(wt, "#f2f2f2", 300, 110, true)}</div>
  <div class="card"><b style="font-size:18px;font-weight:500">Kalorien, letzte 14 Tage</b><div style="margin:8px 0">${fmt(tot()[0])} kcal am 23.12.</div><div style="display:flex;align-items:flex-end;gap:6px;height:110px;border-bottom:1px solid #555">${cal.map((v, i) => `<i style="flex:1;height:${(v / 2400) * 110}px;border-radius:4px;background:${i === 13 ? "#fff" : "#757575"}"></i>`).join("")}</div></div>`;
};

/* ---------- Modale ---------- */
const modals = {
  start: () => `<div class="sheet"><div class="grab"></div><div style="font-size:26px;margin:18px 6px 6px">Training starten</div><div class="dim" style="margin:0 6px 14px">Trainingswoche (Push/Pull/Beine) · Woche 1 von 1</div>${DAYS.map((d, i) => `<button class="sl" data-day="${i}">${I.work}<span style="text-align:left"><b>${d[0]}</b>${i === 1 ? '<span class="dim">Als Nächstes dran</span>' : ""}</span></button>`).join("")}<hr><button class="sl" data-free><span style="width:24px;font-size:24px">+</span><span style="text-align:left"><b>Freies Training</b><span class="dim">Ohne Plan, Übungen selbst hinzufügen</span></span></button><button class="sl" data-toast="Demo: Hier wählst du einen anderen Plan."><span style="width:24px">☰</span><b>Anderen Plan wählen</b></button></div>`,
  tmpl: () => `<div class="dlg"><div style="font-size:26px;margin-bottom:14px">Vorlage wählen</div>${[["Ganzkörper für Anfänger (3×/Woche)", "Anfänger · Hypertrophie · 1 Woche", "Drei Ganzkörper-Einheiten pro Woche mit einfachen, gut kontrollierbaren Übungen."], ["Oberkörper/Unterkörper (4×/Woche)", "Fortgeschritten · Hypertrophie · 1 Woche", "Zwei Oberkörper- und zwei Unterkörper-Tage. Jeder Muskel wird zweimal pro Woche trainiert."], ["Push/Pull/Beine (6×/Woche)", "Fortgeschritten · Hypertrophie · 1 Woche", "Drücken, Ziehen und Beine im Wechsel, jeder Tag zweimal pro Woche."], ["Kraftblock 5/3/1-Stil (4×/Woche)", "Fortgeschritten · Kraft · 3 Wochen", "Ein Tag pro Grundübung. Die Hauptübung folgt einer Drei-Wochen-Welle."]].map(([a, b, c]) => `<button class="tp" data-toast="Demo: Die Vorlage würde jetzt als Plan angelegt."><b>${a}</b><span style="color:#4cc38a;font-size:13px">${b}</span><span class="dim" style="font-size:14px">${c}</span></button>`).join("")}<div style="text-align:right"><button data-closem style="font-weight:500;padding:10px">Abbrechen</button></div></div>`,
  spind: () => `<div class="dlg"><div style="font-size:26px;margin-bottom:10px">Spindnummer</div><div class="dim" style="margin-bottom:14px">Optional. Nach dem Training wird sie dir noch einmal gezeigt.</div><div class="fld3" style="margin:0"><span>Nummer</span><input id="spi" value="${esc(S.spind)}" inputmode="numeric" aria-label="Spindnummer" style="background:none;border:0;color:#f2f2f2;font:inherit;width:100%;outline:0"></div><div style="text-align:right;margin-top:20px"><button data-spind="0" style="font-weight:500;padding:10px 14px">Überspringen</button><button data-spind="1" style="font-weight:500;padding:10px 14px">Speichern</button></div></div>`,
  done: () => { const all = S.sets.flat().filter((s) => s[2]), vol = all.reduce((a, s) => a + (parseFloat(s[0]) || 0) * (parseInt(s[1]) || 0), 0); return `<div class="dlg" style="text-align:center"><div style="font-size:25px">Training geschafft!</div><div>${bear()}</div><div class="dim">Floribär ist stolz auf dich.</div><div class="dim" style="font-size:18px;margin:12px 0 8px">${DAYS[S.day][0]}</div>${[["Dauer", Math.max(1, Math.round(S.t / 60)) + " Min."], ["Übungen", DAYS[S.day][2].length], ["Arbeitssätze", all.length], ["Bewegtes Gewicht", fmt(vol / 1000, 2) + " t"]].map(([a, b]) => `<div style="display:flex;justify-content:space-between;padding:3px 8px" class="dim"><span>${a}</span><span>${b}</span></div>`).join("")}<div style="margin:12px 0">Das ist, als hättest du ${fmt(vol / 1.03)} Liter Milch gestemmt.</div><div style="text-align:right"><button data-doneok style="font-weight:500;padding:10px">Weiter</button></div></div>`; },
  spindshow: () => `<div class="dlg" style="text-align:center"><div style="font-size:24px">Deine Spindnummer</div><div style="font-size:64px;font-weight:600;margin:14px 0">${esc(S.spind)}</div><div class="dim">Nicht vergessen, deine Sachen mitzunehmen.</div><div style="text-align:right;margin-top:18px"><button data-spdone style="font-weight:500;padding:10px">Fertig</button></div></div>`,
  item: () => { const n = S.item, d = nut(n, S.grams), q = quality(n); return `<div class="sheet" style="padding-bottom:20px"><div class="grab"></div><div style="display:flex;gap:12px;margin:10px 4px"><i style="width:5px;border-radius:3px;background:${q[1]}"></i><div style="flex:1"><div style="font-size:19px;font-weight:500">${n}</div><div style="margin-top:8px"><span style="background:${q[1]};color:#fff;font-weight:700;font-size:13px;padding:3px 12px;border-radius:12px">${q[0]}</span> <span class="dim sm">${q[2].map((x) => "+ " + x).join(" ")}</span></div>${q[3].length ? `<div class="dim sm" style="margin-top:6px">${q[3].map((x) => "− " + x).join("   ")}</div>` : ""}</div><b style="font-size:22px">${fmt(d[0])} kcal</b></div><div style="display:flex;align-items:center;justify-content:center;gap:18px;margin:14px 0"><button class="plus" data-g="-10" aria-label="Weniger">−</button><div class="fld3" style="margin:0;width:140px;text-align:center;font-size:26px;border-color:#888;border-width:2px">${S.grams}<i class="dim" style="font-size:15px;font-style:normal"> g</i></div><button class="plus" data-g="10" aria-label="Mehr">+</button></div><div style="text-align:center;margin-bottom:10px"><span class="chip sel" style="height:34px;display:inline-flex">100 g</span></div><div class="dim sm" style="text-align:center;margin-bottom:12px">${fmt(d[1], 1)} g Eiweiß · ${fmt(d[2], 1)} g Kohlenhydrate · ${fmt(d[3], 1)} g Fett</div><button class="pill" data-log style="margin-top:0">Eintragen</button><button data-alln style="display:block;margin:12px auto;font-weight:500">Alle Nährwerte ${S.allN ? "⌃" : "⌄"}</button>${S.allN ? [["Fett", d[3]], ["davon gesättigt", d[4], 1], ["Kohlenhydrate", d[2]], ["davon Zucker", d[5], 1], ["Ballaststoffe", d[6]], ["Eiweiß", d[1]], ["Salz", d[7]]].map(([a, b, s]) => `<div style="display:flex;justify-content:space-between;padding:9px ${s ? "16px" : "0"};border-top:1px solid #3a3a3a;${s ? "color:#a6a6a6" : ""}"><span>${a}</span><span>${fmt(b, 1)} g</span></div>`).join("") : ""}</div>`; },
};

/* ---------- Rendering ---------- */
const top = () => S.stack[S.stack.length - 1];
const current = () => top() || (S.nutri ? S.tab : S.tab);
function navHtml() {
  if (S.nutri) return `<div class="nav"><button class="${S.tab !== "coach" ? "on" : ""}" data-tab="food"><span class="ic">${I.sun}</span>Heute</button><button class="fab" data-addmeal="0" aria-label="Essen eintragen">+</button><button class="${S.tab === "coach" ? "on" : ""}" data-tab="coach"><span class="ic">${I.bearic}</span>Coach</button></div>`;
  const t = S.tab, b = (k, l, i) => `<button data-tab="${k}" class="${t === k ? "on" : ""}"><span class="ic">${i}</span>${l}</button>`;
  return `<div class="nav">${b("dash", "Dashboard", I.dash)}${b("plan", "Workout", I.work)}<button class="fab" data-modal="start" aria-label="Training starten">+</button>${b("lev", "Levels", I.lev)}${b("more", "Mehr", I.more)}</div>`;
}
let lastKey = "", tt;
function draw() {
  const name = current();
  const keep = $(".body"), y = keep && lastKey === name ? keep.scrollTop : 0;
  const full = name === "work" || name === "scan";
  ph.innerHTML = `<div class="sb"><span>${name === "work" ? "21:26" : "09:41"}</span><span>▲ ▮ 100</span></div><div class="body ${name === "scan" ? "nopad" : ""}">${scr[name]()}</div>${full ? "" : navHtml()}${S.modal ? `<div class="scrim" data-closem>${modals[S.modal]()}</div>` : ""}<div class="toast ${S.toast ? "in" : ""}" role="status">${esc(S.toast)}</div>`;
  const b = $(".body"); if (b) b.scrollTop = y; lastKey = name;
}
function toast(m) { S.toast = m; draw(); clearTimeout(tt); tt = setTimeout(() => { S.toast = ""; const t = $(".toast"); if (t) t.classList.remove("in"); }, 2200); }
function go(s) { S.stack.push(s); draw(); }
function back() { S.stack.pop(); draw(); }
function startWorkout() {
  S.sets = DAYS[S.day][2].map((_, i) => [[W0[i % 10], 12, false], [W0[i % 10], 12, false]]);
  S.ex = 0; S.t = 0; S.rest = 0; S.modal = null; S.stack = ["work"]; draw();
}
setInterval(() => { if (current() === "work") { S.t++; const c = $("#clk"); if (c) c.textContent = mm(S.t); if (S.rest > 0) { S.rest--; const r = $("#rst"); if (r) r.textContent = mm(S.rest); if (S.rest === 0) draw(); } } }, 1000);

ph.addEventListener("click", (e) => {
  if (e.target.classList.contains("scrim")) { S.modal = null; draw(); return; }
  const t = e.target.closest("button,[role=button]");
  if (!t) return;
  const d = t.dataset;
  if (d.closem !== undefined) { S.modal = null; draw(); return; }
  if (d.tab) { S.tab = d.tab; S.stack = []; draw(); return; }
  if (d.modal) { S.modal = d.modal; draw(); return; }
  if (d.go) { go(d.go); return; }
  if (d.back !== undefined) { back(); return; }
  if (d.nutri !== undefined) { S.nutri = d.nutri !== "off"; S.stack = []; S.tab = S.nutri ? "food" : "dash"; draw(); return; }
  if (d.toast) { toast(d.toast); return; }
  if (d.lev) { S.lev = d.lev; draw(); return; }
  if (d.sex) { S.levSex = d.sex; draw(); return; }
  if (d.wk) { S.volWeek += +d.wk; toast("Demo: Beispielwerte für KW " + S.volWeek); return; }
  if (d.br) { S.bodyRange = +d.br; draw(); return; }
  if (d.cd) { S.calSel = +d.cd; draw(); return; }
  if (d.day !== undefined) { S.day = +d.day; S.modal = "spind"; draw(); return; }
  if (d.free !== undefined) { S.day = 1; S.modal = "spind"; draw(); return; }
  if (d.spind !== undefined) { if (d.spind === "1") { const v = $("#spi"); if (v && v.value) S.spind = v.value; } startWorkout(); return; }
  if (d.ex !== undefined) { S.ex = +d.ex; draw(); return; }
  if (d.chk !== undefined) { const s = S.sets[S.ex][d.chk]; s[2] = !s[2]; S.rest = s[2] ? 60 : 0; draw(); return; }
  if (d.use !== undefined) { const s = S.sets[S.ex][d.use]; s[0] = W0[S.ex % 10]; s[1] = 11; draw(); return; }
  if (d.sug !== undefined) { S.sets[S.ex].forEach((s) => { s[0] = W0[S.ex % 10]; s[1] = 12; }); toast("Vorschlag übernommen"); return; }
  if (d.add !== undefined) { const a = S.sets[S.ex], l = a[a.length - 1]; a.push([l[0], l[1], false]); draw(); return; }
  if (d.skip !== undefined) { S.rest = 0; draw(); return; }
  if (d.finish !== undefined) { S.modal = "done"; draw(); return; }
  if (d.doneok !== undefined) { S.modal = "spindshow"; draw(); return; }
  if (d.spdone !== undefined) { S.modal = null; S.stack = []; S.tab = "dash"; draw(); return; }
  if (d.addmeal !== undefined) { S.meal = +d.addmeal; S.q = ""; S.stack = ["search"]; draw(); return; }
  if (d.clr !== undefined) { S.q = ""; draw(); return; }
  if (d.scan !== undefined) { go("scan"); return; }
  if (d.scanhit !== undefined) { S.item = "Haselnuss-Creme"; S.grams = 100; S.allN = false; S.modal = "item"; draw(); return; }
  if (d.pick) { S.item = d.pick; S.grams = 40; S.allN = false; S.modal = "item"; draw(); return; }
  if (d.g) { S.grams = Math.max(10, S.grams + +d.g); draw(); return; }
  if (d.alln !== undefined) { S.allN = !S.allN; draw(); return; }
  if (d.log !== undefined) { S.food[S.meal].push([S.item, S.grams]); S.modal = null; S.stack = []; S.tab = "food"; draw(); toast("Eingetragen: " + S.item); return; }
  if (d.coach !== undefined) { if (+d.coach) S.goal = +d.coach; S.coachDone = true; draw(); return; }
});
ph.addEventListener("keydown", (e) => { if ((e.key === "Enter" || e.key === " ") && e.target.getAttribute("role") === "button") { e.preventDefault(); e.target.click(); } });
ph.addEventListener("input", (e) => {
  const t = e.target, f = t.id === "exq" ? "exQ" : t.id === "fq" ? "q" : null;
  if (!f) return;
  S[f] = t.value; const p = t.selectionStart, id = t.id; draw(); const n = $("#" + id); if (n) { n.focus(); n.setSelectionRange(p, p); }
});
ph.addEventListener("change", (e) => { const t = e.target; if (t.dataset.kg !== undefined) S.sets[S.ex][t.dataset.kg][0] = parseFloat(String(t.value).replace(",", ".")) || 0; if (t.dataset.rp !== undefined) S.sets[S.ex][t.dataset.rp][1] = parseInt(t.value) || 0; });
draw();
})();
