// Übungs-Wiki – entspricht Wiki.kt. Inhalte: wiki-data.js (erzeugt aus app/src/main/assets/wiki/*.json).

import { WIKI } from './wiki-data.js';
import { nameMatches, machineHits } from './machines.js';
import { MUSCLE_INFO } from './muscle-data.js';
import { SUPPLEMENTS } from './supplement-data.js';
import { KNOWLEDGE } from './knowledge-data.js';
import { MUSCLES } from './body-data.js';
import { CATALOG } from './data.js';
import { tr, exName, sortByName, isGerman, isCardio, GROUP_KEYS, groupLabel, groupColor, equipmentLabel } from './core.js';
import { exerciseIconHtml } from './pictograms.js';
import { statusNotice, h, icon, iconBtn, muted, dialog } from './ui.js';
import { nav, update, openDialog, closeDialog } from './nav.js';
import { screen } from './layout.js';
import { explain, explainDialog } from './explain.js';
import { muscleMap, musclesOf, levelsOf, bodyFigure, tappableFigure, muscleLabel, muscleOfRegion, PRIMARY_COLOR } from './bodymap.js';

/** [de, en] → aktuelle Sprache */
const t = pair => tr(pair[0], pair[1]);

const variants = new Map();
for (const c of CATALOG) {
  if (!variants.has(c.base)) variants.set(c.base, []);
  variants.get(c.base).push(c);
}
const byName = new Map(CATALOG.map(c => [c.name, c]));
/** Klammertext eines Katalog-Namens: „Bankdrücken (Kurzhantel)“ → „Kurzhantel“. */
const variantKey = c => c.name.slice(c.base.length).trim().replace(/^\(|\)$/g, '');

/** Wiki-Eintrag zu einer Übung (Katalog-Name oder Grundübung), null bei eigenen Übungen. */
export function wikiFor(name) {
  const cat = byName.get(name);
  const entry = WIKI[cat?.base ?? name] ?? null;
  const vm = cat && entry?.variantMuscles?.[variantKey(cat)];
  // Variante mit eigenen Muskeln (z. B. Griff): genannte Felder ersetzen die der Grundübung (wie Wiki.kt)
  return vm ? { ...entry, ...vm } : entry;
}

// ---------- Grund- vs. Isolationsübung (Roadmap 95, wie Compound.kt) ----------
/** true = Grundübung, false = Isolationsübung, null = kein Etikett (Cardio, Halte-, Sprungübungen, eigene Übungen) */
export const isCompound = name => wikiFor(name)?.compound ?? null;

/** Anteil im Workout + ob eine Isolationsübung vor einer Grundübung steht */
export function compoundMix(exercises) {
  const labels = exercises.map(isCompound).filter(x => x !== null);
  const firstIso = labels.indexOf(false);
  return { compound: labels.filter(x => x).length, isolation: labels.filter(x => !x).length,
    isolationFirst: firstIso >= 0 && labels.slice(firstIso).includes(true) };
}

/** Etikett „🏗 Grundübung“ / „🎯 Isolationsübung“; antippen = Erklärung */
export const compoundLabel = c => h('button', { class: 'chip compound-chip', onclick: () => explainDialog(explain.compound(c)) },
  c ? tr('🏗 Grundübung', '🏗 Compound exercise') : tr('🎯 Isolationsübung', '🎯 Isolation exercise'));

// ---------- Sicherheitshinweise pro Übung (Roadmap 44, wie Safety.kt) ----------
/** Kasten „⚠ Sicherheit“ (Wiki-Blatt, Info-Reiter, Übungsseite im Workout); null, wenn die Übung keinen Hinweis hat */
export const safetyBox = text => text ? h('div', { class: 'card safety-box' },
  h('b', null, tr('⚠ Sicherheit', '⚠ Safety')), h('p', null, text)) : null;

/** Zeile „⚠ Sicherheitshinweis – antippen“ im Training (Aufrufer prüft, ob die Übung noch neu ist) */
export function safetyLine(name) {
  const w = wikiFor(name)?.warning;
  if (!w) return null;
  return h('button', { class: 'safety-line', onclick: () => openDialog(() => dialog(tr('⚠ Sicherheit', '⚠ Safety'),
    h('p', null, t(w)), [{ label: 'OK', onClick: closeDialog }], closeDialog)) },
    tr('⚠ Sicherheitshinweis – antippen', '⚠ Safety note – tap to read'));
}

