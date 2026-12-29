// Übungs-Bausteine und Übungsdetail – entspricht ExerciseDetail.kt, Progression.kt (UI) und ExerciseTile.

import { nowMs, appLocale, addDays } from '../core.js';
import { explain, explainable } from '../explain.js';
import { rirLabel, rirChips, rirPrompt, oneRmTable } from '../effort.js';
import { wikiFor, wikiContent, knowledgeLink } from '../wiki.js';
import { musclesOf, muscleEditDialog, muscleSideCard, levelsOf } from '../bodymap.js';
import { store } from '../store.js';
import { fmtKg, fmtVol, fmtWU, wUnit, hasWeightField, toUnit, parseW, isLb,
  tr, exName, fmtSet, fmtW, fmtVolume, fmtDate, fmtDateTime, fmtTime, fmtSeconds, plural, isCardio, isTimed, equipmentOf,
  oneRepMax, parseNum, parseIntStrict, startOfToday, groupColor, catalogGroup, dayKey, monthIndex, startOfWeek,
  fmtShortDate, completionColor, SET_TYPES, setTypeOf, setTypeLabel, setLabels, isWork, isTop,
  appLanguage, catalogEntry, groupLabel, equipmentLabel,
} from '../core.js';
import { progressionSuggestion } from '../stats.js';
import { exerciseIconHtml, exerciseImageUrl } from '../pictograms.js';
import { statusNotice, h, icon, iconBtn, chip, dialog, textField, progressChart, onTick, muted, undoToast, showHint, hintUsed, toast } from '../ui.js';
import { nav, rerender, openDialog, closeDialog, goBack, go } from '../nav.js';
import { screen } from '../layout.js';
import { favoriteBtn, favoriteMark } from '../favorites.js';

// ---------- Kachel ----------

/** Übungskachel: Bild, Name (2 Zeilen), letzter Eintrag. */
export function exerciseTile(name, group, onClick, extra = {}) {
  const last = store.setsFor(name)[0];
  const photo = exerciseImageUrl(name);
  const tile = h('button', {
    class: ['tile', extra.cls], 'data-name': name,
    onclick: e => { if (tile.dataset.longPressed) delete tile.dataset.longPressed; else onClick(e); }, // nach langem Drücken kein Öffnen
    style: `--tint:${groupColor(group)}`,
  },
  photo ? h('img', { class: 'tile-image', src: photo, alt: '', loading: 'lazy' })
    : h('span', { class: 'tile-image', html: exerciseIconHtml(name, group, 88) }),
  tileName(exName(name)),
  h('small', null, last ? fmtSet(last, isCardio(group)) : '–'),
  extra.favorite ? favoriteMark() : null);
  if (extra.onLongPress) onLongPress(tile, extra.onLongPress);
  return tile;
}

/** „Bankdrücken (Langhantel)“ → ['Bankdrücken', 'Langhantel'] (wie splitExerciseName in HomeScreen.kt). */
export function splitExerciseName(display) {
  const i = display.lastIndexOf(' (');
  if (i <= 0 || !display.endsWith(')')) return [display, null];
  return [display.slice(0, i), display.slice(i + 2, -1)];
}

/** Kachel-Name: Grundübung + darunter klein das Gerät; feste Höhe, damit alle Kacheln gleich hoch sind. */
function tileName(display) {
  const [base, detail] = splitExerciseName(display);
  return h('span', { class: 'tile-name', lang: appLanguage },
    // Ein einzelnes Wort bleibt in einer Zeile und wird dafür kleiner (CSS: --chars, wie autoSize in ExerciseTile)
    base.includes(' ') ? h('span', { class: 'tile-base' }, base)
      : h('span', { class: 'tile-base one-word', style: `--chars:${base.length}` }, base), detail ? h('small', { class: 'tile-detail' }, detail) : null);
}

/** Gedrückt halten (0,5 s, ohne zu wischen) → fn; der Klick danach öffnet nichts (siehe exerciseTile; wie combinedClickable). */
function onLongPress(el, fn) {
  let timer = null, x = 0, y = 0;
  const cancel = () => { clearTimeout(timer); timer = null; };
  el.addEventListener('pointerdown', e => {
    delete el.dataset.longPressed; x = e.clientX; y = e.clientY;
    timer = setTimeout(() => { el.dataset.longPressed = '1'; navigator.vibrate?.(20); fn(); }, 500);
  });
  el.addEventListener('pointermove', e => { if (timer && Math.hypot(e.clientX - x, e.clientY - y) > 10) cancel(); });
  ['pointerup', 'pointercancel', 'pointerleave'].forEach(t => el.addEventListener(t, cancel));
  el.addEventListener('contextmenu', e => e.preventDefault());
}

// ---------- Vorschlag ----------

/** Karte mit Gewichts-Vorschlag und „Übernehmen“ (füllt das kg-Feld). */
export function progressionHint(name, before = startOfToday()) {
  const s = progressionSuggestion(store, name, before);
  if (!s) return null;
  return h('div', { class: 'card hint' },
    h('span', { class: 'hint-emoji' }, '💡'),
    h('div', { class: 'grow' }, h('b', null, s.title), h('small', null, s.reason)),
    s.weight != null ? h('button', {
      class: 'btn text', onclick: () => { inputState(name).weight = fmtWU(s.weight); rerender(); },
    }, tr('Übernehmen', 'Apply')) : null);
}

