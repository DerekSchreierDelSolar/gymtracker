// Workouts, Übungsauswahl, Katalog – entspricht WorkoutScreens.kt und CatalogScreen.kt.

import { wikiButton, wikiFor, wikiContent, compoundMix } from '../wiki.js';
import { FREE_WORKOUT_ID, lastFreeSession } from '../free.js';
import { musclePicker, musclesOf, muscleSideCard, levelsOf, heatCard, workoutRegionScore } from '../bodymap.js';
import { store, TEMPLATES, MAX_DEFAULT_WEIGHT, MAX_REST_SECONDS, REST_STEP } from '../store.js';
import { CATALOG } from '../data.js';
import { switchMark } from '../pause.js';
import { fmtVol, fmtKg, fmtWU, wUnit, parseW, hasWeightField, roundPlate, nowMs,
  tr, exName, sortByName, favoritesFirst, fmtDate, fmtDateTime, fmtDuration, fmtW, fmtVolume, fmtKcal, plural, isCardio, isTimed, equipmentOf, catalogEntry,
  catalogGroup, GROUP_KEYS, EQUIPMENT_KEYS, groupLabel, equipmentLabel, groupColor, fmtSet,
} from '../core.js';
import { sessionStats, weekdayShort, daysLabel, workoutDuration, fmtWorkoutDuration, workoutDurationNote } from '../stats.js';
import { exerciseIconHtml, muscleIconHtml, exerciseImageUrl } from '../pictograms.js';
import { h, icon, iconBtn, chip, dialog, textField, groupHeader, muted, toast, showHint, hintUsed, undoToast, categoryRow } from '../ui.js';
import { nav, go, rerender, openDialog, closeDialog, goBack, update } from '../nav.js';
import { screen, fab } from '../layout.js';
import { supersetHead, supersetGroups, groupedWorkout, keepLinks } from '../supersets.js';
import { repSchemeFor, schemeLabel, defaultScheme, MIN_SCHEME_REPS, MAX_SCHEME_REPS,
  supportsLoad, loadFor, loadShort, defaultLoad, recentOneRm, MIN_LOAD_PCT, MAX_LOAD_PCT, LOAD_STEP } from '../repscheme.js';
import { favoriteBtn, favoritesHeader, nameWithStar, isFav } from '../favorites.js';
import { groupVariants, variantGroupRow, openVariantSheet } from '../variants.js';

let pickFavsOpen = false; // Favoriten-Abschnitt beim Workout-Bearbeiten aufgeklappt

import { machineHint, studioAllows, studioChip } from '../machines.js';
import { filterActions, filterBar, matches, noFilterResults, filterActive } from '../filter.js';

const sortedGroups = names => [...new Set(names.map(n => store.groupOf(n)))].sort((a, b) => GROUP_KEYS.indexOf(a) - GROUP_KEYS.indexOf(b));

// ---------- Tab „Workouts“ ----------

/** Fester Eintrag „Freies Training“ oben in der Workout-Liste (wie FreeTrainingCard in WorkoutScreens.kt). */
function freeTrainingCard(onStartWorkout) {
  const lastSession = lastFreeSession();
  const last = lastSession?.start;
  const lastNames = lastSession ? [...new Set(lastSession.exercises)] : [];
  return h('div', { class: 'card workout-card free-card', role: 'button', tabindex: 0, onclick: () => go({ free: true }) },
    h('span', { class: 'free-icon' }, icon('dumbbell', 26)),
    h('div', { class: 'grow' },
      h('h2', null, tr('Freies Training', 'Free workout')),
      h('small', null, tr('Einzelne Übungen ohne festen Plan', 'Single exercises without a fixed plan')),
      h('small', { class: 'free-meta' }, plural(store.exercises.length, tr('Übung', 'exercise'), tr('Übungen', 'exercises')) +
        (last ? tr(' · zuletzt ', ' · last ') + fmtDate(last) : '')),
      // Vorschau: was letztes Mal dran war
      lastNames.length ? h('small', { class: 'free-meta' }, tr('Zuletzt: ', 'Last: ') + lastNames.slice(0, 4).map(exName).join(', ') + (lastNames.length > 4 ? ' …' : '')) : null),
    // ▶ startet das freie Training (leer, Übungen kommen im Training dazu)
    onStartWorkout ? h('button', {
      class: 'play-btn', 'aria-label': tr('Training starten', 'Start workout'),
      onclick: e => { e.stopPropagation(); onStartWorkout(FREE_WORKOUT_ID); },
    }, icon('play', 24)) : icon('chevron'));
}

export function workoutList(onStartWorkout) {
  if (!store.workouts.length) {
    return h('div', { class: 'pad stack' },
      freeTrainingCard(onStartWorkout),
      h('p', null, tr('Noch keine Workouts. Ein Workout fasst mehrere Übungen zusammen, z. B. „Push-Tag“ oder „Beine“.',
        'No workouts yet. A workout groups several exercises, e.g. "Push day" or "Legs".')),
      h('div', null, h('button', { class: 'btn', onclick: newWorkoutDialog }, tr('Workout anlegen', 'Create workout'))));
  }
  return h('div', { class: 'stack pad list-bottom' }, freeTrainingCard(onStartWorkout), store.workouts.map(w => {
    const last = store.sessionsFor(w.id)[0];
    // div statt button, weil ▶ darin ein eigener Knopf ist (Knöpfe dürfen nicht verschachtelt sein)
    return h('div', { class: 'card workout-card', role: 'button', tabindex: 0, onclick: () => go({ workoutId: w.id }) },
      h('div', { class: 'grow' },
        h('h2', null, w.name),
        // Trainingstage laut Plan, z. B. „📅 Mo · Do“
        w.days?.length ? h('small', { class: 'accent plan-days' }, '📅 ' + daysLabel(w.days)) : null,
        h('small', { class: 'muted' }, plural(w.exercises.length, tr('Übung', 'exercise'), tr('Übungen', 'exercises')) +
          ((d => (d ? ' · ' + fmtWorkoutDuration(d) : ''))(workoutDuration(store, w))) +
          (last ? tr(' · zuletzt ', ' · last ') + fmtDate(last.start) : '')),
        w.exercises.length ? h('div', { class: 'icon-row', html: sortedGroups(w.exercises).map(g => muscleIconHtml(g, 28)).join('') }) : null),
      // ▶ startet das Training direkt (wie WorkoutList in WorkoutScreens.kt)
      w.exercises.length && onStartWorkout ? h('button', {
        class: 'play-btn tonal', 'aria-label': tr('Training starten', 'Start workout'),
        onclick: e => { e.stopPropagation(); onStartWorkout(w.id); },
      }, icon('play', 24)) : icon('chevron'));
  }));
}

