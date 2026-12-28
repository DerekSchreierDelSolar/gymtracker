// Studio-Geräte von Herstellern (Technogym, Hammer Strength …) → Katalog-Übungen: Suche + „Mein Studio“ (wie Machines.kt).
// Daten: app/src/main/assets/machines.json → machine-data.js (gen-data).
import { CATALOG } from './data.js';
import { MACHINES, MACHINE_RULES } from './machine-data.js';
import { exName, catalogEntry, appLanguage, tr } from './core.js';
import { h, chip } from './ui.js';
import { store } from './store.js';

/** „Iso-Lateral D.Y. Row“ → [iso, lateral, dy, row] */
const words = s => s.toLowerCase().replaceAll('.', '').split(/[^\p{L}\p{N}]+/u).filter(Boolean);
/** Wortanfang („techno“) oder ab 5 Buchstaben zusammengeschrieben („hammerstrength“, „legpress“) */
const hit = (token, ws) => ws.some(w => w.startsWith(token)) || (token.length >= 5 && ws.join('').includes(token));

const LIST = Object.entries(MACHINES).flatMap(([brand, machines]) => Object.entries(machines)
  .map(([name, exercises]) => ({ brand, label: `${brand} ${name}`, words: words(`${brand} ${name}`), exercises })));

export const BRANDS = Object.keys(MACHINES);
const BY_EXERCISE = new Map();
for (const m of LIST) for (const ex of m.exercises) { if (!BY_EXERCISE.has(ex)) BY_EXERCISE.set(ex, []); BY_EXERCISE.get(ex).push(m); }
const GENERAL = new Set(MACHINE_RULES.general), SAME_AS = new Map(Object.entries(MACHINE_RULES.sameAs));

/** Geräte der Marken, an denen die Übung geht (eigene zuerst, sonst die der normalen Ausführung). */
function machinesOf(name, brands) {
  const of = n => (BY_EXERCISE.get(n) ?? []).filter(m => brands.includes(m.brand));
  const own = of(name);
  return own.length ? own : of(SAME_AS.get(name));
}

/** Gewählte Marken, die diese Version kennt */
export const studioBrands = () => BRANDS.filter(b => store.studioBrands.includes(b));
export const studioFilterOn = () => store.studioOnly && studioBrands().length > 0;

/** Übung im eigenen Studio machbar? Ohne Filter immer; Freihantel, Kabel, Multipresse und eigene Übungen gehen immer. */
export function studioAllows(name) {
  if (!studioFilterOn()) return true;
  return catalogEntry(name)?.equipment !== 'MASCHINE' || name.includes('(Multipresse') || GENERAL.has(name) || machinesOf(name, studioBrands()).length > 0;
}

/** „Technogym Selection 700 Low Row · Hammer Strength … +3“: je Marke das erste Gerät, höchstens 2 */
function studioHint(name) {
  const m = machinesOf(name, studioBrands());
  const shown = m.filter((x, i) => m.findIndex(y => y.brand === x.brand) === i).slice(0, 2);
  return m.length ? shown.map(x => x.label).join(' · ') + (m.length > shown.length ? ` +${m.length - shown.length}` : '') : null;
}

/** Chip „🏢 Mein Studio“ über den Übungslisten; erst sichtbar, wenn eine Marke gewählt ist (wie StudioChip). */
export const studioChip = () => studioBrands().length
  ? h('div', { class: 'chips studio-chip' }, chip('🏢 ' + tr('Mein Studio', 'My gym'), store.studioOnly, () => store.setStudioOnly(!store.studioOnly)))
  : null;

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

/** Kleine Zeile unter einer Übung: über welches Gerät sie gefunden wurde, sonst wie das Gerät in „Mein Studio“ heißt. */
export function machineHint(name, query = '') {
  const m = machineHits(query).get(name);
  const text = m ? m.slice(0, 2).join(' · ') + (m.length > 2 ? ` +${m.length - 2}` : '') : studioHint(name);
  return text ? h('small', { class: 'accent pick-target' }, text) : null;
}
