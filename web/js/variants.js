// Übungen nach Grundübung zusammengefasst auswählen (wie ExerciseVariants.kt): In Listen zum Hinzufügen steht pro
// Grundübung eine Zeile („Brustpresse · 4 Ausführungen“), antippen öffnet das Blatt „Ausführung wählen“.
// Gilt für Workout bearbeiten, Katalog, „＋ Übung“ im freien Training und die Übungsauswahl bei Zielen (dort in der Liste).
// Gespeichert wird weiter immer der volle Name.
import { CATALOG } from './data.js';
import { tr, exName, equipmentOf, equipmentLabel, sortByName, favoritesFirst } from './core.js';
import { store } from './store.js';
import { exerciseIconHtml } from './pictograms.js';
import { h, icon } from './ui.js';
import { openDialog, closeDialog } from './nav.js';
import { baseName, wikiButton } from './wiki.js';
import { machineHint } from './machines.js';
import { nameWithStar, favoriteMark, isFav } from './favorites.js';

const BASE_OF = new Map(CATALOG.map(c => [c.name, c.base]));
const EN_OF = new Map(CATALOG.map(c => [c.name, c.en]));

/** Grundübung einer Katalog-Übung (null bei eigenen Übungen). */
export const catalogBase = name => BASE_OF.get(name) ?? null;

/** „Bankdrücken (Langhantel)“ → ['Bankdrücken', 'Langhantel'] (wie splitExerciseName) */
function split(display) {
  const i = display.lastIndexOf(' (');
  if (i <= 0 || !display.endsWith(')')) return [display, null];
  return [display.slice(0, i), display.slice(i + 2, -1)];
}

const has = (s, q) => (s ?? '').toLowerCase().includes(q);
const baseMatches = (base, names, q) => has(base, q) || has(baseName(base), q) ||
  names.some(n => has(split(exName(n))[0], q) || has(split(EN_OF.get(n) ?? '')[0], q));

/**
 * Fasst names nach Grundübung zusammen → [{ base, names }] (Reihenfolge = erstes Vorkommen). Eigene Übungen und Grundübungen
 * mit nur einer sichtbaren Ausführung bleiben einzeln (base = null). Trifft die Suche nur eine Ausführung („Multipresse“),
 * bleiben die Treffer einzeln.
 */
export function groupVariants(names, query = '') {
  const q = query.trim().toLowerCase();
  const byBase = new Map();
  for (const n of names) { const b = catalogBase(n); if (b) { if (!byBase.has(b)) byBase.set(b, []); byBase.get(b).push(n); } }
  const done = new Set(), out = [], matches = new Map(); // einmal pro Grundübung prüfen, nicht für jede Ausführung
  for (const n of names) {
    const b = catalogBase(n), group = b ? byBase.get(b) : null;
    if (!b || group.length < 2 || (q && !(matches.has(b) ? matches.get(b) : matches.set(b, baseMatches(b, group, q)).get(b)))) { out.push({ base: null, names: [n] }); continue; }
    if (!done.has(b)) { done.add(b); out.push({ base: b, names: group }); }
  }
  return out;
}

/** Ausführung = Klammertext des angezeigten Namens („Maschine“, „Kabelzug, liegend“). */
export const variantLabel = name => split(exName(name))[1] ?? exName(name);

const variantCount = n => tr(`${n} Ausführungen`, `${n} variations`); // Gruppen haben immer mindestens 2

/** Zeile einer Grundübung mit mehreren Ausführungen; status z. B. „✓ 1 im Workout“ (null = nichts davon gewählt). */
export function variantGroupRow(item, status, onClick, size = 72) {
  const first = item.names[0];
  return h('button', { class: ['pick-row', status && 'chosen'], onclick: onClick },
    h('span', { html: exerciseIconHtml(first, store.groupOf(first), size) }),
    h('span', { class: 'grow' },
      h('span', null, baseName(item.base), item.names.some(isFav) ? [' ', favoriteMark()] : null),
      h('small', { class: 'muted' }, variantCount(item.names.length)),
      status ? h('small', { class: 'accent pick-target' }, status) : null),
    h('span', { class: 'muted' }, icon('chevron')));
}

/**
 * Blatt „Brustpresse – Ausführung wählen“ (wie VariantSheet). chosen(n) = ✓, onPick(n) = angetippt,
 * closeOnPick = false hält das Blatt offen (Katalog), detail(n) = Zusatz unter der Ausführung.
 */
export function openVariantSheet(item, { chosen, onPick, closeOnPick = true, detail = () => null }) {
  openDialog(() => h('div', { class: 'dialog-backdrop sheet-backdrop', onclick: e => { if (e.target === e.currentTarget) closeDialog(); } },
    h('div', { class: 'sheet', role: 'dialog' },
      h('div', { class: 'sheet-handle', onclick: closeDialog }),
      h('div', { class: 'sheet-body' },
        h('h2', { class: 'headline' }, baseName(item.base)),
        h('p', { class: 'muted' }, tr('Ausführung wählen', 'Choose a variation')),
        // nach Ausführung sortiert („Kurzhantel“ vor „Kurzhantel, einarmig“), Favoriten zuerst
        favoritesFirst(sortByName(item.names, variantLabel), isFav).map(n => {
          const label = variantLabel(n), eq = equipmentOf(n) ? equipmentLabel(equipmentOf(n)) : null;
          const sub = [eq && !label.startsWith(eq) ? eq : null, detail(n)].filter(Boolean);
          return h('div', { class: 'cat-row variant-row', role: 'button', onclick: () => { if (closeOnPick) closeDialog(); onPick(n); } },
            h('div', { class: 'grow' }, h('span', null, nameWithStar(n, label)), sub.length ? h('small', { class: 'muted' }, sub.join(' · ')) : null, machineHint(n)),
            wikiButton(n),
            h('span', { class: ['add-mark', chosen(n) && 'accent'] }, chosen(n) ? '✓' : '+'));
        })))));
}
