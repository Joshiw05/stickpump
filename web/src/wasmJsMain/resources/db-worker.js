/*
 * Datenbank der Web-App. Läuft in einem eigenen Worker, weil Safari und Chrome nur dort synchron in den privaten
 * Dateibereich (OPFS) schreiben. Room spricht über das Protokoll von androidx.sqlite `WebWorkerSQLiteDriver`,
 * die App selbst (Sicherung, Lebensmittel) über einen eigenen MessagePort.
 */
import sqlite3InitModule from './sqlite/index.mjs';

const GYM = '/gymtracker.db';
const STAGED = '/staged.db';
const RESTORE_FLAG = 'restore.flag';

/** Demo auf der Webseite: Alles liegt nur im Arbeitsspeicher, OPFS bleibt unberührt. */
const DEMO = self.location.search === '?demo';
function memoryPool(sqlite3) {
  const names = new Set();
  return {
    getFileNames: () => [...names],
    unlink: (name) => names.delete(name),
    importDb: (name, bytes) => { sqlite3.capi.sqlite3_js_posix_create_file(name, bytes); names.add(name); },
    OpfsSAHPoolDb: function (name) { names.add(name); return new sqlite3.oo1.DB(name, 'c'); },
  };
}

/** Der Speicher-Bereich lässt sich nur einmal öffnen. Nach einem Neuladen hält ihn die alte Seite manchmal noch kurz. */
async function openPool(sqlite3) {
  for (let attempt = 0; ; attempt++) {
    try {
      return await sqlite3.installOpfsSAHPoolVfs({ directory: '/stickpump-db', initialCapacity: 12, forceReinitIfPreviouslyFailed: true });
    } catch (e) {
      if (attempt >= 60) throw e;
      await new Promise((r) => setTimeout(r, 150));
    }
  }
}

const ready = (async () => {
  const sqlite3 = await sqlite3InitModule({ print: () => {}, printErr: () => {} });
  const pool = DEMO ? memoryPool(sqlite3) : await openPool(sqlite3);
  if (!DEMO) await finishRestore(pool);
  return { sqlite3, pool };
})();
ready.catch(() => {}); // jede Anfrage meldet den Fehler selbst

const has = (pool, name) => pool.getFileNames().includes(name);

/**
 * Eine Wiederherstellung legt die geprüfte Kopie als STAGED ab und setzt dann das Merkzeichen. Erst der nächste Start tauscht.
 * Bricht er ab, wiederholt der übernächste den Tausch, die Kopie bleibt bis zum Schluss liegen.
 */
async function finishRestore(pool) {
  if (!(await fileExists(RESTORE_FLAG))) return;
  if (has(pool, STAGED)) {
    pool.importDb(GYM, pool.exportFile(STAGED));
    pool.unlink(GYM + '-journal');
    await removeFile(RESTORE_FLAG);
    pool.unlink(STAGED);
  } else {
    await removeFile(RESTORE_FLAG);
  }
}

// --- Einzelne Dateien neben der Datenbank ---

const root = () => navigator.storage.getDirectory();
async function fileExists(name) {
  try { await (await root()).getFileHandle(name); return true; } catch { return false; }
}
async function removeFile(name) {
  try { await (await root()).removeEntry(name); } catch { /* gibt es nicht */ }
}
async function writeFile(name, bytes) {
  const handle = await (await root()).getFileHandle(name, { create: true });
  const access = await handle.createSyncAccessHandle();
  try { access.truncate(0); access.write(bytes, { at: 0 }); access.flush(); } finally { access.close(); }
}

// --- Protokoll von androidx.sqlite ---

let nextId = 1;
const databases = new Map();
const statements = new Map();

async function open(fileName) {
  const { pool } = await ready;
  const name = '/' + fileName.replace(/^\/+/, '');
  if (name.startsWith('/foods-') && !has(pool, name)) await installFoods(pool, name);
  const db = new pool.OpfsSAHPoolDb(name);
  const id = nextId++;
  databases.set(id, { db, name });
  return { databaseId: id };
}

async function prepare(databaseId, sql) {
  const { db } = databases.get(databaseId);
  const stmt = db.prepare(sql);
  const id = nextId++;
  statements.set(id, { stmt, databaseId });
  return { statementId: id, parameterCount: stmt.parameterCount, columnNames: stmt.columnCount ? stmt.getColumnNames([]) : [] };
}