// ---------- Eingabe eines Satzes ----------

/** Eingabewerte je Übung (bleiben erhalten, solange die App offen ist); anfangs leer, nach jedem Satz geleert. */
const inputs = new Map();

/** Letzter Aufwärmsatz der Übung als Feldtext (nur für den ersten Satz eines Trainings), sonst leer */
function lastWarmupText(name) {
  const wu = store.setsFor(name).find(x => x.type === 'WARMUP');
  return { weight: wu ? fmtWU(wu.weight) : '', reps: wu ? String(wu.reps) : '' };
}

/** Gewicht ins kg-Feld der Übung schreiben (🎯-Zeile im Training, Roadmap 76) */
export function applyWeight(name, kg) {
  inputState(name).weight = fmtWU(kg);
  rerender();
}

// ---------- Früheren Satz übernehmen (Roadmap 30, wie RepeatSet.kt) ----------

/**
 * Vorschlag für die Felder: { set, number } oder null. Immer der gleiche Satz wie am letzten Trainingstag vor `since`
 * (Trainingsstart bzw. heute 0 Uhr): 2. Arbeitssatz heute → 2. Arbeitssatz vom letzten Mal; damals weniger Sätze → der letzte.
 * Aufwärmsätze werden getrennt gezählt. number = Nummer des Arbeitssatzes (Aufwärmen: null).
 * Noch nie vorher trainiert → letzter Satz von eben (now = true).
 */
export function repeatCandidate(name, warmup, since = startOfToday()) {
  const sets = store.setsFor(name).filter(s => (warmup ? s.type === 'WARMUP' : isWork(s))); // neueste zuerst
  const current = sets.filter(s => s.time >= since), before = sets.filter(s => s.time < since);
  if (!before.length) return current.length ? { set: current[0], number: null, now: true } : null;
  const day = before.filter(s => dayKey(s.time) === dayKey(before[0].time)).reverse(); // in Trainings-Reihenfolge
  const i = Math.min(current.length, day.length - 1);
  return { set: day[i], number: warmup ? null : i + 1, now: false };
}

const repeatFilledText = () => tr('Übernommen – mit ＋ speichern', 'Filled in – tap ＋ to save');

/** Satz in die Felder seiner Übung schreiben (nicht speichern) */
function fillFrom(st, set) {
  const name = set.exercise;
  const cardio = isCardio(store.groupOf(name)), timed = isTimed(name);
  const showWeight = !cardio && (!timed || equipmentOf(name) !== 'KOERPER');
  if (showWeight) st.weight = timed && set.weight === 0 ? '' : fmtWU(set.weight);
  st.reps = String(set.reps);
  st.tried = false;
  st.filled = true;
}

/** ↻ im Verlauf: Satz übernehmen, Hinweis als Toast (die Felder sind evtl. weiter oben) */
export function repeatSet(set) {
  fillFrom(inputState(set.exercise), set);
  toast(repeatFilledText());
  rerender();
}

function inputState(name) {
  if (!inputs.has(name)) inputs.set(name, { weight: '', reps: '', watchStart: null, type: 'NORMAL' });
  return inputs.get(name);
}

const mmss = sec => `${Math.floor(sec / 60)}:${String(sec % 60).padStart(2, '0')}`;

/**
 * kg + Wdh. (bzw. Minuten bei Cardio, Sekunden bei Zeitübungen) mit Button.
 * onAdded: wird nach dem Eintragen aufgerufen (Trainingsmodus startet damit die Pause).
 * warmupKey: im Training gesetzt (= Trainingsstart), wenn die Übung dort noch keinen Satz hat → erster Satz
 * „Aufwärmen“ (wie startWithWarmup in ExerciseDetail.kt); einmal je Training, danach bleibt die Auswahl des Nutzers.
 * Im Übungsdetail (freies Training) = „day-JJJJMMTT“, solange die Übung heute noch keinen Satz hat.
 * since: ab wann Sätze zu „jetzt“ zählen (Trainingsstart) – davor ist „letztes Mal“.
 * defaultWeight: Standardgewicht (kg) aus dem Workout – steht im Gewichtsfeld, „Wie letztes Mal“ entfällt.
 */