export function newWorkoutDialog() {
  const st = { name: '' };
  openDialog(() => dialog(tr('Neues Workout', 'New workout'), [
    textField({ id: 'new-workout', // nur neu zeichnen, wenn „Anlegen“ aktiv/inaktiv wird (nicht bei jedem Buchstaben)
      label: tr('Name, z. B. Push-Tag', 'Name, e.g. Push day'), value: st.name, oninput: v => { const was = !st.name.trim(); st.name = v; if (was !== !v.trim()) rerender(); } }),
    h('b', { class: 'small-title' }, tr('… oder Vorlage übernehmen:', '… or start from a template:')),
    h('div', { class: 'chips wrap' }, TEMPLATES.map(t => h('button', {
      class: 'chip filled',
      onclick: () => { closeDialog(); go({ workoutId: store.addWorkoutFromTemplate(t).id }); },
    }, tr(t.de, t.en)))),
  ], [
    { label: tr('Abbrechen', 'Cancel'), onClick: closeDialog },
    {
      label: tr('Anlegen', 'Create'), disabled: !st.name.trim(),
      onClick: () => { const w = store.addWorkout(st.name); closeDialog(); if (w) go({ workoutId: w.id, pick: true }); },
    },
  ], closeDialog));
}

/** Trainingstage Mo–So als Chips (wie WorkoutDaysRow in Plan.kt) */
function daysRow(w) {
  return h('div', { class: 'plan-row' },
    h('b', { class: 'small-title' }, tr('Trainingstage', 'Training days')),
    muted(tr('Geplante Tage erscheinen auf der Startseite als „Heute dran“.', 'Planned days show up on the home screen as "Today".'), 'small'),
    h('div', { class: 'segments' }, [1, 2, 3, 4, 5, 6, 7].map(d =>
      chip(weekdayShort(d), (w.days ?? []).includes(d), () => store.toggleDay(w.id, d)))));
}

// ---------- Ein Workout ----------

// Auswahlmodus „Supersatz bilden“: { id: Workout, sel: Set der angehakten Übungen } oder null
let linking = null;

// Sortiermodus (wie sorting/draft in WorkoutScreens.kt): { id: Workout, exercises, links } = Entwurf oder null.
// Zeile lange gedrückt halten (SORT_PRESS_MS) → Sortiermodus, dann sofort ziehbar; erst „Speichern“ übernimmt den Entwurf.
let sorting = null;
const SORT_PRESS_MS = 700;

// Gewählter Reiter je Workout (0 = Übungen, 1 = Überblick), übersteht das Neuzeichnen (wie workoutTab in GymApp)
const workoutTabOf = {};

/** Reiter „Überblick“: Trainingstage, beanspruchte Muskeln (Heatmap), letzte Trainingseinheiten (wie WorkoutOverview) */
function workoutOverview(w, history) {
  return h('div', { class: 'pad stack list-bottom' },
    h('div', { class: 'card pad-m' }, daysRow(w)),
    // Geschätzte Dauer (Roadmap 32)
    (d => (d ? h('div', { class: 'card pad-m row duration-card' }, h('span', { class: 'duration-icon' }, '⏱'),
      h('div', { class: 'grow' }, h('b', null, tr('Dauer', 'Duration') + ' ' + fmtWorkoutDuration(d)), h('small', { class: 'muted block' }, workoutDurationNote(d)))) : null))(workoutDuration(store, w)),
    // Heatmap: welche Muskeln die Übungen dieses Workouts beanspruchen (gewichtet nach Ziel-Sätzen)
    w.exercises.length ? heatCard({
      title: tr('Beanspruchte Muskeln', 'Muscles worked'),
      score: workoutRegionScore(w),
      showSets: false,
      empty: tr('Für diese Übungen sind keine Muskeln hinterlegt.', 'No muscles known for these exercises.'),
      header: muted(tr('Aus den Übungen dieses Workouts, gewichtet nach Ziel-Sätzen (Hilfsmuskel zählt ½).',
        "From this workout's exercises, weighted by target sets (secondary counts ½)."), 'small'),
    }) : null,
    compoundMixCard(w),
    h('h2', { class: 'section' }, tr('Letzte Trainingseinheiten', 'Recent sessions')),
    history.length
      ? h('div', { class: 'stack' }, history.map(t => {
        const s = sessionStats(store, t);
        return h('button', { class: 'card row-card', onclick: () => go({ summaryId: t.id }) },
          h('div', { class: 'grow' },
            h('b', null, fmtDateTime(t.start)),
            h('small', { class: 'muted' }, `${s.percent}\u00A0% · ${fmtDuration(t.end - t.start)} · ` +
              plural(s.sets, tr('Satz', 'set'), tr('Sätze', 'sets')) +
              (s.volume > 0 ? ` · ${fmtVol(s.volume)}` : '') + (s.kcal != null ? ` · 🔥 ${fmtKcal(s.kcal)}\u00A0kcal` : ''))),
          s.records > 0 ? h('span', null, `🏆 ${s.records}`) : null,
          icon('chevron'));
      }))
      : muted(tr('Mit diesem Workout wurde noch nicht trainiert.', 'No sessions with this workout yet.')));
}

