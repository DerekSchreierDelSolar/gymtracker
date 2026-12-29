// Langfristige Ziele (Roadmap Schritt 1) – entspricht Goals.kt.
// Im JSON als "goals": [{ id, type, exercise?, target, start, created }].

import { nowMs, catalogEntry } from './core.js';
import { store, GOAL_NEEDS_EXERCISE } from './store.js';
import { fmtKg, fmtWU, wUnit, fromUnit, isLb, tr, exName, fmtW, fmtDate, isTimed, isCardio, isTop, isWork, startOfWeek, addDays, parseNum, sortByName, favoritesFirst } from './core.js';
import { nameWithStar, isFav } from './favorites.js';
import { nameMatches, machineHits, machineHint } from './machines.js';
import { groupVariants, variantGroupRow, variantLabel } from './variants.js';
import { baseName } from './wiki.js';
import { CATALOG } from './data.js';
import { goalSessions } from './stats.js';
import { exerciseIconHtml } from './pictograms.js';
import { h, icon, dialog, textField, muted, undoToast } from './ui.js';
import { nav, update, openDialog, closeDialog, rerender } from './nav.js';
import { nextMilestones, milestoneRows } from './milestones.js';

const TYPES = () => [
  ['STRENGTH', '🏋️', tr('Gewicht schaffen', 'Lift a weight'), tr(`z. B. ${exBench()} Bankdrücken`, `e.g. ${exBench()} bench press`)],
  ['ENDURANCE', '⏱️', tr('Zeit am Stück', 'Go the distance'), tr('z. B. 30 min laufen oder 2 min Unterarmstütz', 'e.g. run 30 min or hold a plank for 2 min')],
  ['BODYWEIGHT', '⚖️', tr('Körpergewicht', 'Body weight'), tr(`z. B. ${exLose()} abnehmen`, `e.g. lose ${exLose()}`)],
  ['CARDIO_WEEK', '🫀', tr('Ausdauer steigern', 'Build endurance'), tr('Cardio-Minuten pro Woche', 'Cardio minutes per week')],
  ['REGULAR', '💚', tr('Gesund bleiben', 'Stay healthy'), tr('regelmäßig dein Wochenziel schaffen', 'hit your weekly goal regularly')],
];
const typeInfo = t => TYPES().find(x => x[0] === t);
const needsExercise = t => GOAL_NEEDS_EXERCISE.includes(t);

/** Menge einer Ausdauer-Übung: Cardio in Minuten, Zeitübung in Sekunden (wie GymSet.reps). */
export const fmtAmount = (ex, v) => (isCardio(store.groupOf(ex)) ? `${fmtW(v)}\u00A0min` : `${fmtW(v)} s`);
const topSets = ex => store.sets.filter(s => s.exercise === ex && isTop(s) && s.reps > 0);
const metricOf = type => (type === 'ENDURANCE' ? s => s.reps : s => s.weight);

/** Bester Wert einer Übung (Gewicht bzw. Dauer), null = noch nie gemacht. */
function bestValue(type, ex) {
  const l = topSets(ex);
  return l.length ? Math.max(...l.map(metricOf(type))) : null;
}

export function goalTitle(g) {
  switch (g.type) {
    case 'STRENGTH': return `${fmtKg(g.target)} ${exName(g.exercise)}`;
    case 'ENDURANCE': return `${fmtAmount(g.exercise, g.target)} ${exName(g.exercise)}`;
    case 'BODYWEIGHT': return g.target < g.start ? tr(`Auf ${fmtKg(g.target)} abnehmen`, `Get down to ${fmtKg(g.target)}`)
      : tr(`Auf ${fmtKg(g.target)} zunehmen`, `Get up to ${fmtKg(g.target)}`);
    case 'CARDIO_WEEK': return tr(`${fmtW(g.target)}\u00A0min Cardio pro Woche`, `${fmtW(g.target)}\u00A0min cardio per week`);
    default: return tr(`In ${g.target} Wochen das Wochenziel schaffen`, `Hit the weekly goal in ${g.target} weeks`);
  }
}