export function setInput(name, onAdded = () => {}, warmupKey = null, since = startOfToday(), defaultWeight = null) {
  const cardio = isCardio(store.groupOf(name));
  const timed = isTimed(name);
  const st = inputState(name);
  // Neues Training: Typ Aufwärmen, Felder mit dem letzten Aufwärmsatz vorbelegen (einmal je Training)
  if (warmupKey != null && st.warmupKey !== warmupKey && !cardio && !timed) {
    st.type = 'WARMUP'; st.warmupKey = warmupKey;
    Object.assign(st, lastWarmupText(name));
  }
  // Standardgewicht einmal je Training (bzw. nach Änderung) ins leere Feld; ein altes, unverändertes vorher entfernen
  const defText = defaultWeight != null && hasWeightField(name, store.groupOf(name)) ? fmtWU(defaultWeight) : null;
  const defKey = defText != null ? since + '|' + defText : null;
  if ((st.defKey ?? null) !== defKey) {
    if (st.defText != null && st.weight === st.defText && !st.reps.trim()) st.weight = '';
    st.defKey = defKey; st.defText = defText;
    if (defText != null && !st.weight.trim() && !st.reps.trim()) st.weight = defText;
  }
  const changeType = t => {
    // unverändert vorbelegter Aufwärmsatz → Arbeitssatz: Standardgewicht einsetzen
    const wu = lastWarmupText(name);
    if (defText != null && st.type === 'WARMUP' && st.weight === wu.weight && st.reps === wu.reps) { st.weight = defText; st.reps = ''; }
    st.type = t;
  };
  // Chip „Wie eben“ nur bei leeren Feldern: beim Wechsel leer ↔ nicht leer neu zeichnen
  let wasBlank = !st.weight.trim() && !st.reps.trim();
  const syncRepeat = () => {
    const blank = !st.weight.trim() && !st.reps.trim();
    if (blank !== wasBlank) { wasBlank = blank; rerender(); }
  };
  const showWeight = !cardio && (!timed || equipmentOf(name) !== 'KOERPER');
  const idBase = 'in-' + name.replace(/\W+/g, '_');

  const add = () => {
    const w = cardio ? 0 : parseW(st.weight) ?? (timed ? 0 : null);
    const r = parseIntStrict(st.reps);
    if (w == null || w < 0 || r == null || r <= 0) {
      // Felder rot + Hinweis (wie SetInput in ExerciseDetail.kt), dazu kurzes Wackeln
      st.tried = true;
      rerender();
      document.getElementById(idBase + '-row')?.classList.add('shake');
      return;
    }
    // Ungewöhnlicher Wert (Tippfehler?) → erst nachfragen
    const odd = implausibleSet(name, w, r);
    if (odd) {
      openDialog(() => dialog(tr('Wirklich eintragen?', 'Log this set?'), h('p', null, odd), [
        { label: tr('Korrigieren', 'Fix it'), onClick: closeDialog },
        { label: tr('Ja, eintragen', 'Yes, log it'), onClick: () => { closeDialog(); save(w, r); } },
      ], closeDialog));
      return;
    }
    save(w, r);
  };
  const save = (w, r) => {
    st.tried = false;
    st.watchStart = null;
    const added = store.addSet(name, w, r, st.type ?? 'NORMAL');
    // Nach einem Arbeitssatz: freiwillige Abfrage „Wdh. in Reserve“ (effort.js)
    st.rirFor = (st.type ?? 'NORMAL') !== 'WARMUP' && !cardio && !timed ? added.id : null; // Speichern hat schon neu gezeichnet → unten erneut
    st.weight = defText ?? ''; st.reps = ''; st.filled = false; // nach jedem Satz leeren (bzw. wieder Standardgewicht)
    st.type = 'NORMAL'; // nach jedem Satz wieder „Normal“
    onAdded();
    rerender();
  };

  let watch = null;
  if (timed) {
    const running = st.watchStart != null;
    const shown = running ? Math.max(0, Math.floor((nowMs() - st.watchStart) / 1000)) : parseIntStrict(st.reps) ?? 0;
    const display = h('div', { class: 'stopwatch-time' }, mmss(shown));
    if (running) onTick(() => { display.textContent = mmss(Math.max(0, Math.floor((nowMs() - st.watchStart) / 1000))); });
    watch = h('div', { class: 'card stopwatch' },
      h('div', { class: 'grow' }, h('small', { class: 'muted' }, tr('Stoppuhr', 'Stopwatch')), display),
      h('button', {
        class: ['btn', running && 'danger-fill'],
        onclick: () => {
          if (running) {
            st.reps = String(Math.max(1, Math.floor((nowMs() - st.watchStart) / 1000)));
            st.watchStart = null;
          } else st.watchStart = nowMs();
          rerender();
        },
      }, running ? null : icon('play', 18), running ? tr('Stopp', 'Stop') : 'Start'));
  }

  return h('div', { class: 'set-input' }, watch,
    // Welches Gewicht eintragen? (Roadmap 75, nur bis 3 Arbeitssätze)
    inputHintLine(name),
    // Drop-Satz / Versagen gewählt → Artikel dazu (Roadmap 43)
    st.type === 'DROP' ? knowledgeLink('dropset') : st.type === 'FAILURE' ? knowledgeLink('rir') : null,
    // ↻ Wie letztes Mal, passend zum aktuellen Satz (Roadmap 30) – nur bei leeren Feldern; der Platz bleibt, damit beim Tippen nichts springt
    // mit Standardgewicht entfällt er
    defText == null ? repeatSlot(name, st, cardio, since) : null,
    h('div', { class: 'row', id: idBase + '-row', onanimationend: e => e.currentTarget.classList.remove('shake') },
      showWeight ? textField({
        id: idBase + '-w', label: wUnit(), value: st.weight, inputmode: 'decimal',
        oninput: v => { st.weight = v; st.tried = false; syncRepeat(); }, onenter: add,
        cls: st.tried && ((parseW(st.weight) == null && !timed) || parseW(st.weight) < 0) ? 'error' : '',
      }) : null,
      textField({
        id: idBase + '-r', label: cardio ? tr('Minuten', 'Minutes') : timed ? tr('Sekunden', 'Seconds') : tr('Wdh.', 'Reps'),
        value: st.reps, inputmode: 'numeric', oninput: v => { st.reps = v; st.tried = false; syncRepeat(); }, onenter: add,
        cls: st.tried && !((parseIntStrict(st.reps) ?? 0) > 0) ? 'error' : '',
      }),
    ),
    stepRow(showWeight, timed, st),
    h('div', { class: 'row set-actions' },
      // Satz-Typ: antippen = nächster Typ (N → A → D → V); bei Cardio nicht sinnvoll
      cardio ? null : setTypeButton(st.type ?? 'NORMAL', () => {
        changeType(SET_TYPES[(SET_TYPES.indexOf(st.type ?? 'NORMAL') + 1) % SET_TYPES.length]);
        rerender();
      }),
      h('button', { class: 'btn save-set', onclick: add }, icon('add', 20), cardio ? tr('Eintragen', 'Log') : tr('Satz hinzufügen', 'Add set'))),
    st.tried ? statusNotice(cardio ? tr('Bitte Minuten eintragen.', 'Please enter minutes.')
      : timed ? tr('Bitte Sekunden eintragen (oder Stoppuhr nutzen).', 'Please enter seconds (or use the stopwatch).')
        : tr('Bitte Gewicht und Wiederholungen eintragen.', 'Please enter weight and reps.'), 'info', true) : null,
    st.rirFor != null ? rirPrompt(n => { store.setRir(st.rirFor, n); st.rirFor = null; rerender(); }, () => { st.rirFor = null; rerender(); }) : null);
}