/** running = ein (minimiertes) Training mit diesem Workout läuft → „Training fortsetzen“ */
export function workoutScreen(w, onStart, running = false) {
  const history = store.sessionsFor(w.id);
  const deleteDialog = () => openDialog(() => dialog(tr('Workout löschen?', 'Delete workout?'),
    h('p', null, tr(`„${w.name}“ wird gelöscht. Die Übungen und ihre Sätze bleiben erhalten.`,
      `"${w.name}" will be deleted. The exercises and their sets are kept.`)),
    [
      { label: tr('Abbrechen', 'Cancel'), onClick: closeDialog },
      { label: tr('Löschen', 'Delete'), danger: true, onClick: () => { closeDialog(); store.deleteWorkout(w.id); goBack(); } },
    ], closeDialog));

  const tab = workoutTabOf[w.id] ?? 0;
  const sel = linking?.id === w.id && tab === 0 ? linking.sel : null; // Auswahlmodus aktiv?
  if (sorting && (sorting.id !== w.id || tab !== 0)) sorting = null; // anderes Workout / Reiter gewechselt → abbrechen
  const draft = sorting; // Sortiermodus aktiv?
  const stopSorting = save => {
    if (save && draft) {
      hintUsed('drag');
      sorting = null;
      store.linkSuperset(w.id, { exercises: [...draft.exercises], links: [...draft.links] }); // speichert + zeichnet neu
    } else { sorting = null; rerender(); }
  };
  let content, bottom = null;
  if (tab === 1) {
    content = workoutOverview(w, history);
  } else if (!w.exercises.length) {
    content = h('div', { class: 'pad stack' },
      h('p', null, tr('Dieses Workout hat noch keine Übungen.', 'This workout has no exercises yet.')),
      h('div', null, h('button', { class: 'btn', onclick: () => go({ pick: true }) }, tr('Übungen auswählen', 'Choose exercises'))));
  } else {
    const shown = draft ? { ...w, exercises: draft.exercises, links: draft.links } : w;
    const groups = supersetGroups(shown);
    const list = h('div', { class: ['ex-list', draft && 'sorting'] }, shown.exercises.map(name => exerciseRow(w, name, groups, sel, !!draft)));
    if (draft) enableDrag(list, draft);
    else if (!sel) enableLongPress(list, () => {
      sorting = { id: w.id, exercises: [...w.exercises], links: [...(w.links ?? [])] };
      navigator.vibrate?.(20);
      rerender();
    });
    if (draft) bottom = h('div', { class: 'pick-bar link-bar' },
      h('p', { class: 'link-hint sort-hint' }, tr('Ziehe die Übungen an die gewünschte Stelle.', 'Drag the exercises to where you want them.')),
      h('div', { class: 'link-buttons' },
        h('button', { class: 'btn outline', onclick: () => stopSorting(false) }, tr('Abbrechen', 'Cancel')),
        h('button', { class: 'btn', onclick: () => stopSorting(true) }, tr('Speichern', 'Save'))));
    if (sel) bottom = h('div', { class: 'pick-bar link-bar' },
      h('p', { class: 'link-hint' }, tr('Tippe die Übungen an, die du abwechselnd machen willst (mind. 2). Sie rücken in der Liste zusammen.',
        'Tap the exercises you want to alternate (at least 2). They will be moved next to each other.')),
      h('div', { class: 'link-buttons' },
        h('button', { class: 'btn outline', onclick: () => { linking = null; rerender(); } }, tr('Abbrechen', 'Cancel')),
        h('button', {
          class: 'btn', disabled: sel.size < 2,
          onclick: () => { linking = null; store.linkSuperset(w.id, groupedWorkout(w, sel)); },
        }, tr('Verbinden', 'Link') + (sel.size ? ` (${sel.size})` : ''))));
    content = h('div', { class: 'pad list-bottom' },
      // Bedienhinweis nur, bis einmal umsortiert wurde (Hints)
      !sel && !draft && showHint('drag') ? muted(tr('Tipp: Eine Übung lange gedrückt halten, um die Reihenfolge zu ändern.',
        'Tip: press and hold an exercise to change the order.'), 'small') : null,
      list,
      // Beschrifteter Knopf statt nur Stift oben (wie WorkoutScreen.kt)
      sel || draft ? null : h('button', { class: 'btn outline wide add-exercises', onclick: () => go({ pick: true }) }, icon('add'), tr('Übungen hinzufügen / bearbeiten', 'Add / edit exercises')),
      // Supersatz bilden → Auswahlmodus (wie in WorkoutScreens.kt)
      !sel && !draft && w.exercises.length >= 2
        ? h('button', { class: 'btn outline wide add-exercises superset-btn', onclick: () => { linking = { id: w.id, sel: new Set() }; rerender(); } },
          tr('🔗 Supersatz bilden', '🔗 Create superset'))
        : null);
  }

  return screen({
    title: w.name, back: true, key: `workout-${w.id}-${tab}`,
    // Zurück beendet zuerst den Auswahl- bzw. Sortiermodus (ohne zu speichern)
    onBack: () => { if (sel) { linking = null; rerender(); } else if (draft) stopSorting(false); else goBack(); },
    bottom,
    top: h('div', { class: 'tab-row' }, [tr('Übungen', 'Exercises'), tr('Überblick', 'Overview')].map((label, i) =>
      h('button', { class: ['tab', i === tab && 'selected'], onclick: () => { workoutTabOf[w.id] = i; rerender(); } }, label))),
    actions: [
      iconBtn('copy', () => { const c = store.duplicateWorkout(w.id); if (c) { update({ workoutId: c.id }); toast(tr('Kopie angelegt', 'Copy created')); } }, { label: tr('Kopieren', 'Duplicate') }),
      iconBtn('delete', deleteDialog, { label: tr('Löschen', 'Delete') }),
    ],
    content,
    fab: w.exercises.length && !sel && !draft ? fab(running ? tr('Training fortsetzen', 'Resume workout') : tr('Training starten', 'Start workout'), 'play', onStart) : null,
  });
}

/** Eine Übung im Workout als Listenzeile: Bild, Name, letzter Satz, Ziel-Pille (antippbar), im Sortiermodus Griff (wie WorkoutExerciseRow in WorkoutScreens.kt) */
function exerciseRow(w, name, groups, sel, sortMode = false) {
  const g = store.groupOf(name), last = store.setsFor(name)[0], target = store.targetFor(w, name);
  const sub = last ? tr('Zuletzt ', 'Last ') + fmtSet(last, isCardio(g)) : '–';
  const group = groups.find(gr => gr.includes(name));
  return h('button', {
    class: ['ex-row', group && !sel && 'superset', sel?.has(name) && 'selected'], 'data-name': name, style: `--tint:${groupColor(g)}`,
    onclick: e => {
      if (sel) { sel.has(name) ? sel.delete(name) : sel.add(name); rerender(); return; } // Auswahlmodus: an-/abhaken
      if (sortMode || e.currentTarget.dataset.justDragged) return; // Sortiermodus / nach dem Ziehen nicht öffnen
      if (e.target.closest('.target-pill')) { targetDialog(w, name); return; }
      if (e.target.closest('.superset-unlink')) { // Supersatz auflösen, mit Rückgängig
        const old = [...(w.links ?? [])];
        store.setLinks(w.id, old.filter(x => !group.includes(x)));
        undoToast(tr('Supersatz aufgelöst', 'Superset unlinked'), () => store.setLinks(w.id, old));
        return;
      }
      go({ exercise: name });
    },
  },
  // Kopf „🔗 Supersatz · Auflösen“ oben in der ersten Zeile der Gruppe (nicht als eigenes Element, sonst stört es das Ziehen)
  group && group[0] === name && !sel && !sortMode ? supersetHead(group.length) : null,
  h('span', { html: exerciseIconHtml(name, g, 72) }),
  h('div', { class: 'grow' }, h('b', null, exName(name)), h('small', null, sub),
    // Ziel-Sätze immer sichtbar („Ziel: –“ = optional) und direkt antippbar (span, da die Zeile selbst ein button ist)
    h('span', { class: 'target-pill', role: 'button' }, tr('Ziel: ', 'Goal: ') +
      ((s => (s ? schemeLabel(s, target) : target === 0 ? '–' : targetLabel(target, g)))(repSchemeFor(store, w, name))) +
      // Standardgewicht
      (w.defaultWeights?.[name] != null && hasWeightField(name, g) ? ' · ' + fmtKg(w.defaultWeights[name]) : '') +
      // % vom 1RM (Roadmap 76)
      ((l => (l ? ' · ' + loadShort(l) : ''))(loadFor(store, w, name))) +
      // eigene Pause (Roadmap 28) nur, wenn sie vom Standard abweicht
      (w.rests?.[name] != null ? ' · ⏱ ' + restLabel(w.rests[name]) : '') + ' ✎')),
  sel ? h('span', { class: ['select-box', sel.has(name) && 'on'] }, sel.has(name) ? '✓' : '')
    : sortMode ? h('span', { class: 'drag-handle', 'aria-label': tr('Ziehen', 'Drag') }, icon('drag')) : null);
}