const clamp = x => Math.min(1, Math.max(0, x));
const way = (start, cur, target) => (target === start ? 1 : clamp((cur - start) / (target - start)));
const pct = f => `${Math.round(f * 100)}\u00A0%`;
const done = t => tr(`Geschafft am ${fmtDate(t)}`, `Achieved on ${fmtDate(t)}`);
const cardioMinutes = (from, to) => store.sets.filter(s => isWork(s) && s.time >= from && s.time < to && isCardio(store.groupOf(s.exercise)))
  .reduce((a, s) => a + s.reps, 0);

/** Fortschritt: { fraction 0..1, value, detail, reachedAt (null = offen/wiederkehrend), short } – wie goalProgress in Goals.kt */
export function goalProgress(g) {
  if (needsExercise(g.type)) {
    const ex = g.exercise;
    const fmt = g.type === 'STRENGTH' ? v => `${fmtKg(v)}` : v => fmtAmount(ex, v);
    const metric = metricOf(g.type);
    const sets = topSets(ex);
    const cur = sets.length ? Math.max(...sets.map(metric)) : 0;
    const hits = sets.filter(s => s.time >= g.created && metric(s) >= g.target).map(s => s.time);
    const reachedAt = hits.length ? Math.min(...hits) : null;
    // Anteil am Ziel (nicht ab Start): bereits Geschafftes zählt mit – motiviert mehr als ein leerer Balken
    const fraction = reachedAt ? 1 : clamp(cur / g.target);
    return {
      fraction, reachedAt, short: pct(fraction),
      value: `${fmt(cur)} / ${fmt(g.target)}`,
      detail: reachedAt ? done(reachedAt)
        : cur > g.start && g.start > 0 ? tr(`+${fmt(cur - g.start)} seit dem Start · noch ${fmt(g.target - cur)}`, `+${fmt(cur - g.start)} since you started · ${fmt(g.target - cur)} to go`)
          : tr(`Noch ${fmt(g.target - cur)}`, `${fmt(g.target - cur)} to go`),
    };
  }
  if (g.type === 'BODYWEIGHT') {
    const lose = g.target < g.start;
    const cur = store.weights.at(-1)?.kg ?? g.start;
    const reachedAt = store.weights.find(w => w.time >= g.created && (lose ? w.kg <= g.target : w.kg >= g.target))?.time ?? null;
    const progress = lose ? g.start - cur : cur - g.start;
    const rest = fmtKg(Math.abs(cur - g.target));
    const fraction = reachedAt ? 1 : way(g.start, cur, g.target);
    return {
      fraction, reachedAt, short: pct(fraction), value: `${fmtKg(cur)}`,
      detail: reachedAt ? done(reachedAt)
        : progress > 0 ? tr(`${fmtKg(progress)} geschafft · noch ${rest}`, `${fmtKg(progress)} done · ${rest} to go`)
          // noch kein Fortschritt: nur den Weg nennen, nicht „falsche Richtung“ vorhalten
          : tr(`Start ${fmtKg(g.start)} · noch ${rest}`, `Started at ${fmtKg(g.start)} · ${rest} to go`),
    };
  }
  if (g.type === 'CARDIO_WEEK') {
    const ws = startOfWeek();
    const now = cardioMinutes(ws, addDays(ws, 7));
    // die letzten 4 abgeschlossenen Wochen (nur seit dem Anlegen) – zählt die geschafften, nicht die verpassten
    const weeks = [1, 2, 3, 4].map(i => startOfWeek(addDays(ws, -7 * i))).filter(w => addDays(w, 7) > g.created);
    const hit = weeks.filter(w => cardioMinutes(w, addDays(w, 7)) >= g.target).length;
    const fraction = clamp(now / g.target);
    return {
      fraction, reachedAt: null, short: pct(fraction),
      value: tr(`${fmtW(now)} / ${fmtW(g.target)}\u00A0min diese Woche`, `${fmtW(now)} / ${fmtW(g.target)}\u00A0min this week`),
      detail: now >= g.target ? tr('Diese Woche geschafft 💪', 'Done this week 💪')
        : hit > 0 ? tr(`In ${hit} der letzten ${weeks.length} Wochen geschafft`, `Done in ${hit} of the last ${weeks.length} weeks`)
          : tr(`Noch ${fmtW(g.target - now)}\u00A0min diese Woche`, `${fmtW(g.target - now)}\u00A0min to go this week`),
    };
  }
  // REGULAR: Wochen seit dem Anlegen mit erreichtem Wochenziel; Zeitpunkt = Training, das die Woche vollgemacht hat
  const from = startOfWeek(g.created);
  const byWeek = new Map();
  for (const t of goalSessions(store).filter(t => t.start >= from).sort((a, b) => a.start - b.start)) {
    const w = startOfWeek(t.start);
    byWeek.set(w, [...(byWeek.get(w) ?? []), t]);
  }
  const doneAt = [...byWeek.keys()].sort((a, b) => a - b).map(w => byWeek.get(w)[store.weeklyGoal - 1]?.start).filter(t => t != null);
  const n = g.target;
  const reachedAt = doneAt[n - 1] ?? null;
  const k = Math.min(doneAt.length, n);
  return {
    fraction: clamp(doneAt.length / n), reachedAt, short: `${k}/${n}`,
    value: tr(`${k} von ${n} Wochen`, `${k} of ${n} weeks`),
    detail: reachedAt ? done(reachedAt) : tr(`Jede Woche mit ${store.weeklyGoal}× Training zählt`, `Every week with ${store.weeklyGoal}× training counts`),
  };
}