/** Fester Platz über den Feldern: Chip „↻ Wie letztes Mal …“, nach dem Übernehmen „✓ Übernommen“, sonst leer */
function repeatSlot(name, st, cardio, since) {
  const blank = !st.weight.trim() && !st.reps.trim();
  const c = repeatCandidate(name, st.type === 'WARMUP', since);
  const content = blank && st.watchStart == null && c
    ? h('button', { class: 'chip repeat-chip', onclick: () => { fillFrom(st, c.set); rerender(); } },
      (c.now ? tr('↻ Wie eben: ', '↻ Same as before: ')
        : c.number ? tr(`↻ Wie letztes Mal (Satz ${c.number}): `, `↻ Like last time (set ${c.number}): `)
          : tr('↻ Wie letztes Mal: ', '↻ Like last time: ')) + fmtSet(c.set, cardio))
    : st.filled && !blank ? h('small', { class: 'repeat-filled' }, '✓ ' + repeatFilledText()) : null;
  return c || content ? h('div', { class: 'repeat-slot' }, content) : null;
}

/**
 * Tippfehler-Schutz (wie implausibleSet in ExerciseDetail.kt): Hinweistext bei ungewöhnlichem Satz, sonst null.
 * Gewicht: mehr als 1,5× und mindestens 10 kg über dem bisherigen Höchstgewicht aus Arbeitssätzen (ohne Aufwärmen; ohne Verlauf: über 300 kg).
 */
export function implausibleSet(name, weight, reps) {
  const cardio = isCardio(store.groupOf(name)), timed = isTimed(name);
  if (cardio) return reps > 300 ? tr(`${reps} Minuten sind über 5 Stunden. Tippfehler?`, `${reps} minutes is over 5 hours. Typo?`) : null;
  if (timed && reps > 1800) return tr(`${reps} Sekunden sind über 30 Minuten. Tippfehler?`, `${reps} seconds is over 30 minutes. Typo?`);
  if (!timed && reps > 100) return tr(`${reps} Wiederholungen in einem Satz? Tippfehler?`, `${reps} reps in one set? Typo?`);
  // nur Arbeitssätze: nach einem leichten Aufwärmsatz ist der Sprung zum Arbeitsgewicht normal
  const best = Math.max(0, ...store.setsOf(name).filter(isWork).map(s => s.weight));
  if (best > 0 && weight > best * 1.5 && weight - best >= 10) return tr(
    `${fmtKg(weight)} ist deutlich mehr als dein bisheriges Höchstgewicht (${fmtKg(best)}). Tippfehler?`,
    `${fmtKg(weight)} is far more than your heaviest so far (${fmtKg(best)}). Typo?`);
  if (best === 0 && weight > 300) return tr(`${fmtKg(weight)}? Tippfehler?`, `${fmtKg(weight)}? Typo?`);
  return null;
}

// ---------- Satz-Zeile + Bearbeiten ----------

// ---------- Eingabe-Hinweis pro Gerät (Roadmap 75, wie InputHint.kt) ----------
export const HINT_UNTIL_SETS = 3;
/** Grundübungen, bei denen nur die Scheiben zählen (Schlitten nicht) */
const PLATES_ONLY = new Set(['Beinpresse', 'Hackenschmidt-Kniebeugen']);