/** Anzeigename einer Grundübung. Englisch: kürzester EN-Name der Varianten (z. B. „Bench Press“). */
export function baseName(base) {
  if (isGerman()) return base;
  const en = (variants.get(base) ?? []).map(c => c.en).sort((a, b) => a.length - b.length)[0];
  return tr(base, en ?? base);
}

/** ⓘ-Button, der das Wiki zu einer Übung öffnet (nichts, wenn es keinen Eintrag gibt). */
export function wikiButton(name) {
  if (!wikiFor(name)) return null;
  return h('button', {
    class: 'icon-btn accent', 'aria-label': tr('Anleitung', 'How to'),
    onclick: e => { e.stopPropagation(); openWiki(name); },
  }, icon('info'));
}

export const openWiki = name => openDialog(() => wikiSheet(name));

/**
 * Wiki-Blatt von unten (wie ModalBottomSheet).
 * name = Katalog-Name (nur Hinweis zu dieser Variante) oder Grundübung (Hinweise zu allen Varianten).
 */
function wikiSheet(name) {
  return h('div', { class: 'dialog-backdrop sheet-backdrop', onclick: e => { if (e.target === e.currentTarget) closeDialog(); } },
    h('div', { class: 'sheet', role: 'dialog' },
      h('div', { class: 'sheet-handle', onclick: closeDialog }),
      h('div', { class: 'sheet-body wiki-article' }, wikiContent(name, { header: true, muscles: true }))));
}

/**
 * Inhalt des Wikis (für das Blatt und den Reiter „Info“ der Übungsdetails).
 * header = Symbol + Name, muscles = Körperdiagramm.
 */
export function wikiContent(name, { header, muscles }) {
  const entry = wikiFor(name);
  if (!entry) return null;
  const cat = byName.get(name);
  const base = cat?.base ?? name;
  const first = cat ?? variants.get(base)?.[0];
  const notes = cat
    ? (entry.variants?.[variantKey(cat)] ? [[equipmentLabel(cat.equipment), entry.variants[variantKey(cat)]]] : [])
    : (variants.get(base) ?? []).filter(c => entry.variants?.[variantKey(c)]).map(c => [exName(c.name), entry.variants[variantKey(c)]]);
  const m = muscles ? musclesOf(name) : null;
  return [
    header ? h('div', { class: 'wiki-head' },
      h('span', { html: exerciseIconHtml(first.name, first.group, 72) }),
      h('div', null, h('h2', null, cat ? exName(name) : baseName(base)), h('p', { class: 'accent' }, t(entry.muscles)))) : null,
    m ? muscleMap(levelsOf(m), { tap: true }) : null,
    // Grund- oder Isolationsübung (Roadmap 95)
    entry.compound != null ? h('div', null, compoundLabel(entry.compound)) : null,
    // Sicherheitshinweis (Roadmap 44)
    safetyBox(entry.warning ? t(entry.warning) : null),
    entry.how?.length ? [
      h('h3', null, tr('Ausführung', 'How to')),
      h('ol', { class: 'wiki-list' }, entry.how.map(p => h('li', null, t(p)))),
    ] : null,
    entry.tips?.length ? [
      h('h3', null, tr('Darauf achten', 'Watch out')),
      h('ul', { class: 'wiki-list warn' }, entry.tips.map(p => h('li', null, t(p)))),
    ] : null,
    notes.length ? [
      h('h3', null, cat ? tr('Speziell mit diesem Gerät', 'With this equipment') : tr('Varianten', 'Variations')),
      notes.map(([label, p]) => h('div', { class: 'wiki-note' }, h('b', null, label), h('p', null, t(p)))),
    ] : null,
    muted(tr('Allgemeine Hinweise – ersetzen keine Einweisung. Bei Schmerzen abbrechen.',
      'General guidance – not a substitute for coaching. Stop if it hurts.'), 'small wiki-disclaimer'),
  ];
}


// ---------- Muskel-Wiki (entspricht MuscleWiki.kt), Inhalte: muscle-data.js aus assets/muscles.json ----------