/** Karte „Meine Ziele“ auf der Startseite: offene Ziele zuerst, geschaffte danach, unten die nächsten Meilensteine. Antippen = bearbeiten. */
export function goalsCard() {
  const items = store.goals.map(g => [g, goalProgress(g)]).sort((a, b) => (a[1].reachedAt ? 1 : 0) - (b[1].reachedAt ? 1 : 0));
  // Meilensteine (milestones.js) – mit eigenen Zielen nur die 2 nächsten (wie GoalsCard)
  const miles = nextMilestones(items.length ? 2 : 3);
  const expanded = nav.goalsExpanded;
  const more = items.length + miles.length - 2;
  const visibleMiles = expanded ? miles : miles.slice(0, Math.max(0, 2 - items.length));
  return h('div', { class: 'card goals-card' },
    h('div', { class: 'row' }, h('b', { class: 'grow goals-title' }, tr('🎯 Meine Ziele', '🎯 My goals')),
      h('button', { class: 'btn text', onclick: () => goalDialog(null) }, tr('+ Ziel', '+ Goal'))),
    items.length ? null : miles.length
      ? muted(tr(`Noch kein eigenes Ziel – z. B. ${exBench()} Bankdrücken oder ${exLose()} abnehmen.`, `No goal of your own yet – e.g. ${exBench()} bench press or lose ${exLose()}.`), 'goals-empty small')
      : muted(tr(`Setz dir ein langfristiges Ziel – z. B. ${exBench()} Bankdrücken, 30 min laufen oder ${exLose()} abnehmen. Hier siehst du dann, wie nah du dran bist.`,
        `Set yourself a long-term goal – e.g. ${exBench()} bench press, run 30 min or lose ${exLose()}. You'll see here how close you are.`), 'goals-empty'),
    (expanded ? items : items.slice(0, 2)).map(([g, p]) => goalRow(g, p, () => goalDialog(g))),
    visibleMiles.length ? [h('small', { class: 'muted goals-sub' }, tr('🏁 Als Nächstes', '🏁 Up next')), milestoneRows(visibleMiles)] : null,
    more > 0 ? h('button', { id: 'goals-toggle', class: 'btn text wide', 'aria-expanded': String(expanded),
      onclick: () => update({ goalsExpanded: !expanded }) },
      expanded ? tr('Weniger anzeigen', 'Show less') : tr(`+${more} weitere`, `+${more} more`)) : null);
}