/** Hinweis-Text für die Übung, null = keiner (Cardio, Zeitübung, unbekanntes Gerät) */
export function inputHint(name) {
  if (isCardio(store.groupOf(name)) || isTimed(name)) return null;
  let text = null;
  if (PLATES_ONLY.has(catalogEntry(name)?.base)) text = tr('Nur die Scheiben, Schlitten nicht mitzählen', "Plates only, don't count the sled");
  else switch (equipmentOf(name)) {
    case 'KURZHANTEL': text = tr('Gewicht einer Hantel', 'Weight of one dumbbell'); break;
    case 'LANGHANTEL': { const it = isLb() ? '45 lbs' : '20 kg';
      text = tr(`Gesamtgewicht inkl. Stange (meist ${it})`, `Total weight incl. bar (usually ${it})`); break; }
    case 'MASCHINE': text = tr('Wie auf dem Gerät angezeigt', 'As shown on the machine'); break;
    case 'KABEL': text = tr('Gewicht am Stapel', 'Weight on the stack'); break;
    case 'KETTLEBELL': text = tr('Gewicht einer Kettlebell', 'Weight of one kettlebell'); break;
    case 'KOERPER': text = tr('Nur Zusatzgewicht – 0 = ohne', 'Added weight only – 0 = none'); break;
    case 'BAND': text = tr('Gewicht leer lassen oder 0 – Stärke gern als Notiz', 'Leave weight empty or 0 – note the band strength if you like'); break;
  }
  // einseitige Varianten („…, einarmig“ / „…, einbeinig“)
  const oneSided = name.includes('einarmig') || name.includes('einbeinig');
  const side = tr('Wdh. pro Seite', 'reps per side');
  return text && oneSided ? `${text} · ${side}` : oneSided ? side : text;
}

/** Graue Zeile über den Eingabefeldern; verschwindet ab 3 Arbeitssätzen der Übung */
function inputHintLine(name) {
  if (store.setsOf(name).filter(isWork).length >= HINT_UNTIL_SETS) return null;
  const hint = inputHint(name);
  return hint ? h('small', { class: 'muted input-hint' }, 'ⓘ ' + hint) : null;
}

function setTypeButton(type, onclick) {
  return h('button', { class: ['set-type-btn', 'st-' + type], onclick, 'aria-label': tr('Satz-Typ', 'Set type') + ' · ' + setTypeLabel(type) },
    setTypeLabel(type), h('span', { 'aria-hidden': 'true' }, '↻'));
}

/** Liste älteste zuerst → Satz-Zeilen neueste zuerst, Arbeitssätze nummeriert, Aufwärmsätze „A“. */
export function setRows(list, cardio, repeatable = false) {
  const sorted = list.slice().sort((a, b) => a.time - b.time);
  const labels = setLabels(sorted);
  // ↻ nur an früheren Tagen – für heute gibt es den Chip über den Feldern (Roadmap 30)
  const today = dayKey(nowMs());
  return sorted.map((s, i) => setRow(s, labels[i], cardio, repeatable && dayKey(s.time) !== today)).reverse();
}

/** Satz-Zeile; ganze Zeile antippen = bearbeiten (kein Stift-Symbol). `label` = „1.“ … bzw. „A“. */
export function setRow(set, label, cardio, repeatable = false) {
  const type = setTypeOf(set);
  return h('div', { class: ['set-row', 'tap', !isWork(set) && 'warmup'], role: 'button', onclick: () => { hintUsed('set'); editSetDialog(set, cardio); } },
    h('span', { class: ['set-label', 'st-' + type] }, label),
    h('span', null, ' ' + fmtSet(set, cardio)),
    type === 'DROP' || type === 'FAILURE' ? h('span', { class: ['set-tag', 'st-' + type] }, setTypeLabel(type)) : null,
    set.rir != null ? h('small', { class: 'muted rir-tag' }, ' · ' + rirLabel(set.rir)) : null,
    h('span', { class: 'grow' }),
    h('small', { class: 'muted' }, fmtTime(set.time)),
    // ↻ = diesen Satz in die Eingabefelder holen
    repeatable ? h('button', {
      class: 'repeat-btn', 'aria-label': tr('Satz übernehmen', 'Use this set'),
      onclick: e => { e.stopPropagation(); repeatSet(set); },
    }, '↻') : null);
}

/** Motivierende Zeile mit dem Rekord (wie RecordLine in ExerciseDetail.kt). */
export function recordLine(allSets, cardio, timed) {
  const history = allSets.filter(isTop); // ohne Aufwärm-/Drop-Sätze
  const today = dayKey(nowMs());
  const byTime = cardio || timed;
  const best = history.length ? history.reduce((a, b) =>
    (byTime ? b.reps > a.reps : b.weight > a.weight || (b.weight === a.weight && b.reps > a.reps)) ? b : a) : null;
  const before = history.filter(s => dayKey(s.time) !== today);
  const beatsOld = best && dayKey(best.time) === today && before.length &&
    !before.some(s => byTime ? s.reps >= best.reps : s.weight > best.weight || (s.weight === best.weight && s.reps >= best.reps));
  const [emoji, text] = !best
    ? ['💪', tr('Erstes Mal – heute setzt du deinen ersten Rekord!', 'First time – today you set your first record!')]
    : beatsOld
      ? ['🔥', tr('Neuer Rekord heute: ', 'New record today: ') + fmtSet(best, cardio) + tr(' – stark!', ' – great job!')]
      : ['🏆', tr('Rekord: ', 'Record: ') + fmtSet(best, cardio) + ` (${fmtDate(best.time)})` + tr(' – schaffst du heute mehr?', ' – can you beat it today?')];
  return h('div', { class: 'card glass record-line' }, h('span', null, emoji), h('span', null, text));
}