/** Grundübungen (ohne Cardio), bei denen der Muskel Hauptarbeit leistet – alphabetisch */
export function mainExercisesFor(muscle) {
  const bases = Object.keys(WIKI).filter(b => variants.get(b)?.some(c => !isCardio(c.group) && c.group !== 'DEHNEN'))
    .filter(b => { const m = musclesOf(b); return m && Object.entries(levelsOf(m)).some(([k, v]) => muscleOfRegion(k) === muscle && v >= 0.8); });
  return sortByName(bases, baseName);
}

export const openMuscle = id => { if (MUSCLE_INFO[id]) openDialog(() => muscleSheet(id)); };

function muscleSheet(id) {
  return h('div', { class: 'dialog-backdrop sheet-backdrop', onclick: e => { if (e.target === e.currentTarget) closeDialog(); } },
    h('div', { class: 'sheet', role: 'dialog' },
      h('div', { class: 'sheet-handle', onclick: closeDialog }),
      h('div', { class: 'sheet-body wiki-article' }, muscleContent(id))));
}

function muscleContent(id) {
  const m = MUSCLE_INFO[id];
  const fact = (label, text) => h('div', { class: 'muscle-fact' }, h('b', { class: 'accent' }, label), h('p', null, text));
  const list = (title, items, cls = '') => items?.length ? [h('h3', null, title), h('ul', { class: 'wiki-list bullets ' + cls }, items.map(p => h('li', null, t(p))))] : null;
  const exercises = mainExercisesFor(id);
  return [
    h('div', null, h('h2', null, muscleLabel(id)), h('p', { class: 'accent' }, m.latin)),
    h('div', { class: 'muscle-map' }, bodyFigure(k => (muscleOfRegion(k) === id ? PRIMARY_COLOR : null))),
    h('p', null, t(m.parts)),
    h('h3', null, tr('Anatomie', 'Anatomy')),
    fact(tr('Ursprung', 'Origin'), t(m.origin)),
    fact(tr('Ansatz', 'Insertion'), t(m.insertion)),
    fact(tr('Nerv', 'Nerve'), t(m.nerve)),
    list(tr('Funktion', 'Function'), m.function),
    m.everyday ? [h('h3', null, tr('Im Alltag', 'In everyday life')), h('p', null, t(m.everyday))] : null,
    list(tr('Häufige Beschwerden & Verletzungen', 'Common problems & injuries'), m.problems, 'warn'),
    list(tr('Dehnen', 'Stretching'), m.stretch, 'stretch'),
    list(tr('Wissenswertes', 'Good to know'), m.facts, 'facts'),
    exercises.length ? [
      h('h3', null, tr('Übungen (Hauptarbeit)', 'Exercises (main work)')),
      exercises.map(b => {
        const c = variants.get(b)[0];
        return h('button', { class: 'cat-row', onclick: () => openWiki(b) },
          h('span', { html: exerciseIconHtml(c.name, c.group, 64) }),
          h('div', { class: 'grow' }, h('span', null, baseName(b))),
          h('span', { class: 'muted' }, icon('chevron')));
      }),
    ] : null,
    muted(tr('Allgemeine Informationen, keine Diagnose und kein Ersatz für ärztlichen Rat. Bei starken oder anhaltenden Schmerzen, Taubheit oder Lähmungen ärztlich abklären.',
      'General information, not a diagnosis or a substitute for medical advice. See a doctor for severe or persistent pain, numbness or weakness.'), 'small wiki-disclaimer'),
  ];
}

/** Reiter „Muskeln“: antippbare Figur (ohne Suche) + Liste */
function muscleList(query) {
  const q = query.trim().toLowerCase();
  const ids = sortByName(Object.keys(MUSCLE_INFO).filter(id => MUSCLES[id] && (!q ||
    [MUSCLES[id].de, MUSCLES[id].en, muscleLabel(id), MUSCLE_INFO[id].latin, ...MUSCLE_INFO[id].parts, t(MUSCLE_INFO[id].parts)].some(s => s.toLowerCase().includes(q)))), muscleLabel);
  return [
    q ? null : h('div', { class: 'muscle-wiki-figure' }, tappableFigure(() => null, openMuscle),
      muted(tr('Muskel antippen oder aus der Liste wählen', 'Tap a muscle or pick one from the list'), 'small center')),
    ids.length ? wikiGroup(tr('Muskeln', 'Muscles'), ids.length) : statusNotice(tr('Kein Muskel gefunden.', 'No muscle found.'), 'search'),
    ids.map(id => h('button', { class: 'cat-row', onclick: () => openMuscle(id) },
      h('div', { class: 'grow' }, h('span', null, muscleLabel(id)), h('small', { class: 'muted' }, MUSCLE_INFO[id].latin)),
      h('span', { class: 'muted' }, icon('chevron')))),
  ];
}

