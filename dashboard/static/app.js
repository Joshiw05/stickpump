"use strict";
const $ = (id) => document.getElementById(id);
const fmt = new Intl.NumberFormat("de-DE");
let state = null;

function el(tag, attrs, ...kids) {
  const e = document.createElement(tag);
  for (const [k, v] of Object.entries(attrs || {})) {
    if (k === "class") e.className = v;
    else if (k.startsWith("on")) e.addEventListener(k.slice(2), v);
    else if (k === "href") { if (/^https:\/\//.test(v)) { e.href = v; e.target = "_blank"; e.rel = "noopener"; } }
    else e[k] = v;
  }
  for (const k of kids) e.append(k instanceof Node ? k : String(k ?? ""));
  return e;
}
function toast(t) { const m = $("msg"); m.textContent = t; m.style.display = "block"; setTimeout(() => (m.style.display = "none"), 4000); }
async function post(path, body) {
  const r = await fetch(path, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(body || {}) });
  const j = await r.json().catch(() => ({}));
  if (r.status === 401 && path !== "/api/login") show("login");
  if (!r.ok) throw new Error(j.error || r.status);
  return j;
}
function show(id) {
  document.querySelectorAll("main section").forEach((s) => s.classList.toggle("on", s.id === id));
  document.querySelectorAll("nav button").forEach((b) => b.classList.toggle("on", b.dataset.t === id));
}
function tile(label, big, sub) { return el("div", { class: "card" }, el("div", { class: "mu" }, label), el("div", { class: "n" }, big), el("div", { class: "mu" }, sub)); }
function runStatus(r) { return r.status !== "completed" ? "läuft" : r.conclusion === "success" ? "fertig" : r.conclusion || "?"; }
function date(s) { return s ? new Date(s).toLocaleString("de-DE", { dateStyle: "short", timeStyle: "short" }) : "–"; }
const CI = { passed: ["bestanden", "ok"], running: ["läuft", "wa"], failed: ["nicht bestanden", "er"], none: ["noch nicht gestartet", "wa"] };

function render() {
  const { pr, overview: o, updateRuns, approveRuns, releaseRuns } = state;
  const a = $("a"); a.replaceChildren();
  const stick = (o && o.stickpumpEntries) || [];
  const fresh = stick.filter((e) => e.state === "new");
  a.append(el("div", { class: "grid" },
    tile("Neue Einträge über Stickpump", fmt.format(fresh.length), o ? `Update ${o.version}` : "noch kein Lauf"),
    tile("Datenbank", o ? fmt.format(o.entriesAfter) : "–", o ? `vorher ${fmt.format(o.entriesBefore)} · ${o.sizeMbAfter} MB` : ""),
    tile("Offener Update-PR", pr ? "#" + pr.number : "keiner", pr ? "Prüfung: " + CI[pr.ci][0] : "")));
  const t = el("div", { class: "card" }, el("h2", {}, "Letzte Läufe"));
  const tb = el("table", {}, el("tr", {}, el("th", {}, "Was"), el("th", {}, "Wann"), el("th", {}, "Stand")));
  for (const [name, list] of [["Datenbank-Update", updateRuns], ["Freigabe", approveRuns], ["Release", releaseRuns]])
    for (const r of list.slice(0, 2)) tb.append(el("tr", {}, el("td", {}, el("a", { href: r.url }, name)), el("td", {}, date(r.createdAt)), el("td", { class: r.conclusion === "success" ? "ok" : r.conclusion ? "er" : "wa" }, runStatus(r))));
  t.append(tb); a.append(t);

  const b = $("b"); b.replaceChildren();
  const c1 = el("div", { class: "card" }, el("h2", {}, "Über das Stickpump-Konto bei Open Food Facts gesendet"));
  if (!stick.length) c1.append(el("p", { class: "mu" }, "Keine Einträge in der letzten Übersicht."));
  else {
    const T = el("table", {}, el("tr", {}, ...["Angelegt", "Barcode", "Name", "Marke", "In der App-Datenbank"].map((h) => el("th", {}, h))));
    const S = { new: ["kommt im Update", "wa"], before: ["schon enthalten", "ok"], filtered: ["vom Bau aussortiert", "mu"] };
    for (const e of stick) {
      const s = S[e.state] || [e.state, "mu"];
      T.append(el("tr", {}, el("td", {}, e.createdT ? new Date(e.createdT * 1000).toLocaleDateString("de-DE") : "–"), el("td", {}, e.barcode), el("td", {}, e.name), el("td", {}, e.brands), el("td", { class: s[1] }, s[0])));
    }
    c1.append(T);
  }
  const lg = el("div", { class: "card" }, el("h2", {}, "Alle Versuche laut Protokoll des Vermittlers"));
  if (state.logError) lg.append(el("p", { class: "er" }, state.logError));
  else if (!state.log) lg.append(el("p", { class: "mu" }, "Noch nicht eingerichtet (LOG_URL und LOG_KEY, siehe README)."));
  else {
    const R = { created: ["angelegt", "ok"], exists: ["schon vorhanden", "mu"], rejected: ["abgelehnt", "er"], limited: ["Limit", "wa"], error: ["Fehler", "er"] };
    const T = el("table", {}, el("tr", {}, ...["Zeit", "Barcode", "Name", "Ergebnis"].map((h) => el("th", {}, h))));
    for (const e of state.log) {
      const r = R[e.result] || [e.result, "mu"];
      T.append(el("tr", {}, el("td", {}, date(new Date(e.t * 1000).toISOString())), el("td", {}, e.barcode), el("td", {}, [e.name, e.brands].filter(Boolean).join(" · ")), el("td", { class: r[1] }, r[0])));
    }
    lg.append(T);
  }
  b.append(lg);
  c1.append(el("p", { class: "mu" }, "Quelle: Übersicht des letzten Datenbank-Laufs (" + (o ? date(o._createdAt) : "–") + ")."));
  b.prepend(c1);

  const c = $("c"); c.replaceChildren();
  const steps = el("div", { class: "card" }, el("h2", {}, "Ablauf"));
  steps.append(el("p", {}, el("b", {}, "1 · Lauf starten "), el("span", { class: "mu" }, "baut foods.db neu und öffnet einen PR (dauert etwa eine Stunde)")));
  steps.append(el("div", { class: "row" },
    el("button", { class: "s", onclick: () => act("/api/update", { dryRun: true }, "Probelauf gestartet") }, "Probelauf (ohne PR)"),
    el("button", { class: "p", disabled: !!pr, onclick: () => act("/api/update", {}, "Lauf gestartet") }, "Update-Lauf starten")));
  if (pr) {
    steps.append(el("p", {}, el("b", {}, "2 · Prüfen: "), el("a", { href: pr.url }, pr.title), " · Prüfungen ", el("span", { class: CI[pr.ci][1] }, CI[pr.ci][0])));
    if (o) steps.append(el("p", { class: "mu" }, `${fmt.format(o.entriesBefore)} → ${fmt.format(o.entriesAfter)} Einträge, ${o.sizeMbBefore} → ${o.sizeMbAfter} MB, ${fresh.length} neue Stickpump-Einträge, ${fmt.format(o.otherNewCount)} sonstige.`));
    steps.append(el("p", {}, el("b", {}, "3 · Freigeben "), el("span", { class: "mu" }, "mergt den PR und startet das Release für Android und Web-App, nur bei bestandener Prüfung")));
    steps.append(el("button", { class: "p", disabled: pr.ci !== "passed", onclick: () => { if (confirm(`PR #${pr.number} freigeben, mergen und Release starten?`)) act("/api/approve", { pr: pr.number, sha: pr.sha }, "Freigabe gestartet"); } }, "Freigeben und releasen"));
  } else steps.append(el("p", { class: "mu" }, "Kein offener Update-PR."));
  c.append(steps);
  c.append(el("div", { class: "card" }, el("h2", {}, "Release nachholen"), el("p", { class: "mu" }, "Startet den Release-Workflow noch einmal (veröffentlicht jede Version auf main, deren Release noch keine APK hat)."),
    el("button", { class: "s", onclick: () => act("/api/release", {}, "Release gestartet") }, "Release starten")));
}
async function act(path, body, ok) { try { await post(path, body); toast(ok); setTimeout(load, 4000); } catch (e) { toast("Fehler: " + e.message); } }
async function load() {
  const r = await fetch("/api/state");
  if (r.status === 401) return show("login");
  const j = await r.json();
  if (!r.ok) return toast(j.error || "Fehler");
  state = j; render();
  if ($("login").classList.contains("on")) show("a");
}
document.querySelectorAll("nav button").forEach((b) => b.addEventListener("click", () => state && show(b.dataset.t)));
$("lf").addEventListener("submit", async (e) => { e.preventDefault(); try { await post("/api/login", { password: $("pw").value }); $("pw").value = ""; await load(); show("a"); } catch (x) { toast(x.message); } });
show("login"); load(); setInterval(() => state && load(), 60000);