export function editSetDialog(set, cardio) {
  const st = { weight: fmtWU(set.weight), reps: String(set.reps), type: setTypeOf(set), rir: set.rir ?? null };
  openDialog(() => {
    const w = cardio ? 0 : parseW(st.weight);
    const r = parseIntStrict(st.reps);
    const valid = w != null && w >= 0 && r != null && r > 0;
    return dialog(tr('Eintrag bearbeiten', 'Edit entry'), [
      muted(fmtDateTime(set.time)),
      h('div', { class: 'row' },
        cardio ? null : textField({ id: 'edit-w', label: wUnit(), value: st.weight, inputmode: 'decimal', oninput: v => { st.weight = v; rerender(); } }),
        textField({
          id: 'edit-r', label: cardio ? tr('Minuten', 'Minutes') : isTimed(set.exercise) ? tr('Sekunden', 'Seconds') : tr('Wdh.', 'Reps'),
          value: st.reps, inputmode: 'numeric', oninput: v => { st.reps = v; rerender(); },
        })),
      // Satz-Typ (nicht bei Cardio)
      cardio ? null : h('div', { class: 'chips wrap' },
        SET_TYPES.map(t => chip(setTypeLabel(t), st.type === t, () => { st.type = t; rerender(); }))),
      // Wdh. in Reserve (optional, nur Kraft mit Wiederholungen) – wie EditSetDialog
      !cardio && !isTimed(set.exercise) && st.type !== 'WARMUP'
        ? [h('b', { class: 'small-title' }, tr('Wdh. in Reserve (optional)', 'Reps in reserve (optional)')), rirChips(st.rir, n => { st.rir = n; rerender(); })] : null,
      h('button', {
        class: 'btn text danger',
        // sofort löschen, unten „Rückgängig“ (wie EditSetDialog in ExerciseDetail.kt)
        onclick: () => { store.deleteSet(set); closeDialog(); undoToast(tr('Satz gelöscht', 'Set deleted'), () => store.restoreSet(set)); },
      }, icon('delete', 18), tr('Eintrag löschen', 'Delete entry')),
    ], [
      { label: tr('Abbrechen', 'Cancel'), onClick: closeDialog },
      { label: tr('Speichern', 'Save'), disabled: !valid, onClick: () => { store.updateSet(set, w, r, st.type, st.rir); closeDialog(); } },
    ], closeDialog);
  });
}

// ---------- Bildschirm: Übung mit Sätzen & Fortschritt ----------

// Zustand der Detailansicht (wie rememberSaveable): gewählter Reiter je Übung, Fortschritt-Einstellungen
const tabOf = {};

/** Übung mit bestimmtem Reiter öffnen (0 Training, 1 Fortschritt, 2 Info), z. B. aus dem Rückblick (Roadmap 35) */
export function openExerciseTab(name, tab) {
  tabOf[name] = tab;
  go({ exercise: name });
}
let progBucket = 'DAY', progMetric = 'MAX';

export function exerciseDetailScreen(name) {
  const group = store.groupOf(name);
  const cardio = isCardio(group);
  const timed = isTimed(name);
  const history = store.setsFor(name);

  // Reiter: Training (Eingabe + Verlauf), Fortschritt, Info (Muskeln + Wiki)
  const tabs = [tr('Training', 'Training'), tr('Fortschritt', 'Progress'), tr('Info', 'Info')];
  const tab = Math.min(tabOf[name] ?? 0, tabs.length - 1);

  // Nach Tag gruppiert, neuester zuerst
  const days = new Map();
  for (const s of history) {
    const d = fmtDate(s.time);
    if (!days.has(d)) days.set(d, []);
    days.get(d).push(s);
  }
  const [title, detail] = splitExerciseName(exName(name));
  const equipment = equipmentOf(name);
  const device = equipment ? equipmentLabel(equipment) : null;
  const meta = label => [...new Set([groupLabel(group), label].filter(Boolean))].join(' · ');

  const deleteDialog = () => openDialog(() => dialog(tr('Übung löschen?', 'Delete exercise?'),
    h('p', null, tr(`„${exName(name)}“ und alle zugehörigen Sätze werden gelöscht.`, `"${exName(name)}" and all of its sets will be deleted.`)),
    [
      { label: tr('Abbrechen', 'Cancel'), onClick: closeDialog },
      { label: tr('Löschen', 'Delete'), danger: true, onClick: () => { closeDialog(); store.deleteExercise(name); goBack(); } },
    ], closeDialog));

  let content;
  if (tab === 0) {
    content = [
      recordLine(history, cardio, timed),
      progressionHint(name),
      // Freies Training: Übung heute noch nicht gemacht → erster Satz „Aufwärmen“ (einmal je Tag)
      setInput(name, () => {}, history.some(s => dayKey(s.time) === dayKey(nowMs())) ? null : 'day-' + dayKey(nowMs())),
      noteButton(name),
      days.size ? h('div', null, h('h2', { class: 'section exercise-history' }, tr('Verlauf', 'History'),
        h('small', null, plural(history.length, tr('Satz', 'set'), tr('Sätze', 'sets')))),
        showHint('set') ? muted(tr('Satz antippen zum Bearbeiten', 'Tap a set to edit'), 'small') : null) : null,
      [...days.entries()].map(([day, list]) => historyDayCard(day, list, cardio, timed, true)),
    ];
  } else if (tab === 1) content = exerciseProgress(history, cardio, timed);
  else {
    // Info: Muskeln (Vorder-/Rückseite) + Wiki
    const m = musclesOf(name);
    const custom = catalogGroup(name) == null;
    const muscles = wikiFor(name)?.muscles;
    content = [
      h('div', { class: 'card pad-m glass exercise-info' }, h('b', null, exName(name)), h('small', null, muscles ? tr(...muscles) || meta(device) : meta(device))),
      m ? [muscleSideCard('FRONT', levelsOf(m)), muscleSideCard('BACK', levelsOf(m), true)]
        : statusNotice(tr('Noch keine Muskeln festgelegt.', 'No muscles set yet.'), 'body'),
      custom ? h('button', { class: 'btn text', onclick: () => muscleEditDialog(name) },
        m ? tr('Muskeln bearbeiten', 'Edit muscles') : tr('Muskeln festlegen', 'Set muscles')) : null,
      wikiFor(name) ? h('div', { class: 'wiki-inline' }, wikiContent(name, { header: false, muscles: false })) : null,
    ];
  }

  return screen({
    title, subtitle: meta(detail || device), back: true, key: `ex-${name}-${tab}`, backdrop: exerciseImageUrl(name),
    titleIcon: exerciseIconHtml(name, group, 32),
    actions: [favoriteBtn(name), iconBtn('delete', deleteDialog, { label: tr('Löschen', 'Delete') })],
    top: h('div', { class: 'tab-row exercise-tabs' }, tabs.map((label, i) =>
      h('button', { class: ['tab', i === tab && 'selected'], 'aria-pressed': String(i === tab), onclick: () => { tabOf[name] = i; rerender(); } }, label))),
    content: h('div', { class: 'stack pad exercise-content' }, content),
  });
}