/** Ziel-Sätze einer Übung direkt aus der Workout-Liste ändern (wie der Ziel-Dialog in WorkoutExerciseRow) */
function targetDialog(w, name) {
  openDialog(() => {
    const g = store.groupOf(name), target = store.targetFor(w, name);
    return dialog(exName(name), h('div', { class: 'stack' }, targetStepper(w, name, target, g), defaultWeightField(w, name), repSchemeEditor(w, name), restStepper(w, name)), [{ label: 'OK', onClick: closeDialog }], closeDialog);
  });
}

// Getippter Text des Standardgewichts (sonst ginge beim Neuzeichnen z. B. das Komma von „62,“ verloren)
let weightDraft = { key: null, text: '' };
/** Text → kg; null = leer oder ungültig (wie parseDefaultWeight in DefaultWeight.kt) */
const parseDefaultWeight = text => (v => (v != null && v >= 0 && v <= MAX_DEFAULT_WEIGHT ? v : null))(parseW(text.trim()));
const weightKey = (w, name) => w.id + '|' + name;
const draftText = (w, name) => (weightDraft.key === weightKey(w, name) ? weightDraft.text : '');

/**
 * Feld „Standardgewicht (kg, optional)“ (wie DefaultWeight.kt): steht im Training im Gewichtsfeld, „Wie letztes Mal“ entfällt.
 * Übung schon im Workout → speichert bei jeder Änderung; sonst übernimmt „Zum Workout hinzufügen“ den Text.
 */
function defaultWeightField(w, name) {
  if (!hasWeightField(name, store.groupOf(name))) return null;
  const added = w.exercises.includes(name), stored = w.defaultWeights?.[name] ?? null;
  const draft = weightDraft.key === weightKey(w, name) && (!added || parseDefaultWeight(weightDraft.text) === stored);
  const text = draft ? weightDraft.text : added && stored != null ? fmtWU(stored) : '';
  const bad = t => t.trim() !== '' && parseDefaultWeight(t) == null;
  const unit = wUnit();
  let wasBad = bad(text);
  return h('div', { class: 'default-weight' },
    textField({
      id: 'default-weight', label: tr(`Standardgewicht (${unit}, optional)`, `Default weight (${unit}, optional)`), value: text, inputmode: 'decimal',
      error: wasBad ? tr('Bitte eine gültige Zahl eintragen.', 'Please enter a valid number.') : null,
      oninput: v => {
        weightDraft = { key: weightKey(w, name), text: v };
        if (added) store.setDefaultWeight(w.id, name, parseDefaultWeight(v));
        if (bad(v) !== wasBad) { wasBad = !wasBad; rerender(); }
      },
    }),
    muted(tr('Steht im Training schon im Gewichtsfeld.', 'Pre-filled in the weight field during workouts.'), 'small'));
}

/** Kleines −/+ mit Zahl in der Mitte (Wdh.-Schema) */
function miniStepper(label, value, onChange, min = MIN_SCHEME_REPS, max = MAX_SCHEME_REPS, step = 1, suffix = '') {
  return h('div', { class: 'scheme-row' }, h('span', { class: 'grow' }, label),
    h('span', { class: 'stepper' },
      h('button', { class: 'step tonal', onclick: () => onChange(Math.max(min, value - step)), disabled: value <= min }, '−'),
      h('span', { class: ['step-value', suffix && 'wide'] }, String(value) + suffix),
      h('button', { class: 'step tonal', onclick: () => onChange(Math.min(max, value + step)), disabled: value >= max }, '+')));
}

/** „Gewicht: % vom 1RM“ (Roadmap 76, wie LoadEditor in RepScheme.kt): Schalter, Prozent (Pyramide je Satz), Umrechnung */
function loadEditor(w, name, scheme) {
  if (!supportsLoad(store, name)) return null;
  const load = loadFor(store, w, name);
  const set = v => store.setLoad(w.id, name, v);
  const head = h('button', { class: 'scheme-row load-switch', onclick: () => set(load ? null : defaultLoad(scheme)) },
    h('b', { class: 'grow' }, tr('Gewicht: % vom 1RM', 'Weight: % of 1RM')), switchMark(!!load));
  if (!load) return head;
  const rows = scheme?.kind === 'PYRAMID'
    ? (per => per.map((v, i) => miniStepper(tr(`Satz ${i + 1}`, `Set ${i + 1}`), v, n => set(per.map((x, j) => (j === i ? n : x))), MIN_LOAD_PCT, MAX_LOAD_PCT, LOAD_STEP, ' %')))(scheme.values.map((_, i) => load[i] ?? load[load.length - 1]))
    : [miniStepper(tr('Prozent', 'Percent'), load[0], n => set([n]), MIN_LOAD_PCT, MAX_LOAD_PCT, LOAD_STEP, ' %')];
  const orm = recentOneRm(store, name, nowMs());
  const p = load[0];
  const info = orm == null
    ? tr('Noch kein 1RM – die Vorgabe erscheint nach dem ersten Satz mit Gewicht.', 'No 1RM yet – the target appears after your first set with weight.')
    : ((o, kg) => tr(`1RM (beste Sätze der letzten 90 Tage) ≈ ${o} → ${p} % ≈ ${kg}`, `1RM (best sets of the last 90 days) ≈ ${o} → ${p} % ≈ ${kg}`))(fmtKg(orm), fmtKg(roundPlate(orm * p / 100)));
  return [head, ...rows, muted(info, 'small')];
}