async function step(statementId, bindings) {
  const { sqlite3 } = await ready;
  const { stmt } = statements.get(statementId);
  const { capi } = sqlite3;
  const rows = [];
  const columnTypes = [];
  stmt.reset(true); // auch die alten Werte lösen
  bindings.forEach((value, i) => stmt.bind(i + 1, value ?? null));
  try {
    const count = stmt.columnCount;
    while (stmt.step()) {
      const row = new Array(count);
      for (let c = 0; c < count; c++) {
        const type = capi.sqlite3_column_type(stmt.pointer, c);
        // Ganze Zahlen als Number: Alle Werte der App (Zeitstempel, Barcodes) liegen unter 2^53.
        row[c] = type === capi.SQLITE_INTEGER ? capi.sqlite3_column_double(stmt.pointer, c) : stmt.get(c);
        if (rows.length === 0) columnTypes.push(type);
      }
      rows.push(row);
    }
  } finally {
    stmt.reset();
  }
  return { rows, columnTypes };
}

async function close(statementId, databaseId) {
  if (statementId != null) {
    statements.get(statementId)?.stmt.finalize();
    statements.delete(statementId);
  }
  if (databaseId != null) {
    for (const [id, s] of statements) if (s.databaseId === databaseId) { s.stmt.finalize(); statements.delete(id); }
    databases.get(databaseId)?.db.close();
    databases.delete(databaseId);
  }
}

// --- Lebensmittel: einmalig laden, danach liegen sie auf dem Gerät ---

let port = null;

async function installFoods(pool, name) {
  const response = await fetch('foods.bin');
  if (!response.ok) throw new Error('foods.bin: HTTP ' + response.status);
  const total = Number(response.headers.get('Content-Length')) || 0;
  let loaded = 0;
  const progress = new TransformStream({
    transform(chunk, controller) {
      loaded += chunk.byteLength;
      port?.postMessage({ progress: total ? loaded / total : -1 });
      controller.enqueue(chunk);
    },
  });
  try {
    const stream = response.body.pipeThrough(progress).pipeThrough(new DecompressionStream('gzip'));
    const bytes = new Uint8Array(await new Response(stream).arrayBuffer());
    for (const old of pool.getFileNames()) if (old.startsWith('/foods-')) pool.unlink(old);
    try { pool.importDb(name, bytes); } catch (e) { pool.unlink(name); throw e; }
  } finally {
    port?.postMessage({ progress: null });
  }
}

// --- Sicherung ---

/** Wartet, bis keine Transaktion offen ist, und liefert dann den vollständigen Stand als eine Datei. */
async function exportGym() {
  const { sqlite3 } = await ready;
  const { db } = [...databases.values()].find((d) => d.name === GYM);
  for (let i = 0; !sqlite3.capi.sqlite3_get_autocommit(db.pointer); i++) {
    if (i > 200) throw new Error('Die Datenbank ist gerade beschäftigt.');
    await new Promise((r) => setTimeout(r, 25));
  }
  return sqlite3.capi.sqlite3_js_db_export(db.pointer);
}

/** Führt Abfragen aus und liefert je Abfrage die erste Spalte jeder Zeile als Text. */
async function inspect(fileName, queries) {
  const { pool } = await ready;
  const name = '/' + fileName;
  const opened = [...databases.values()].find((d) => d.name === name);
  const db = opened?.db ?? new pool.OpfsSAHPoolDb(name);
  try {
    return queries.map((sql) => {
      try { return db.selectValues(sql).map((v) => (v == null ? null : String(v))); } catch { return []; }
    });
  } finally {
    if (!opened) db.close();
  }
}

const commands = {
  export: () => exportGym(),
  inspect: ({ fileName, queries }) => inspect(fileName, queries),
  async stage({ bytes }) {
    const { pool } = await ready;
    pool.unlink(STAGED);
    pool.importDb(STAGED, bytes);
  },
  async unstage() { (await ready).pool.unlink(STAGED); },
  async commitRestore() { await writeFile(RESTORE_FLAG, new Uint8Array([1])); },
  write: ({ name, bytes }) => writeFile(name, bytes),
};

// Room kann mehrere Anfragen abschicken, ohne zu warten. Sie laufen streng der Reihe nach.
let queue = Promise.resolve();
const serial = (work) => (queue = queue.then(work, work));

function message(e) {
  return e?.message || String(e);
}

self.onmessage = (event) => {
  if (event.data?.port) {
    port = event.data.port;
    port.onmessage = ({ data }) => (async () => {
      try {
        port.postMessage({ id: data.id, result: await commands[data.cmd](data.args ?? {}) });
      } catch (e) {
        port.postMessage({ id: data.id, error: message(e) });
      }
    })();
    return;
  }
  const { id, data } = event.data;
  serial(async () => {
    try {
      switch (data.cmd) {
        case 'open': self.postMessage({ id, data: await open(data.fileName) }); break;
        case 'prepare': self.postMessage({ id, data: await prepare(data.databaseId, data.sql) }); break;
        case 'step': self.postMessage({ id, data: await step(data.statementId, data.bindings) }); break;
        case 'close': await close(data.statementId, data.databaseId); break;
        default: throw new Error('Unbekannter Befehl: ' + data.cmd);
      }
    } catch (e) {
      self.postMessage({ id, error: message(e) });
    }
  });
};