// ---------- Reiter „Fortschritt“ (wie ExerciseProgress in ExerciseDetail.kt) ----------

const BUCKETS = { DAY: ['Tage', 'Days'], WEEK: ['Wochen', 'Weeks'], MONTH: ['Monate', 'Months'] };
const METRICS = { MAX: ['Max. Gewicht', 'Max weight'], ORM: ['Geschätztes 1RM', 'Estimated 1RM'], VOLUME: ['Volumen', 'Volume'] };

function exerciseProgress(allSets, cardio, timed) {
  const history = allSets.filter(isTop); // Aufwärm- und Drop-Sätze zählen nicht für den Fortschritt
  if (!history.length) return statusNotice(tr('Noch keine Sätze eingetragen.', 'No sets logged yet.'), 'dumbbell');
  const strength = !cardio && !timed;
  const unit = cardio ? 'min' : timed ? 's' : wUnit();
  const value = l => cardio ? l.reduce((a, s) => a + s.reps, 0)
    : timed ? Math.max(...l.map(s => s.reps))
      : progMetric === 'ORM' ? toUnit(Math.round(Math.max(...l.map(s => oneRepMax(s.weight, s.reps))) * 2) / 2)
        : progMetric === 'VOLUME' ? toUnit(l.reduce((a, s) => a + s.weight * s.reps, 0))
          : toUnit(Math.max(...l.map(s => s.weight)));
  const groupBy = (sets, key) => {
    const m = new Map();
    for (const s of sets) { const k = key(s.time); if (!m.has(k)) m.set(k, []); m.get(k).push(s); }
    return [...m.values()];
  };
  const chrono = history.slice().sort((a, b) => a.time - b.time);
  const key = progBucket === 'DAY' ? dayKey : progBucket === 'WEEK' ? t => dayKey(startOfWeek(t)) : monthIndex;
  const groups = groupBy(chrono, key);
  const values = groups.map(value);
  const axisLabel = t => progBucket === 'MONTH'
    ? new Date(t).toLocaleDateString(appLocale(), { month: 'short', year: 'numeric' })
    : fmtShortDate(progBucket === 'WEEK' ? startOfWeek(t) : t);
  const perDay = groupBy(chrono, dayKey).map(value);
  const record = Math.max(...perDay);
  const gain = record - perDay[0];

  const title = (cardio ? tr('Minuten', 'Minutes') : timed ? tr('Längste Zeit', 'Longest hold') : tr(...METRICS[progMetric])) + ' ' +
    ({ DAY: tr('pro Trainingstag', 'per training day'), WEEK: tr('pro Woche', 'per week'), MONTH: tr('pro Monat', 'per month') })[progBucket];
  const best = strength ? history.reduce((a, b) => (b.weight > a.weight ? b : a)) : null;

  return [
    h('div', { class: 'card pad-m progress-head glass' },
      // antippen = Erklärung (Roadmap 84)
      explainable(h('div', null, h('small', { class: 'muted' }, tr('Rekord', 'Record')), h('b', null, `🏆 ${fmtW(record)} ${unit}`)),
        explain.progressRecord(cardio, timed, progMetric)),
      explainable(h('div', { class: 'right' }, h('small', { class: 'muted' }, tr('seit dem ersten Training', 'since first session')),
        h('b', { style: gain > 0 ? `color:${completionColor(1)}` : null }, `${gain > 0 ? '+' : ''}${fmtW(gain)} ${unit}${gain > 0 ? ' ↑' : ''}`)), explain.gain()),
      strength ? explainable(muted(tr('Bester Satz: ', 'Best set: ') + fmtSet(best, false) + ' · ' + tr('geschätztes 1RM ', 'estimated 1RM ') +
        `${fmtKg(Math.round(Math.max(...history.map(s => oneRepMax(s.weight, s.reps))) * 2) / 2)}`, 'small best-set'), explain.oneRm()) : null),
    strength ? [
      h('div', { class: 'chips wrap' }, Object.entries(METRICS).map(([k, l]) => chip(tr(...l), progMetric === k, () => { progMetric = k; rerender(); }))),
    ] : null,
    h('div', { class: 'segments exercise-buckets' }, Object.entries(BUCKETS).map(([k, l]) => chip(tr(...l), progBucket === k, () => { progBucket = k; rerender(); }))),
    glassify(progressChart(values, title, unit, i => {
      const t = groups[i][0].time;
      if (progBucket === 'MONTH') return new Date(t).toLocaleDateString(appLocale(), { month: 'long', year: 'numeric' });
      if (progBucket === 'WEEK') return fmtShortDate(startOfWeek(t)) + ' – ' + fmtDate(addDays(startOfWeek(t), 6));
      return fmtDate(t);
    })),
    values.length > 1 ? h('div', { class: 'chart-dates muted' }, h('span', null, axisLabel(groups[0][0].time)),
      h('span', null, axisLabel(groups.at(-1).at(-1).time))) : null,
    // Prozente vom 1RM (effort.js)
    strength ? oneRmTable(Math.round(Math.max(...history.map(s => oneRepMax(s.weight, s.reps))) * 2) / 2) : null,
  ];
}