/**
 * „Wdh.-Schema“ (Roadmap 29, wie RepSchemeEditor in RepScheme.kt): Chips Keins / Fest / Bereich / Pyramide, darunter die Zahlen.
 * Nichts bei Cardio/Zeitübungen.
 */
function repSchemeEditor(w, name) {
  if (isCardio(store.groupOf(name)) || isTimed(name)) return null;
  const s = repSchemeFor(store, w, name), target = store.targetFor(w, name);
  const set = x => store.setRepScheme(w.id, name, x);
  const kindChip = (kind, label) => chip(label, s?.kind === kind, () => { if (s?.kind !== kind) set(defaultScheme(kind, target)); });
  const note = t => muted(t, 'small');
  const v = s?.values ?? [];
  return h('div', { class: 'scheme-editor' },
    h('b', null, tr('Wdh.-Schema', 'Rep scheme')),
    h('div', { class: 'segments' },
      chip(tr('Keins', 'None'), s == null, () => set(null)),
      kindChip('FIXED', tr('Fest', 'Fixed')), kindChip('RANGE', tr('Bereich', 'Range')), kindChip('PYRAMID', tr('Pyramide', 'Pyramid'))),
    s == null ? note(tr('Ohne Schema schätzt die App das Wdh.-Ziel aus deinem letzten Training.', 'Without a scheme the app estimates the rep goal from your last workout.'))
      : s.kind === 'FIXED' ? miniStepper(tr('Wdh. pro Satz', 'Reps per set'), v[0], n => set({ ...s, values: [n] }))
        : s.kind === 'RANGE' ? [
          miniStepper(tr('von', 'from'), v[0], n => set({ ...s, values: [n, v[1]] }), MIN_SCHEME_REPS, v[1] - 1),
          miniStepper(tr('bis', 'to'), v[1], n => set({ ...s, values: [v[0], n] }), v[0] + 1),
          note(tr('Schaffst du in allen Sätzen die Obergrenze, schlägt 💡 mehr Gewicht vor.', 'Once you hit the upper limit in all sets, 💡 suggests more weight.'))]
          : [
            ...v.map((x, i) => miniStepper(tr(`Satz ${i + 1}`, `Set ${i + 1}`), x, n => set({ ...s, values: v.map((y, j) => (j === i ? n : y)) }))),
            note(tr('Die Pyramide legt die Ziel-Sätze fest (oben ändern = Sätze dazu oder weg).', 'The pyramid sets the target sets (change them above to add or remove sets).'))],
    loadEditor(w, name, s));
}

/** „1:30“ bzw. „Keine“ (0 = keine Pause, Roadmap 81) */
export const restLabel = sec => (sec > 0 ? fmtDuration(sec * 1000) : tr('Keine', 'None'));

/** Pause pro Übung (Roadmap 28, wie RestStepper in WorkoutScreens.kt): −/+ in 15-s-Schritten, „↺ Standard“ */
function restStepper(w, name) {
  const own = w.rests?.[name], sec = own ?? store.restSeconds;
  return h('div', { class: 'pick-bar-row' },
    h('div', { class: 'grow' }, h('b', null, tr('Pause', 'Rest')),
      own == null ? muted(tr('Standard', 'Default'), 'small')
        : h('button', { class: 'btn text small rest-default', onclick: () => store.setExerciseRest(w.id, name, null) },
          tr('↺ Standard', '↺ Default') + ' (' + restLabel(store.restSeconds) + ')')),
    h('span', { class: 'stepper' },
      h('button', { class: 'step tonal', onclick: () => store.setExerciseRest(w.id, name, sec - REST_STEP), disabled: sec <= 0 }, '−'),
      h('span', { class: 'step-value wide' }, restLabel(sec)),
      h('button', { class: 'step tonal', onclick: () => store.setExerciseRest(w.id, name, sec + REST_STEP), disabled: sec >= MAX_REST_SECONDS }, '+')));
}

/** „Ziel-Sätze  − 3 Sätze +“ (wie TargetStepper in WorkoutScreens.kt) */
function targetStepper(w, name, target, g) {
  return h('div', { class: 'pick-bar-row' },
    h('div', { class: 'grow' }, h('b', null, tr('Ziel-Sätze', 'Target sets')), muted('0 = optional', 'small')),
    h('span', { class: 'stepper' },
      h('button', { class: 'step tonal', onclick: () => store.setTarget(w.id, name, target - 1), disabled: target <= 0 }, '−'),
      h('span', { class: 'step-value wide' }, targetLabel(target, g)),
      h('button', { class: 'step tonal', onclick: () => store.setTarget(w.id, name, target + 1), disabled: target >= 20 }, '+')));
}

/** Außerhalb des Sortiermodus: Zeile SORT_PRESS_MS gedrückt halten (ohne Bewegung) → onLongPress (Sortiermodus starten). */
function enableLongPress(list, onLongPress) {
  for (const row of list.querySelectorAll('.ex-row')) {
    let timer = null, sx = 0, sy = 0;
    const stop = () => { clearTimeout(timer); timer = null; };
    row.addEventListener('pointerdown', e => {
      if (e.target.closest('.target-pill, .superset-unlink')) return;
      sx = e.clientX; sy = e.clientY;
      stop();
      timer = setTimeout(() => { timer = null; onLongPress(); }, SORT_PRESS_MS);
    });
    row.addEventListener('pointermove', e => { if (timer && Math.hypot(e.clientX - sx, e.clientY - sy) > 8) stop(); });
    row.addEventListener('pointerup', stop);
    row.addEventListener('pointercancel', stop);
    row.addEventListener('contextmenu', e => e.preventDefault());
  }
}

/**
 * Drag & Drop im Sortiermodus: Zeile sofort ziehbar (nach 8 px senkrecht). Die Zeile folgt dem Finger
 * senkrecht; überdeckt sie den Nachbarn zur Hälfte, tauschen beide im DOM die Plätze und der Nachbar gleitet
 * animiert an seinen neuen Platz (FLIP). Am Rand scrollt die Liste automatisch mit.
 * Beim Loslassen landet die neue Reihenfolge im Entwurf (draft), gespeichert wird erst mit „Speichern“.
 */