// ---------- Supplement-Wiki (entspricht SupplementWiki.kt), Inhalte: supplement-data.js aus assets/supplements.json ----------

/** Kleinbuchstaben, Umlaute ausgeschrieben (wie Bot.norm) – für die Suche */
const norm = s => s.toLowerCase().replace(/ä/g, 'ae').replace(/ö/g, 'oe').replace(/ü/g, 'ue').replace(/ß/g, 'ss')
  .replace(/ı/g, 'i').replace(/œ/g, 'oe').replace(/æ/g, 'ae').normalize('NFD').replace(/\p{M}+/gu, '').replace(/[^a-z0-9]+/g, ' ').trim();
export const evidenceLabel = l => [tr('Kein Nutzen belegt', 'No proven benefit'), tr('Schwach belegt', 'Weak evidence'), tr('Teilweise belegt', 'Some evidence'), tr('Gut belegt', 'Well proven')][l] ?? '';
export const evidenceColor = l => ['#9E9E9E', '#EF6C00', '#F9A825', '#43A047'][l] ?? '#9E9E9E';
const evidenceBadge = l => h('span', { class: 'evidence-badge', style: `--ev:${evidenceColor(l)}` }, h('i'), evidenceLabel(l));

export const openSupplement = id => { if (SUPPLEMENTS[id]) openDialog(() => supplementSheet(id)); };

function supplementSheet(id) {
  const s = SUPPLEMENTS[id];
  const list = (title, items, cls = '') => items?.length ? [h('h3', null, title), h('ul', { class: 'wiki-list bullets ' + cls }, items.map(p => h('li', null, t(p))))] : null;
  return h('div', { class: 'dialog-backdrop sheet-backdrop', onclick: e => { if (e.target === e.currentTarget) closeDialog(); } },
    h('div', { class: 'sheet', role: 'dialog' },
      h('div', { class: 'sheet-handle', onclick: closeDialog }),
      h('div', { class: 'sheet-body wiki-article' },
        h('div', null, h('h2', null, t(s.name)), h('p', { class: 'accent' }, t(s.category))),
        h('div', { class: 'row-s' }, evidenceBadge(s.evidence), s.deficiencyOnly ? h('span', { class: 'deficiency-badge' }, tr('Nur bei Mangel', 'Only if deficient')) : null),
        h('p', { class: 'supp-summary' }, t(s.summary)),
        h('h3', null, tr('Was ist das?', 'What is it?')), h('p', null, t(s.what)),
        list(tr('Wirkung', 'Effect'), s.effects),
        h('h3', null, tr('Dosierung', 'Dosage')), h('p', null, t(s.dose)),
        s.timing[0] !== '–' ? [h('h3', null, tr('Einnahme', 'When to take')), h('p', null, t(s.timing))] : null,
        list(tr('Nebenwirkungen & Wechselwirkungen', 'Side effects & interactions'), s.risks, 'warn'),
        list(tr('Gut zu wissen', 'Good to know'), s.tips, 'facts'),
        muted(tr('Allgemeine Informationen, keine Beratung. Bei Erkrankungen, Medikamenten, Schwangerschaft oder Stillzeit vorher ärztlich abklären. Wettkampfsportler: nur geprüfte Produkte (z. B. Kölner Liste) wegen Dopinggefahr.',
          'General information, not advice. With medical conditions, medication, pregnancy or breastfeeding ask a doctor first. Competitive athletes: only tested products (e.g. Kölner Liste) because of doping risk.'), 'small wiki-disclaimer'))));
}