/** Karte (oder deren erstes Kind) leicht durchsichtig machen. */
function glassify(el) {
  (el.classList?.contains('card') ? el : el.querySelector?.('.card'))?.classList.add('glass');
  return el;
}

/**
 * Karte eines Trainingstags im Verlauf (Übungsdetails und Trainingsmodus) – wie HistoryDayCard in ExerciseDetail.kt:
 * Kopfzeile mit Sätzen/Volumen, darunter die Sätze (neuester oben, antippen = bearbeiten).
 */
export function historyDayCard(day, all, cardio, timed, repeatable = false) {
  const sumReps = l => l.reduce((a, s) => a + s.reps, 0);
  const list = all.filter(isWork); // Kopfzeile ohne Aufwärmsätze
  return h('div', { class: 'card pad-s glass' },
    h('b', null, `${day} · ` + (cardio
      ? plural(list.length, tr('Einheit', 'session'), tr('Einheiten', 'sessions')) + ` · ${sumReps(list)} ` + tr('Min gesamt', 'min total')
      : timed
        ? plural(list.length, tr('Satz', 'set'), tr('Sätze', 'sets')) + ' · ' + tr('gesamt ', 'total ') + fmtSeconds(sumReps(list))
        : plural(list.length, tr('Satz', 'set'), tr('Sätze', 'sets')) + ` · ${fmtVol(list.reduce((a, s) => a + s.weight * s.reps, 0))} ` + tr('Volumen', 'volume'))),
    all.length && store.noteFor(all[0].exercise, dayKey(all[0].time))
      ? h('p', { class: 'day-note' }, '📝 ' + store.noteFor(all[0].exercise, dayKey(all[0].time))) : null,
    // Neuester Satz oben; Nummer bleibt die Reihenfolge im Training
    setRows(all, cardio, repeatable));
}

/** „📝 Notiz für heute“ (wie NoteButton in ExerciseDetail.kt): antippen öffnet einen Dialog. */
export function noteButton(name) {
  const today = dayKey(nowMs());
  const note = store.noteFor(name, today);
  const open = () => {
    const st = { text: note ?? '' };
    openDialog(() => dialog(tr('Notiz', 'Note'),
      h('textarea', {
        id: 'note-text', class: 'note-input', rows: 3, value: st.text,
        placeholder: tr('z. B. Schulter zwickt, Sitz Stufe 4 …', 'e.g. shoulder twinge, seat level 4 …'),
        oninput: e => { st.text = e.target.value; },
      }),
      [
        note ? { label: tr('Löschen', 'Delete'), danger: true, onClick: () => { closeDialog(); store.setNote(name, today, ''); } } : null,
        { label: tr('Abbrechen', 'Cancel'), onClick: closeDialog },
        { label: tr('Speichern', 'Save'), onClick: () => { closeDialog(); store.setNote(name, today, st.text); } },
      ].filter(Boolean), closeDialog));
  };
  return h('button', { class: ['note-btn', note && 'has-note'], onclick: open },
    h('span', null, '📝'), h('span', null, note ?? tr('Notiz für heute hinzufügen', 'Add a note for today')));
}


/** Reihe −/+ unter den Eingabefeldern; Spalten passend zu Typ-Knopf, kg, Wdh. und ＋ (siehe CSS .step-row) */
function stepRow(showWeight, timed, st) {
  const btn = (label, fn) => h('button', { class: 'step-btn', onclick: () => { fn(); rerender(); } }, label);
  const repStep = timed ? 5 : 1;
  const cols = showWeight ? '1fr 1fr' : '1fr';
  const pair = (step, change) => h('div', { class: 'step-pair' }, btn('−' + step, () => change(-1)), btn('+' + step, () => change(1)));
  return h('div', { class: 'step-row', style: `grid-template-columns:${cols}` },
    showWeight ? pair(isLb() ? '5' : tr('2,5', '2.5'), d => { st.weight = fmtW(Math.max(0, (parseNum(st.weight) ?? 0) + d * (isLb() ? 5 : 2.5))); }) : null,
    pair(String(repStep), d => { st.reps = String(Math.max(1, (parseIntStrict(st.reps) ?? 0) + d * repStep)); }));
}