function enableDrag(list, draft) {
  const rows = () => [...list.querySelectorAll('.ex-row')];
  /** Nachbarzeile weich verschieben: alte Position merken, im DOM umhängen, Sprung per transform zurück und auf 0 animieren */
  const slide = (el, move) => {
    const before = el.offsetTop;
    move();
    el.style.transition = 'none';
    el.style.transform = `translateY(${before - el.offsetTop}px)`;
    void el.offsetHeight; // Layout erzwingen, damit der Startwert gilt
    el.style.transition = 'transform .18s ease-out';
    el.style.transform = '';
  };
  const scroller = () => list.closest('.content') ?? document.scrollingElement;
  for (const row of rows()) {
    let timer = null, dragging = false, sx = 0, sy = 0, lastY = 0, base = 0, scroll0 = 0, pointerId = null;
    /** Zeile an den Finger setzen (inkl. bisher automatisch gescrollter Strecke) und ggf. mit Nachbarn tauschen */
    const update = () => {
      const top = base + lastY + (scroller().scrollTop - scroll0); // gewünschte Oberkante im Listen-Koordinatensystem
      for (let i = 0; i < 20; i++) { // beim schnellen Auto-Scroll ggf. mehrere Plätze auf einmal
        const next = row.nextElementSibling, prev = row.previousElementSibling;
        if (next && top + row.offsetHeight > next.offsetTop + next.offsetHeight / 2) slide(next, () => row.before(next));
        else if (prev && top < prev.offsetTop + prev.offsetHeight / 2) slide(prev, () => row.after(prev));
        else break;
      }
      row.style.transition = 'none';
      row.style.transform = `translateY(${top - row.offsetTop}px)`;
    };
    /** Auto-Scroll: Finger nahe am oberen/unteren Rand → Liste weiterschieben, je näher am Rand, desto schneller */
    const autoScroll = () => {
      if (!dragging) return;
      const sc = scroller(), r = sc.getBoundingClientRect(), zone = 80;
      const bottom = r.bottom;
      let v = 0;
      if (lastY < r.top + zone) v = -Math.min(1, (r.top + zone - lastY) / zone) * 14;
      else if (lastY > bottom - zone) v = Math.min(1, (lastY - bottom + zone) / zone) * 14;
      if (v) {
        const before = sc.scrollTop;
        sc.scrollTop += v;
        if (sc.scrollTop !== before) update();
      }
      requestAnimationFrame(autoScroll);
    };
    const begin = () => {
      dragging = true;
      lastY = sy;
      base = row.offsetTop - sy; // Layout-Platz relativ zum Finger
      scroll0 = scroller().scrollTop;
      row.classList.add('dragging');
      navigator.vibrate?.(20);
      try { row.setPointerCapture(pointerId); } catch { /* egal */ }
      requestAnimationFrame(autoScroll);
    };
    const end = () => {
      clearTimeout(timer); timer = null;
      if (!dragging) return;
      dragging = false;
      row.style.transition = 'transform .15s ease-out';
      row.style.transform = '';
      row.classList.remove('dragging');
      const old = [...draft.exercises];
      draft.exercises = rows().map(r => r.dataset.name);
      draft.links = keepLinks(old, draft.exercises, draft.links); // Supersätze: nur unveränderte Paare bleiben
      row.dataset.justDragged = '1';
      setTimeout(rerender, 160); // Supersatz-Rahmen aus dem Entwurf neu zeichnen
    };
    row.addEventListener('pointerdown', e => {
      sx = e.clientX; sy = e.clientY; pointerId = e.pointerId;
      timer = 1; // wartet auf die ersten 8 px Bewegung
    });
    row.addEventListener('pointermove', e => {
      if (!dragging) {
        if (timer && Math.abs(e.clientY - sy) > 8) { timer = null; begin(); }
        else return;
      }
      lastY = e.clientY;
      update();
    });
    row.addEventListener('pointerup', end);
    row.addEventListener('pointercancel', end);
    // Im Sortiermodus scrollt der Finger auf einer Zeile nicht die Liste (zusätzlich touch-action: none in app.css)
    row.addEventListener('touchmove', e => e.preventDefault(), { passive: false });
    row.addEventListener('contextmenu', e => e.preventDefault());
  }
}

// ---------- Übungen fürs Workout auswählen ----------

/** „optional“ / „3 Sätze“ / bei Cardio „2×“ */
const targetLabel = (target, g) => target === 0 ? 'optional' : isCardio(g) ? `${target}×` : plural(target, tr('Satz', 'set'), tr('Sätze', 'sets'));

/**
 * Workout bearbeiten: schlichte Liste – oben die Übungen des Workouts, darunter alle übrigen.
 * Antippen öffnet workoutExercisePage (wie WorkoutPickerScreen in WorkoutScreens.kt).
 */
