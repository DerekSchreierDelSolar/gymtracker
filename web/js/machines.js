// Studio-Geräte von Herstellern (Technogym, Hammer Strength …) → Katalog-Übungen, nur für die Suche (wie Machines.kt).
// Daten: app/src/main/assets/machines.json → machine-data.js (gen-data).
import { CATALOG } from './data.js';
import { MACHINES } from './machine-data.js';
import { exName, catalogEntry, appLanguage } from './core.js';
import { h } from './ui.js';

/** „Iso-Lateral D.Y. Row“ → [iso, lateral, dy, row] */
const words = s => s.toLowerCase().replaceAll('.', '').split(/[^\p{L}\p{N}]+/u).filter(Boolean);
/** Wortanfang („techno“) oder ab 5 Buchstaben zusammengeschrieben („hammerstrength“, „legpress“) */
const hit = (token, ws) => ws.some(w => w.startsWith(token)) || (token.length >= 5 && ws.join('').includes(token));

const LIST = Object.entries(MACHINES).flatMap(([brand, machines]) => Object.entries(machines)
  .map(([name, exercises]) => ({ label: `${brand} ${name}`, words: words(`${brand} ${name}`), exercises })));

/** Suchtext im gespeicherten (deutschen), englischen oder angezeigten Namen */
export function nameMatches(name, query) {
  const q = query.trim().toLowerCase();
  return [name, catalogEntry(name)?.en ?? '', exName(name)].some(s => s.toLowerCase().includes(q));
}

let lastKey = null, lastHits = new Map(); // Ergebnis der letzten Suche – die Listen fragen für jede Übung einzeln

/** Übung → passende Geräte; leer, sobald der Katalog selbst Treffer hat („hammer“ → nur Hammer Curls). */
export function machineHits(query) {
  const q = query.trim(), key = appLanguage + '|' + q;
  if (key === lastKey) return lastHits;
  const tokens = words(q), result = new Map();
  if (tokens.length && !CATALOG.some(c => nameMatches(c.name, q))) for (const m of LIST) {
    if (!tokens.some(t => hit(t, m.words))) continue;
    for (const ex of m.exercises) {
      const all = [...m.words, ...words(ex), ...words(exName(ex))]; // auch gemischt: „Technogym Beinpresse“
      if (!tokens.every(t => hit(t, m.words) || hit(t, all))) continue;
      if (!result.has(ex)) result.set(ex, []);
      result.get(ex).push(m.label);
    }
  }
  lastKey = key; lastHits = result;
  return result;
}

/** Kleine Zeile unter einem Suchtreffer: über welches Gerät er gefunden wurde (null = über den Namen). */
export function machineHint(name, query) {
  const m = machineHits(query).get(name);
  return m ? h('small', { class: 'accent pick-target' }, m.slice(0, 2).join(' · ') + (m.length > 2 ? ` +${m.length - 2}` : '')) : null;
}