/** Ein Ziel mit Balken (Startseite, Summary) – wie GoalRow. onClick = null: nicht antippbar. */
export function goalRow(g, p = goalProgress(g), onClick = null) {
  return h(onClick ? 'button' : 'div', { class: 'goal-row', onclick: onClick },
    h('div', { class: 'goal-head' },
      h('span', { class: 'goal-emoji' }, p.reachedAt ? '🏆' : typeInfo(g.type)[1]),
      h('b', { class: 'grow' }, goalTitle(g)),
      h('b', { class: 'goal-short' }, p.short)),
    h('div', { class: ['goal-bar', p.reachedAt && 'done'] }, h('span', { style: `width:${Math.round(p.fraction * 100)}%` })),
    h('small', { class: 'muted goal-detail' }, (p.reachedAt ? '' : p.value + ' · ') + p.detail));
}

/** Übungen, die zum Zieltyp passen: Kraft = mit Gewicht, Ausdauer = Cardio oder Zeitübung. */
const fitsType = (type, n) => (isCardio(store.groupOf(n)) || isTimed(n)) === (type === 'ENDURANCE');

/** Neues Ziel (goal = null: erst Typ wählen) bzw. bestehendes bearbeiten/löschen – wie GoalDialog in Goals.kt. */
export function goalDialog(goal) {
  const st = {
    type: goal?.type ?? null, exercise: goal?.exercise ?? null, query: '',
    text: goal && !inWeight(goal.type) && !['CARDIO_WEEK', 'REGULAR'].includes(goal.type) ? fmtW(goal.target) : goal && inWeight(goal.type) ? fmtWU(goal.target) : '',
    steps: goal && ['CARDIO_WEEK', 'REGULAR'].includes(goal.type) ? goal.target : 0,
  };
  const pickType = t => { Object.assign(st, { type: t, exercise: null, text: '', steps: t === 'CARDIO_WEEK' ? 90 : t === 'REGULAR' ? 12 : 0 }); rerender(); };
  const currentWeight = () => store.weights.at(-1)?.kg ?? null;
  // Kraft- und Gewichtsziele in kg gespeichert, im Feld in der gewählten Einheit
  const targetNum = t => { const n = parseNum(st.text); return n != null && inWeight(t) ? fromUnit(n) : n; };

  /** Fehlermeldung, '' = noch unvollständig, null = gültig */
  function error() {
    const t = st.type, n = targetNum(t);
    if (!t) return '';
    if (needsExercise(t)) {
      if (!st.exercise || n == null || n <= 0) return '';
      const best = bestValue(t, st.exercise);
      if (best != null && n <= best && (!goal || st.exercise !== goal.exercise)) return tr('Hast du schon geschafft – nimm ein höheres Ziel', 'Already done – pick a higher goal');
      return null;
    }
    if (t === 'BODYWEIGHT') {
      if (currentWeight() == null || n == null || n < 20 || n > 400) return '';
      if (Math.abs(n - currentWeight()) < 0.05) return tr('Das ist dein aktuelles Gewicht', "That's your current weight");
    }
    return null;
  }

  function save() {
    const t = st.type;
    if (!t || error() != null) return;
    const target = ['CARDIO_WEEK', 'REGULAR'].includes(t) ? st.steps : targetNum(t);
    // Start nur beim Anlegen (bzw. bei geänderter Übung) festhalten – sonst wäre der bisherige Fortschritt weg
    const keep = goal && goal.type === t && goal.exercise === (st.exercise ?? undefined);
    const start = keep ? goal.start : needsExercise(t) ? bestValue(t, st.exercise) ?? 0 : t === 'BODYWEIGHT' ? currentWeight() : 0;
    const g = {
      id: goal?.id ?? nowMs(), type: t, ...(needsExercise(t) ? { exercise: st.exercise } : {}),
      target, start, created: keep ? goal.created : nowMs(),
    };
    closeDialog();
    if (goal) store.updateGoal(g); else store.addGoal(g);
  }

  function back() {
    if (!st.type) closeDialog();
    else if (needsExercise(st.type) && st.exercise) { st.exercise = null; st.query = ''; rerender(); }
    else { st.type = null; rerender(); }
  }

  const stepper = (label, canDown, canUp, onDown, onUp) => h('div', { class: 'stepper big goal-stepper' },
    h('button', { class: 'step', disabled: !canDown, onclick: () => { onDown(); rerender(); } }, '−'),
    h('b', { class: 'step-value' }, label),
    h('button', { class: 'step', disabled: !canUp, onclick: () => { onUp(); rerender(); } }, '+'));

  function body() {
    const t = st.type;
    // Schritt 1: Art des Ziels
    if (!t) return TYPES().map(([key, emoji, label, hint]) => h('button', { class: 'goal-type', onclick: () => pickType(key) },
      h('span', { class: 'goal-type-emoji' }, emoji), h('span', { class: 'grow' }, h('b', null, label), h('small', { class: 'muted' }, hint)), icon('chevron', 18)));
    const [, emoji, label] = typeInfo(t);
    const head = h('b', { class: 'goal-editor-head' }, `${emoji} ${label}`);
    // Schritt 2a: Übung wählen. Suchtreffer nach Grundübung zusammengefasst (variants.js); die Ausführungen klappen hier
    // in der Liste auf (st.base) statt im Blatt, weil der Ziel-Dialog schon offen ist (Android: VariantSheet)
    const pickRow = (n, label) => h('button', { class: 'pick-row', onclick: () => { st.exercise = n; st.text = ''; st.base = null; rerender(); } },
      h('span', { html: exerciseIconHtml(n, store.groupOf(n), 56) }), h('span', { class: 'grow' }, nameWithStar(n, label), machineHint(n, st.query)));
    const pickList = (list, single) => {
      if (st.base) {
        const names = list.filter(n => catalogEntry(n)?.base === st.base);
        return [h('button', { class: 'pick-row', onclick: () => { st.base = null; rerender(); } }, h('b', null, '‹ ' + baseName(st.base))),
          names.map(n => pickRow(n, variantLabel(n)))];
      }
      return (single ? list.map(n => ({ base: null, names: [n] })) : groupVariants(list, st.query)).map(item => item.base
        ? variantGroupRow(item, null, () => { st.base = item.base; rerender(); }, 56)
        : pickRow(item.names[0]));
    };
    if (needsExercise(t) && !st.exercise) {
      const q = st.query.trim().toLowerCase();
      const counts = new Map();
      for (const s of store.sets) counts.set(s.exercise, (counts.get(s.exercise) ?? 0) + 1);
      const trained = [...counts.entries()].filter(([n]) => fitsType(t, n)).sort((a, b) => b[1] - a[1]).map(([n]) => n);
      const showTrained = !q && trained.length > 0;
      // Favoriten (★) zuerst (wie GoalDialog)
      const list = showTrained ? [...new Set([...sortByName(store.favorites.filter(n => fitsType(t, n)), exName), ...trained.slice(0, 30)])]
        : favoritesFirst(sortByName([...new Set([...CATALOG.map(c => c.name), ...store.customNames])]
          .filter(n => fitsType(t, n) && (nameMatches(n, q) || machineHits(q).has(n))), exName), isFav);
      return [head,
        textField({ id: 'goal-search', label: tr('Übung suchen', 'Search exercise'), value: st.query, oninput: v => { st.query = v; st.base = null; rerender(); } }),
        showTrained ? muted(tr('Deine häufigsten Übungen – oder oben suchen', 'Your most frequent exercises – or search above'), 'small') : null,
        h('div', { class: 'goal-pick-list', 'data-scroll': 'goal-pick' }, pickList(list, showTrained))];
    }
    // Schritt 2b: Zielwert
    const err = error();
    const out = [head];
    if (needsExercise(t)) {
      const best = bestValue(t, st.exercise);
      out.push(h('div', { class: 'row' },
        h('span', { html: exerciseIconHtml(st.exercise, store.groupOf(st.exercise), 56) }),
        h('span', { class: 'grow' }, exName(st.exercise),
          h('small', { class: 'muted' }, best != null ? tr('Bisher bestes: ', 'Best so far: ') + (t === 'STRENGTH' ? `${fmtKg(best)}` : fmtAmount(st.exercise, best))
            : tr('Noch nicht gemacht', 'Not done yet'))),
        h('button', { class: 'btn text', onclick: () => { st.exercise = null; st.query = ''; rerender(); } }, tr('Ändern', 'Change'))));
    }
    if (t === 'BODYWEIGHT') out.push(h('p', null, currentWeight() != null ? tr(`Aktuell: ${fmtKg(currentWeight())}`, `Current: ${fmtKg(currentWeight())}`)
      : tr('Trag zuerst im Tab „Körper“ dein Gewicht ein.', 'First log your weight in the "Body" tab.')));
    if (needsExercise(t) || (t === 'BODYWEIGHT' && currentWeight() != null)) {
      const unit = t === 'ENDURANCE' ? (isCardio(store.groupOf(st.exercise)) ? tr('Minuten', 'minutes') : tr('Sekunden', 'seconds')) : wUnit();
      out.push(textField({
        id: 'goal-target', label: tr(`Ziel in ${unit}`, `Goal in ${unit}`), value: st.text, inputmode: 'decimal', error: err || null,
        oninput: v => { st.text = v.replace(/[^\d.,]/g, '').slice(0, 6); rerender(); }, onenter: save,
      }));
    }
    if (t === 'CARDIO_WEEK') out.push(
      stepper(tr(`${st.steps}\u00A0min pro Woche`, `${st.steps}\u00A0min per week`), st.steps > 15, st.steps < 600, () => { st.steps -= 15; }, () => { st.steps += 15; }),
      muted(tr('Alle Cardio-Übungen zählen zusammen (Laufen, Rad, Rudern …).', 'All cardio exercises count together (running, cycling, rowing …).'), 'small'));
    if (t === 'REGULAR') out.push(
      stepper(tr(`${st.steps} Wochen`, `${st.steps} weeks`), st.steps > 4, st.steps < 52, () => { st.steps -= 4; }, () => { st.steps += 4; }),
      muted(tr(`Zählt jede Woche, in der du dein Wochenziel (${store.weeklyGoal}× Training) schaffst – eine verpasste Woche macht nichts kaputt.`,
        `Every week in which you hit your weekly goal (${store.weeklyGoal}× training) counts – a missed week doesn't break anything.`), 'small'));
    return out;
  }

  openDialog(() => {
    const t = st.type;
    const canSave = t && !(needsExercise(t) && !st.exercise);
    const actions = goal
      ? [{ label: tr('Löschen', 'Delete'), danger: true, onClick: () => {
        closeDialog();
        const i = store.deleteGoal(goal);
        undoToast(tr('Ziel gelöscht', 'Goal deleted'), () => store.restoreGoal(goal, i));
      } }]
      : [{ label: t ? tr('Zurück', 'Back') : tr('Abbrechen', 'Cancel'), onClick: back }];
    if (canSave) actions.push({ label: tr('Speichern', 'Save'), disabled: error() != null, onClick: save });
    return dialog(goal ? tr('Ziel bearbeiten', 'Edit goal') : tr('Neues Ziel', 'New goal'), body(), actions, closeDialog);
  });
}

/** Ziel-Typen, deren Wert ein Gewicht ist (gespeichert in kg). */
const inWeight = t => t === 'STRENGTH' || t === 'BODYWEIGHT';
/** Beispielwerte in den Texten passend zur Einheit (runde Werte statt umgerechneter). */
const exBench = () => (isLb() ? '225 lbs' : '100 kg');
const exLose = () => (isLb() ? '20 lbs' : '10 kg');