export function workoutPickerScreen(w) {
  const all = [...CATALOG.map(c => c.name), ...store.customNames.filter(n => !catalogEntry(n))]; // inkl. aus der Liste entfernter
  // Erst Kategorien, dann deren Übungen (wie WorkoutPickerScreen in WorkoutScreens.kt); mit Suche/Filter direkt alle Treffer
  const f = nav.pickFilter, group = f.groups.size === 1 ? [...f.groups][0] : null; // angetippte Kategorie = Filter-Chip (sichtbar, abwählbar)
  const overview = !filterActive(f);
  const visible = all.filter(n => matches(f, n, store.groupOf(n)) && studioAllows(n));
  const row = name => {
    const g = store.groupOf(name);
    return h('button', { class: 'pick-row', onclick: () => go({ pickDetail: name }) },
      h('span', { html: exerciseIconHtml(name, g, 72) }),
      h('span', { class: 'grow' }, h('span', null, nameWithStar(name)), machineHint(name, f.query),
        w.exercises.includes(name) ? h('small', { class: 'accent pick-target' }, '✓ ' + targetLabel(store.targetFor(w, name), g)) : null),
      h('span', { class: 'muted' }, icon('chevron')));
  };
  let content;
  if (!visible.length) content = noFilterResults('pick');
  else if (overview) {
    content = h('div', { class: 'pad' },
      w.exercises.length ? [h('h2', { class: 'section' }, tr('In diesem Workout', 'In this workout') + ` (${w.exercises.length})`), w.exercises.map(row)] : null,
      h('h2', { class: 'section' }, tr('Übung hinzufügen', 'Add exercise')),
      muted(tr('Wähle eine Kategorie – oder suche oben nach einer Übung oder einem Gerät, z. B. „Technogym Low Row“.', 'Pick a category – or search at the top for an exercise or a machine, e.g. "Technogym Low Row".'), 'small'),
      // Favoriten (★) vor den Kategorien – aufklappbar, standardmäßig zu (wie WorkoutPickerScreen)
      (() => {
        const favs = sortByName(visible.filter(n => isFav(n) && !w.exercises.includes(n)), exName); // schon im Workout → steht oben
        const toggle = () => { pickFavsOpen = !pickFavsOpen; rerender(); };
        return favs.length ? [favoritesHeader({ count: favs.length, expanded: pickFavsOpen, onToggle: toggle }),
          pickFavsOpen ? favs.map(row) : null, h('h2', { class: 'section' }, tr('Kategorien', 'Categories'))] : null;
      })(),
      h('div', { class: 'category-list' }, GROUP_KEYS.map(g => {
        const names = visible.filter(n => store.groupOf(n) === g);
        return names.length ? categoryRow(g, groupLabel(g), muscleIconHtml(g, 44), groupColor(g), names.length,
          names.filter(n => w.exercises.includes(n)).length, () => { f.groups = new Set([g]); go({ pickGroup: g }); }) : null;
      })));
  } else {
    content = h('div', { class: 'pad' },
      muted(tr('Tippe auf eine Übung für Infos, Ziel-Sätze und zum Hinzufügen.', 'Tap an exercise for info, target sets and to add it.'), 'small'),
      GROUP_KEYS.map(g => {
        const names = favoritesFirst(sortByName(visible.filter(n => store.groupOf(n) === g), exName), isFav); // alphabetisch, Favoriten zuerst
        // nach Grundübung zusammengefasst (variants.js), Auswahl der Ausführung im Blatt → Übungsseite
        return names.length ? [group == null ? groupHeader(g) : null, groupVariants(names, f.query).map(item => {
          if (!item.base) return row(item.names[0]);
          const n = item.names.filter(x => w.exercises.includes(x)).length;
          return variantGroupRow(item, n ? tr(`✓ ${n} im Workout`, `✓ ${n} in workout`) : null, () => openVariantSheet(item, {
            chosen: x => w.exercises.includes(x), onPick: x => go({ pickDetail: x }),
            detail: x => w.exercises.includes(x) ? targetLabel(store.targetFor(w, x), store.groupOf(x)) : null,
          }));
        })] : null;
      }));
  }
  return screen({
    title: group ? groupLabel(group) : tr('Übungen: ', 'Exercises: ') + w.name, back: true, key: 'pick-' + w.id + '-' + (group ?? ''),
    actions: filterActions('pick'),
    top: [filterBar('pick', sortedGroups(all), EQUIPMENT_KEYS), studioChip()],
    content,
  });
}

/**
 * Übung beim Bearbeiten eines Workouts: wie der Reiter „Info“ der Übungsdetails; unten eine feste Leiste
 * mit „Zum Workout hinzufügen“ bzw. Ziel-Sätzen + Entfernen (wie WorkoutExercisePage in WorkoutScreens.kt).
 */
export function workoutExercisePage(w, name) {
  const g = store.groupOf(name), added = w.exercises.includes(name), target = store.targetFor(w, name);
  const m = musclesOf(name);
  const bar = added
    ? h('div', { class: 'pick-bar' },
      targetStepper(w, name, target, g),
      defaultWeightField(w, name),
      repSchemeEditor(w, name),
      restStepper(w, name),
      h('button', { class: 'btn text danger pick-remove', onclick: () => store.toggleInWorkout(w.id, name) }, tr('Aus dem Workout entfernen', 'Remove from workout')))
    : h('div', { class: 'pick-bar' },
      defaultWeightField(w, name),
      h('button', {
        class: 'btn wide', disabled: draftText(w, name).trim() !== '' && parseDefaultWeight(draftText(w, name)) == null,
        // Standard-Ziel beim Hinzufügen: 3 Sätze (Cardio 1×) – lässt sich direkt danach ändern
        onclick: () => {
          const kg = hasWeightField(name, g) ? parseDefaultWeight(draftText(w, name)) : null; // optional
          store.toggleInWorkout(w.id, name);
          store.setDefaultWeight(w.id, name, kg);
          store.setTarget(w.id, name, isCardio(g) ? 1 : 3);
        },
      }, icon('add'), tr('Zum Workout hinzufügen', 'Add to workout')));
  return screen({
    title: exName(name), back: true, key: `pickex-${name}`, backdrop: exerciseImageUrl(name),
    actions: [favoriteBtn(name)],
    titleIcon: exerciseIconHtml(name, g, 32),
    content: h('div', { class: 'stack pad' },
      m ? muscleSideCard('BOTH', levelsOf(m), true) // Vorder- und Rückseite nebeneinander
        : muted(tr('Noch keine Muskeln festgelegt.', 'No muscles set yet.')),
      wikiFor(name) ? h('div', { class: 'wiki-inline' }, wikiContent(name, { header: false, muscles: false })) : null),
    bottom: h('div', { class: 'bottom-area' }, bar),
  });
}

// ---------- Katalog ----------