/** Reiter „Supplements“: nach Evidenz gruppiert (gut belegt zuerst), innerhalb alphabetisch */
function supplementList(query) {
  const q = norm(query);
  const all = Object.entries(SUPPLEMENTS)
    .filter(([, s]) => nav.wikiEvidence == null || s.evidence === nav.wikiEvidence)
    .filter(([, s]) => !q ||
    [...s.name, ...s.category, t(s.name), t(s.category)].some(x => norm(x).includes(q)) || s.keys.some(k => norm(k).includes(q)));
  return [
    q ? null : muted(tr('Was bringt was? Einstufung nach aktueller Studienlage – das meiste erreichst du über Training, Schlaf und Ernährung.',
      'What actually works? Rated by current evidence – most results come from training, sleep and diet.'), 'small'),
    all.length ? null : statusNotice(tr('Kein Supplement gefunden.', 'No supplement found.'), 'search'),
    [3, 2, 1, 0].map(level => {
      const group = sortByName(all.filter(([, s]) => s.evidence === level), ([, s]) => t(s.name));
      return group.length ? [
        wikiGroup(evidenceLabel(level), group.length, evidenceColor(level)),
        group.map(([id, s]) => h('button', { class: 'cat-row', onclick: () => openSupplement(id) },
          h('div', { class: 'grow' }, h('span', null, t(s.name)),
            s.deficiencyOnly ? h('span', { class: 'deficiency-badge' }, tr('Nur bei Mangel', 'Only if deficient')) : null,
            h('small', { class: 'muted' }, t(s.summary))),
          h('span', { class: 'muted' }, icon('chevron')))),
      ] : null;
    }),
  ];
}

// ---------- Wissensartikel (Roadmap 43, wie Knowledge.kt), Inhalte: knowledge-data.js aus assets/knowledge.json ----------
export const KNOWLEDGE_GROUPS = ['progress', 'technique', 'planning', 'body'];
export const knowledgeGroupLabel = g => ({ progress: tr('📈 Fortschritt', '📈 Progress'), technique: tr('🏋 Techniken', '🏋 Techniques'),
  planning: tr('🗓 Planung', '🗓 Planning') })[g] ?? tr('❤️ Körper', '❤️ Body');

export const openKnowledge = id => { if (KNOWLEDGE[id]) openDialog(() => knowledgeSheet(id)); };

function knowledgeSheet(id) {
  const a = KNOWLEDGE[id];
  return h('div', { class: 'dialog-backdrop sheet-backdrop', onclick: e => { if (e.target === e.currentTarget) closeDialog(); } },
    h('div', { class: 'sheet', role: 'dialog' },
      h('div', { class: 'sheet-handle', onclick: closeDialog }),
      h('div', { class: 'sheet-body wiki-article' },
        h('div', null, h('h2', null, `${a.emoji} ${t(a.title)}`), h('p', { class: 'accent' }, knowledgeGroupLabel(a.group))),
        h('div', { class: 'card knowledge-short' }, h('small', null, tr('Kurz gesagt', 'In short')), h('p', null, t(a.summary))),
        a.text.map(p => h('p', null, t(p))),
        h('h3', null, tr('So setzt du es um', 'How to apply it')),
        h('ul', { class: 'wiki-list checks' }, a.steps.map(p => h('li', null, t(p)))),
        a.app ? [h('h3', null, tr('In der App', 'In the app')), h('p', null, '📱 ' + t(a.app))] : null,
        muted(tr('Allgemeine Informationen, keine Beratung. Bei Schmerzen oder gesundheitlichen Problemen ärztlich abklären.',
          'General information, not advice. With pain or health problems, see a doctor.'), 'small wiki-disclaimer'))));
}

/** Kleiner Knopf „📚 Mehr dazu“ an Stellen in der App (wie KnowledgeLink) */
export const knowledgeLink = id => KNOWLEDGE[id] ? h('button', { type: 'button', class: 'knowledge-link',
  onclick: e => { e.stopPropagation(); openKnowledge(id); } }, tr('📚 Mehr dazu', '📚 Learn more')) : null;

/** Reiter „Wissen“: nach Gruppen, in Datei-Reihenfolge */
function knowledgeList(query) {
  const q = norm(query);
  const all = Object.entries(KNOWLEDGE).filter(([, a]) => !q ||
    [...a.title, t(a.title), t(a.summary)].some(x => norm(x).includes(q)) || a.keys.some(k => norm(k).includes(q)));
  return [
    all.length ? null : statusNotice(tr('Kein Artikel gefunden.', 'No article found.'), 'search'),
    KNOWLEDGE_GROUPS.map(g => {
      const list = all.filter(([, a]) => a.group === g);
      return list.length ? [
        wikiGroup(knowledgeGroupLabel(g), list.length),
        list.map(([id, a]) => h('button', { class: 'cat-row', onclick: () => openKnowledge(id) },
          h('span', { class: 'knowledge-emoji' }, a.emoji),
          h('div', { class: 'grow' }, h('span', null, t(a.title)), h('small', { class: 'muted' }, t(a.summary))),
          h('span', { class: 'muted' }, icon('chevron')))),
      ] : null;
    }),
  ];
}