export function catalogScreen() {
  const f = nav.catalogFilter;
  // Erst Kategorien, dann deren Übungen (wie CatalogScreen.kt); mit Suche/Filter direkt alle Treffer
  const group = f.groups.size === 1 ? [...f.groups][0] : null; // angetippte Kategorie = Filter-Chip (sichtbar, abwählbar)
  const overview = !filterActive(f);
  const visible = CATALOG.filter(c => matches(f, c.name, c.group) && studioAllows(c.name));
  const custom = favoritesFirst(sortByName(store.customNames.filter(n => matches(f, n, store.groupOf(n)))), isFav); // Favoriten zuerst, inkl. aus der Liste entfernter → wieder hinzufügbar
  const byGroup = GROUP_KEYS.map(g => [g, favoritesFirst(sortByName(visible.filter(c => c.group === g), c => exName(c.name)), isFav, c => c.name)]).filter(([, l]) => l.length);

  let content;
  if (!visible.length && !custom.length) content = noFilterResults('catalog');
  else if (overview) {
    content = h('div', { class: 'pad' },
      muted(tr('Wähle eine Kategorie – oder suche oben nach einer Übung oder einem Gerät, z. B. „Technogym Low Row“.', 'Pick a category – or search at the top for an exercise or a machine, e.g. "Technogym Low Row".'), 'small'),
      h('div', { class: 'category-list' }, GROUP_KEYS.map(g => {
        const names = [...visible.filter(c => c.group === g).map(c => c.name), ...custom.filter(n => store.groupOf(n) === g)];
        return names.length ? categoryRow(g, groupLabel(g), muscleIconHtml(g, 44), groupColor(g), names.length,
          names.filter(n => store.hasExercise(n)).length, () => { f.groups = new Set([g]); go({ catalogGroup: g }); }) : null;
      })));
  } else {
    content = h('div', { class: 'pad' },
      muted(tr('Tippe auf eine Übung, um sie zu deiner Liste hinzuzufügen – nochmal tippen entfernt sie wieder. Fehlt etwas? Oben mit + eine eigene Übung anlegen.',
        'Tap an exercise to add it to your list – tap again to remove it. Missing one? Create your own with + at the top.'), 'small'),
      custom.length ? [
        h('h2', { class: 'section' }, tr('Eigene Übungen', 'Custom exercises')),
        custom.map(n => {
          const g = store.groupOf(n), added = store.hasExercise(n);
          return h('div', { class: 'cat-row', role: 'button', onclick: () => (added ? removeAgain(n) : store.addExercise(n)) },
            h('span', { html: exerciseIconHtml(n, g, 72) }),
            h('div', { class: 'grow' }, h('span', null, nameWithStar(n, n)),
              h('small', { class: 'muted' }, [groupLabel(g), equipmentOf(n) && equipmentLabel(equipmentOf(n)), isTimed(n) && tr('Zeit', 'Time')].filter(Boolean).join(' · '))),
            added ? h('span', { class: 'accent' }, icon('check')) : h('span', { class: 'add-mark' }, '+'));
        }),
      ] : null,
      byGroup.map(([g, list]) => [group == null ? groupHeader(g) : null, groupVariants(list.map(c => c.name), f.query).map(item => {
        if (item.base) { // Grundübung mit mehreren Ausführungen → Blatt (bleibt offen: mehrere nacheinander)
          const n = item.names.filter(x => store.hasExercise(x)).length;
          return variantGroupRow(item, n ? tr(`✓ ${n} in deiner Liste`, `✓ ${n} in your list`) : null, () => openVariantSheet(item, {
            chosen: x => store.hasExercise(x), closeOnPick: false,
            onPick: x => (store.hasExercise(x) ? removeAgain(x) : store.addExercise(x, store.groupOf(x))),
          }));
        }
        const c = list.find(e => e.name === item.names[0]);
        const added = store.hasExercise(c.name);
        return h('div', { class: 'cat-row', role: 'button', onclick: () => (added ? removeAgain(c.name) : store.addExercise(c.name, c.group)) }, // nochmal tippen = entfernen
          h('span', { html: exerciseIconHtml(c.name, g, 72) }),
          h('div', { class: 'grow' }, h('span', null, nameWithStar(c.name)), h('small', { class: 'muted' }, equipmentLabel(c.equipment)), machineHint(c.name, f.query)),
          wikiButton(c.name),
          h('span', { class: ['add-mark', added && 'accent'] }, added ? '✓' : '+'));
      })]));
  }

  return screen({
    title: group ? groupLabel(group) : tr('Übungskatalog', 'Exercise catalog'), back: true, key: 'catalog-' + (group ?? ''),
    actions: [iconBtn('add', customExerciseDialog, { label: tr('Eigene Übung', 'Custom exercise') }), ...filterActions('catalog')],
    top: [filterBar('catalog', GROUP_KEYS.filter(g => CATALOG.some(c => c.group === g)), EQUIPMENT_KEYS), studioChip()],
    content,
  });
}

export function customExerciseDialog() {
  const st = { name: '', group: 'BRUST', equipment: null, timed: false, muscles: { primary: [], secondary: [] } };
  openDialog(() => {
    const exists = st.name.trim() !== '' && (store.hasExercise(st.name) || catalogGroup(st.name.trim()) != null);
    return dialog(tr('Eigene Übung', 'Custom exercise'), [
      textField({ id: 'custom-name', label: tr('Name', 'Name'), value: st.name, error: exists ? tr('Gibt es schon', 'Already exists') : null, oninput: v => { st.name = v; rerender(); } }),
      h('b', { class: 'small-title' }, tr('Kategorie', 'Category')),
      h('div', { class: 'chips wrap' }, GROUP_KEYS.map(g => chip(groupLabel(g), st.group === g, () => { st.group = g; rerender(); }, muscleIconHtml(g, 18)))),
      h('b', { class: 'small-title' }, tr('Gerät', 'Equipment')),
      h('div', { class: 'chips wrap' }, EQUIPMENT_KEYS.map(e => chip(equipmentLabel(e), st.equipment === e, () => { st.equipment = st.equipment === e ? null : e; rerender(); }))),
      isCardio(st.group)
        ? muted(tr('Cardio wird in Minuten erfasst.', 'Cardio is logged in minutes.'), 'small')
        : [h('b', { class: 'small-title' }, tr('Messung', 'Measured by')),
          h('div', { class: 'chips' },
            chip(tr('Wiederholungen', 'Reps'), !st.timed, () => { st.timed = false; rerender(); }),
            chip(tr('Zeit (Sekunden)', 'Time (seconds)'), st.timed, () => { st.timed = true; rerender(); }))],
      h('b', { class: 'small-title' }, tr('Muskeln (optional)', 'Muscles (optional)')),
      musclePicker(st.muscles),
    ], [
      { label: tr('Abbrechen', 'Cancel'), onClick: closeDialog },
      {
        label: tr('Anlegen', 'Create'), disabled: !st.name.trim() || exists,
        onClick: () => { if (store.addCustomExercise(st.name, st.group, st.equipment, st.timed, st.muscles)) closeDialog(); },
      },
    ], closeDialog);
  });
}

/** ✓ im Katalog antippen: wieder aus „Meine Übungen“ entfernen, mit „Rückgängig“ (wie removeAgain in CatalogScreen.kt) */
function removeAgain(name) {
  const index = store.removeFromList(name);
  undoToast(tr(`„${exName(name)}“ entfernt – bleibt in Workouts und Verlauf`, `"${exName(name)}" removed – stays in workouts and history`),
    () => store.restoreToList(name, index));
}

/** Karte „Übungsarten“: Grund-/Isolationsübungen + Tipp, wenn eine Isolationsübung vorn steht (Roadmap 95, wie CompoundMixCard) */
function compoundMixCard(w) {
  const mix = compoundMix(w.exercises);
  if (mix.compound + mix.isolation === 0) return null;
  const c = plural(mix.compound, tr('Grundübung', 'compound exercise'), tr('Grundübungen', 'compound exercises'));
  const i = plural(mix.isolation, tr('Isolationsübung', 'isolation exercise'), tr('Isolationsübungen', 'isolation exercises'));
  return h('div', { class: 'card pad-m' },
    h('h3', null, tr('Übungsarten', 'Exercise types')),
    h('p', null, `🏗 ${c} · 🎯 ${i}`),
    mix.isolationFirst ? muted(tr('💡 Tipp: Grundübungen zuerst – dann hast du dafür die meiste Kraft.',
      "💡 Tip: compound exercises first – that's when you have the most strength for them."), 'small') : null);
}