function wikiGroup(label, count, color) {
  return h('h3', { class: 'wiki-group' }, color ? h('i', { style: 'background:' + color }) : null,
    label, h('small', null, String(count)));
}

function exerciseList(query) {
  const q = query.trim().toLowerCase();
  const hits = q ? machineHits(q) : null;
  const bases = [];
  for (const [base, list] of variants) {
    if (WIKI[base] && (!q || list.some(c => nameMatches(c.name, q) || hits.has(c.name)))) bases.push(list[0]);
  }
  if (!bases.length) return statusNotice(tr('Keine Übung gefunden.', 'No exercise found.'), 'search');
  return GROUP_KEYS.map(g => {
    const list = sortByName(bases.filter(c => c.group === g), c => baseName(c.base));
    return list.length ? [wikiGroup(groupLabel(g), list.length, groupColor(g)), list.map(c =>
      h('button', { class: 'cat-row', onclick: () => openWiki(c.base) },
        h('span', { html: exerciseIconHtml(c.name, g, 56) }),
        h('div', { class: 'grow' }, h('span', null, baseName(c.base)), h('small', { class: 'muted' }, t(WIKI[c.base].muscles))),
        h('span', { class: 'muted' }, icon('chevron'))))] : null;
  });
}

export function wikiScreen() {
  const tab = nav.wikiTab;
  const query = nav.wikiQueries[tab];
  const change = patch => {
    const main = document.querySelector('main.content');
    if (main) main.scrollTop = 0;
    update(patch);
  };
  const search = value => change({ wikiQueries: nav.wikiQueries.map((q, i) => i === tab ? value : q) });
  const placeholder = [tr('Übung suchen', 'Search exercise'), tr('Muskel suchen', 'Search muscle'),
    tr('Supplement suchen', 'Search supplement'), tr('Artikel suchen', 'Search articles')][tab];
  const filter = tab === 2 ? h('label', { class: 'wiki-filter' }, icon('filter', 22),
    h('select', { 'aria-label': tr('Filter', 'Filter'),
      onchange: e => change({ wikiEvidence: e.target.value === '' ? null : Number(e.target.value) }) },
      [null, 3, 2, 1, 0].map(level => h('option', { value: String(level ?? ''), selected: level === nav.wikiEvidence },
        level == null ? tr('Alle', 'All') : evidenceLabel(level))))) : null;
  return screen({
    title: tr('Wiki', 'Wiki'), back: true, key: 'wiki-' + tab,
    actions: [iconBtn('chat', () => update({ bot: true }), { label: tr('Fragen', 'Ask') })],
    content: h('div', { class: 'pad wiki-results' },
      h('div', { class: 'wiki-tools' },
        h('div', { class: 'wiki-tabs' },
          [tr('Übungen', 'Exercises'), tr('Muskeln', 'Muscles'), 'Supplements', tr('Wissen', 'Learn')].map((label, i) =>
            h('button', { 'aria-pressed': String(tab === i), onclick: () => update({ wikiTab: i }) },
              icon(['dumbbell', 'body', 'info', 'book'][i], 18), label))),
        h('div', { class: 'wiki-query' },
          h('div', { class: 'search wiki-search' }, icon('search', 20),
            h('input', { id: 'wiki-search', type: 'search', value: query, placeholder, 'aria-label': placeholder,
              autocomplete: 'off', enterkeyhint: 'search', oninput: e => search(e.target.value),
              onkeydown: e => { if (e.key === 'Enter') e.target.blur(); } }),
            query ? iconBtn('close', () => search(''), { label: tr('Zurücksetzen', 'Reset') }) : null), filter),
        filter && nav.wikiEvidence != null ? h('button', { class: 'chip selected', onclick: () => change({ wikiEvidence: null }) },
          evidenceLabel(nav.wikiEvidence), icon('close', 16)) : null),
      [exerciseList, muscleList, supplementList, knowledgeList][tab](query)),
  });
}
