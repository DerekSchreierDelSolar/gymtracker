// Auswertungen: entspricht Stats.kt, Progression.kt und den Berechnungen aus DashboardTab.kt.

import { nowMs } from './core.js';
import { STRENGTH_MET, STRETCH_MET, MINUTES_PER_SET } from './data.js';
import { isDeload as cycleIsDeload } from './cycle.js';
import { pauseWeeks } from './pause.js';
import { repSchemeFor, repSchemeIn, goalCredit, schemeShort, schemeTop, loadFor, loadPct, recentOneRm } from './repscheme.js';
import { fmtKg, roundPlate, plateStep, isLb,
  isCardio, isStretchGroup, isTimed, profileComplete, dayKey, goalCompletion, cardioMet, tr, fmtW, fmtSeconds, equipmentOf, startOfWeek, addDays, isWork, isTop, setLabels,
} from './core.js';

const sum = (arr, f = x => x) => arr.reduce((a, x) => a + f(x), 0);
const max = (arr, f = x => x) => (arr.length ? Math.max(...arr.map(f)) : null);

/** Ergebnis einer Übung innerhalb eines Trainings. */
export function exerciseResult(store, name, start, end, target, freeOnly = false) {
  const group = store.groupOf(name);
  // Bestleistung: Cardio/Zeitübung = längste Dauer, Kraft = schwerstes Gewicht
  const metric = isCardio(group) || isTimed(name) ? s => s.reps : s => s.weight;
  let sets = store.setsBetween(name, start, end);
  // Freies Training: nur Sätze, die zu keinem gespeicherten Training gehören (sonst doppelt gezählt)
  if (freeOnly) sets = sets.filter(s => store.isFreeSet(s));
  // Aufwärm- und Drop-Sätze zählen nicht für Rekorde
  const best = max(sets.filter(isTop), metric);
  const prevBest = max(store.sets.filter(s => s.exercise === name && s.time < start && isTop(s)), metric);
  const record = best != null && prevBest != null && best > prevBest;
  // Sätze vom letzten Trainingstag vor diesem Training
  const before = store.setsFor(name).filter(s => s.time < start && isTop(s));
  const lastDay = before.length ? dayKey(before[0].time) : null;
  const previous = before.filter(s => dayKey(s.time) === lastDay);
  return { name, group, sets, record, target, previous, counted: Math.min(sets.filter(isWork).length, target) };
}

/** Geschätzter Verbrauch (MET-Methode); null ohne Körpergewicht. */
/** Grundumsatz kcal/Tag nach Mifflin-St-Jeor; null bei unvollständigem Profil (wie bmrKcalPerDay) */
export function bmrKcalPerDay(p, kg, time) {
  if (!profileComplete(p)) return null;
  const age = Math.max(10, new Date(time).getFullYear() - p.birthYear);
  return 10 * kg + 6.25 * p.height - 5 * age + (p.sex === 'm' ? 5 : -161);
}

/** kcal je MET-Stunde: Standard 1 kcal × kg, mit Profil Grundumsatz/24 (korrigierte MET-Methode, wie kcalPerMetHour) */
export function kcalPerMetHour(store, kg, time) {
  const bmr = bmrKcalPerDay(store.profile, kg, time);
  return bmr != null ? bmr / 24 : kg;
}

/** Verbrauch aus dem Puls (Keytel et al. 2005), wie heartRateKcal in Stats.kt; null ohne Puls/Gewicht/Geschlecht/Geburtsjahr */
export function heartRateKcal(store, t) {
  const hr = t.hr, p = store.profile, kg = store.weightAt(t.start);
  if (!hr || kg == null || !p.sex || !p.birthYear) return null;
  const age = Math.max(10, new Date(t.start).getFullYear() - p.birthYear);
  const perMin = p.sex === 'm'
    ? (-55.0969 + 0.6309 * hr.avg + 0.1988 * kg + 0.2017 * age) / 4.184
    : (-20.4022 + 0.4472 * hr.avg - 0.1263 * kg + 0.074 * age) / 4.184;
  const kcal = Math.round(perMin * (t.end - t.start) / 60000);
  return kcal > 0 ? kcal : null;
}

export function estimateKcal(store, t, results) {
  const w = store.weightAt(t.start);
  if (w == null) return null;
  const kg = kcalPerMetHour(store, w, t.start);
  const cardio = results.filter(r => isCardio(r.group));
  const cardioMinutes = sum(cardio, r => sum(r.sets.filter(isWork), s => s.reps));
  const cardioKcal = (sum(cardio, r => sum(r.sets.filter(isWork), s => s.reps) * cardioMet(r.name)) * kg) / 60;
  // Dehnen & Mobilität (Roadmap 53): gehaltene Sekunden, mindestens 1 Minute pro Satz (Seitenwechsel, Pause)
  const stretchSets = results.filter(r => isStretchGroup(r.group)).flatMap(r => r.sets.filter(isWork));
  const stretchMinutes = sum(stretchSets, s => Math.max(s.reps / 60, 1));
  const stretchKcal = (stretchMinutes * STRETCH_MET * kg) / 60;
  const strengthSets = sum(results.filter(r => !isCardio(r.group) && !isStretchGroup(r.group)), r => r.sets.filter(isWork).length);
  let strengthMinutes = 0;
  if (strengthSets > 0) {
    strengthMinutes = t.id >= 0
      ? Math.max((t.end - t.start) / 60000 - cardioMinutes - stretchMinutes, strengthSets * 1.0)
      : strengthSets * MINUTES_PER_SET;
  }
  return Math.round(cardioKcal + (strengthMinutes * STRENGTH_MET * kg) / 60 + stretchKcal);
}

/**
 * Trainings-kcal ohne den Ruheumsatz (1 MET) während des Trainings – der steckt schon im Grundumsatz (Bilanz, balance.js).
 * Freies Training hat keine echte Dauer → geschätzt aus den kcal bei Ø 5 MET. null ohne kcal/Körpergewicht (wie activeKcal in Stats.kt).
 */
export function activeKcal(store, t) {
  const total = sessionStats(store, t).kcal;
  const kg = store.weightAt(t.start);
  if (total == null || kg == null) return null;
  const perHour = kcalPerMetHour(store, kg, t.start);
  const hours = t.id >= 0 ? (t.end - t.start) / 3600000 : total / (STRENGTH_MET * perHour);
  return Math.max(0, total - perHour * hours);
}

/** Kennzahlen eines Trainings – einmal pro Datenstand berechnet (store.memo, Schlüssel = das Trainings-Objekt). */
export function sessionStats(store, t) {
  return store.memo(t, () => computeSessionStats(store, t));
}

function computeSessionStats(store, t) {
  const results = t.exercises.map(e =>
    ({ ...exerciseResult(store, e, t.start, t.end, t.targets[e] ?? 0, t.id < 0), scheme: repSchemeIn(store, t, e) }));
  const strength = results.filter(r => !isCardio(r.group) && !isTimed(r.name)).flatMap(r => r.sets.filter(isWork));
  const cardio = results.filter(r => isCardio(r.group)).flatMap(r => r.sets.filter(isWork));
  const sets = sum(results, r => r.sets.filter(isWork).length);
  const done = sum(results, r => r.counted);
  const total = sum(results, r => r.target);
  // Roadmap 91: mit Wdh.-Schema (Kopie im Training) zählt jeder Satz anteilig
  const completion = goalCompletion(sum(results, r => goalCredit(r.sets.filter(isWork), r.target, r.scheme)), total, sets);
  const hrKcal = heartRateKcal(store, t);
  const rests = restGaps(store, t, results);
  return {
    results, sets, done, total, completion, percent: Math.round(completion * 100),
    volume: sum(strength, s => s.weight * s.reps),
    cardioMinutes: sum(cardio, s => s.reps),
    records: results.filter(r => r.record).length,
    kcal: hrKcal ?? estimateKcal(store, t, results),
    kcalFromHr: hrKcal != null,
    // tatsächliche Pausen (Roadmap 34); avgRest erst ab MIN_RESTS_SESSION
    rests, avgRest: avgRest(rests, MIN_RESTS_SESSION),
  };
}

// ---------- Tatsächliche Pause (Roadmap 34) – wie restGaps in Stats.kt ----------

export const MAX_REST_MS = 10 * 60 * 1000, MIN_REST_MS = 15 * 1000, MIN_RESTS_SESSION = 3, MIN_RESTS_PERIOD = 10;

/**
 * Abstand aufeinanderfolgender Sätze DERSELBEN Übung (alle Sätze des Trainings nach Zeit). Nicht gezählt: Übungswechsel,
 * Abstände < 15 s (nachgetragen) oder > 10 min, Cardio/Zeitübungen, Übungen in Supersatz-Gruppen. Aufwärmsätze zählen mit.
 */
export function restGaps(store, t, results) {
  // Supersatz-Mitglieder (wie supersetGroups in supersets.js – hier ohne Import, sonst Kreis-Import über ui.js)
  const w = store.workouts.find(x => x.id === t.workoutId);
  const superset = new Set();
  if (w?.links?.length) w.exercises.forEach((ex, i) => { if (w.links.includes(ex) && i < w.exercises.length - 1) { superset.add(ex); superset.add(w.exercises[i + 1]); } });
  const sets = results.flatMap(r => r.sets).sort((a, b) => a.time - b.time);
  const out = [];
  for (let i = 1; i < sets.length; i++) {
    const a = sets[i - 1], b = sets[i], gap = b.time - a.time, ex = a.exercise;
    if (ex !== b.exercise || superset.has(ex) || isCardio(store.groupOf(ex)) || isTimed(ex) || gap < MIN_REST_MS || gap > MAX_REST_MS) continue;
    out.push(gap);
  }
  return out;
}

/** Durchschnitt in ms, null unter `min` Werten. */
export const avgRest = (gaps, min) => (gaps.length < min ? null : Math.floor(gaps.reduce((a, g) => a + g, 0) / gaps.length));

/** Alle Trainings inkl. freier Trainings (eines pro Tag mit Sätzen ohne Workout). */
export function allSessions(store) {
  // Kopie: einige Aufrufer sortieren das Ergebnis direkt (sort ändert das Array)
  return store.memo('allSessions', () => {
    const byDay = store.freeSetsByDay();
    return [...store.sessions, ...[...byDay.keys()].map(d => store.freeSession(d, byDay)).filter(Boolean)];
  }).slice();
}

/** Training nur aus „Dehnen & Mobilität“ (Roadmap 53); ohne Sätze zählt es wie bisher (wie isStretchOnly in Stats.kt). */
export function isStretchOnly(store, t) {
  const done = sessionStats(store, t).results.filter(r => r.sets.length);
  return done.length > 0 && done.every(r => isStretchGroup(r.group));
}

/** Trainings fürs Wochenziel und die Serie: reine Dehn-Einheiten zählen nicht (Kopie wie allSessions). */
export function goalSessions(store) {
  return store.memo('goalSessions', () => allSessions(store).filter(t => !isStretchOnly(store, t))).slice();
}

// ---------- Dashboard ----------

/** Rekorde chronologisch: Trainingstag, dessen Bestwert alles davor übertrifft (erster Tag zählt nicht). */
export function recordEvents(store) {
  return store.memo('recordEvents', () => computeRecordEvents(store)).slice();
}

function computeRecordEvents(store) {
  const events = [];
  const byEx = new Map();
  for (const s of store.sets.filter(isTop)) { // ohne Aufwärm-/Drop-Sätze
    if (!byEx.has(s.exercise)) byEx.set(s.exercise, []);
    byEx.get(s.exercise).push(s);
  }
  for (const [name, list] of byEx) {
    if (isStretchGroup(store.groupOf(name))) continue; // Dehnen & Mobilität: keine Rekorde (Roadmap 53)
    const metric = isCardio(store.groupOf(name)) || isTimed(name) ? s => s.reps : s => s.weight;
    const days = new Map();
    for (const s of list.slice().sort((a, b) => a.time - b.time)) {
      const k = dayKey(s.time);
      if (!days.has(k)) days.set(k, []);
      days.get(k).push(s);
    }
    let best = null;
    for (const day of days.values()) {
      const top = day.reduce((a, b) => (metric(b) > metric(a) ? b : a));
      if (best != null && metric(top) > best) events.push({ exercise: name, set: top, gain: metric(top) - best });
      if (best == null || metric(top) > best) best = metric(top);
    }
  }
  return events.sort((a, b) => b.set.time - a.set.time);
}

/**
 * Nächstes Workout nach dem zuletzt trainierten: das folgende in der Liste mit mindestens einer Übung
 * (nach dem letzten wieder das erste). Noch nie trainiert oder Workout gelöscht → das erste.
 */
export function nextWorkoutAfter(workouts, lastId) {
  const i = workouts.findIndex(w => w.id === lastId);
  if (i < 0) return workouts[0] ?? null;
  for (let k = 1; k <= workouts.length; k++) {
    const w = workouts[(i + k) % workouts.length];
    if (w.exercises.length) return w;
  }
  return workouts[i];
}

// ---------- Trainingsplan (wie Plan.kt) ----------

/** Wochentag 1 = Montag … 7 = Sonntag */
export const weekdayOf = (t = nowMs()) => ((new Date(t).getDay() + 6) % 7) + 1;
export const weekdayShort = d => tr(['Mo', 'Di', 'Mi', 'Do', 'Fr', 'Sa', 'So'][d - 1], ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'][d - 1]);
export const weekdayLong = d => tr(['Montag', 'Dienstag', 'Mittwoch', 'Donnerstag', 'Freitag', 'Samstag', 'Sonntag'][d - 1],
  ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'][d - 1]);
/** „montags“ / „Mondays“ (wie weekdayPlural in Plan.kt) */
export const weekdayPlural = d => tr(['montags', 'dienstags', 'mittwochs', 'donnerstags', 'freitags', 'samstags', 'sonntags'][d - 1],
  ['Mondays', 'Tuesdays', 'Wednesdays', 'Thursdays', 'Fridays', 'Saturdays', 'Sundays'][d - 1]);
export const daysLabel = days => [...days].sort().map(weekdayShort).join(' · ');

/** Heute geplantes Workout, das heute noch nicht trainiert wurde */
export function dueToday(store) {
  const today = weekdayOf(), key = dayKey(nowMs());
  const done = new Set(store.sessions.filter(t => dayKey(t.start) === key).map(t => t.workoutId));
  for (const id of skippedToday(store)) done.add(id); // übersprungen (Roadmap 63) = erledigt
  return store.workouts.find(w => (w.days ?? []).includes(today) && w.exercises.length && !done.has(w.id)) ?? null;
}

// ---------- Training überspringen (Roadmap 63, wie Skip.kt) ----------
/** Heute übersprungene Workout-IDs */
export function skippedToday(store) {
  const today = dayKey(nowMs());
  return new Set(store.skips.filter(s => s.day === today).map(s => s.workoutId));
}
/** Tage (dayKey) mit übersprungenem Training → im Kalender weder „geplant“ noch „verpasst“ */
export const skippedDays = store => new Set(store.skips.map(s => s.day));
/** „Weiter mit“ ohne Plan: nächstes Workout der Reihe, heute übersprungene ausgelassen (alle übersprungen → normaler Vorschlag) */
export function continueWith(store, lastId) {
  const first = nextWorkoutAfter(store.workouts, lastId);
  if (!first) return null;
  const skipped = skippedToday(store);
  let w = first;
  for (let i = 0; i < store.workouts.length; i++) {
    if (!skipped.has(w.id)) return w;
    w = nextWorkoutAfter(store.workouts, w.id);
    if (!w) return first;
  }
  return first;
}
/** „⏭ Heute übersprungen: …“ oder null */
export function skippedText(store) {
  const names = [...skippedToday(store)].map(id => store.workouts.find(w => w.id === id)?.name).filter(Boolean);
  if (!names.length) return null;
  const list = names.join(', ');
  return tr(`⏭ Heute übersprungen: ${list}`, `⏭ Skipped today: ${list}`);
}

/** Vorschlag laut Plan: { workout, title } („Heute dran“, „Morgen dran“, „Als Nächstes · Mittwoch“) oder null */
export function planPick(store) {
  const planned = store.workouts.filter(w => (w.days ?? []).length && w.exercises.length);
  if (!planned.length) return null;
  const due = dueToday(store);
  if (due) return { workout: due, title: tr('Heute dran', 'Today') };
  const today = weekdayOf();
  for (let k = 1; k <= 7; k++) {
    const d = ((today - 1 + k) % 7) + 1;
    const w = planned.find(p => p.days.includes(d));
    if (w) return { workout: w, title: k === 1 ? tr('Morgen dran', 'Tomorrow') : tr('Als Nächstes · ', 'Next · ') + weekdayLong(d) };
  }
  return null;
}

/**
 * Serie ab Woche `from` rückwärts (Roadmap Schritt 8, wie streakFrom in DashboardTab.kt): pro Kalendermonat überbrückt
 * ein Joker eine Woche ohne Training, wenn die Woche davor trainiert wurde. Joker-Wochen zählen mit.
 * → { weeks, jokers, lastJoker }
 */
export function streakFrom(weeks, from, paused = new Set()) {
  const prevWeek = w => startOfWeek(addDays(w, -7));
  const monthOf = w => { const d = new Date(w); return d.getFullYear() * 12 + d.getMonth(); };
  const used = new Set();
  let w = from, n = 0, jokers = 0, lastJoker = null;
  for (;;) {
    if (weeks.has(w)) n++;
    else if (paused.has(w)) { /* Pause (Urlaub/krank, pause.js): weder zählen noch abbrechen */ }
    else if (!used.has(monthOf(w)) && weeks.has(prevWeek(w))) { used.add(monthOf(w)); jokers++; n++; lastJoker ??= w; }
    else break;
    w = prevWeek(w);
  }
  return { weeks: n, jokers, lastJoker };
}

/** Aktuelle Serie (die laufende Woche zählt, wenn schon trainiert; sonst endet sie nicht sofort). */
export function weekStreakInfo(store) {
  const weeks = new Set(goalSessions(store).map(t => startOfWeek(t.start)));
  let w = startOfWeek();
  if (!weeks.has(w)) w = startOfWeek(addDays(w, -7));
  return streakFrom(weeks, w, pauseWeeks(store));
}

export const weekStreak = store => weekStreakInfo(store).weeks;

/** Volumen pro Woche der letzten `count` Wochen, älteste zuerst: [[wochenstart, kg], …]. */
export function weeklyVolumes(store, count) {
  const starts = [];
  let w = startOfWeek();
  for (let i = 0; i < count; i++) { starts.unshift(w); w = addDays(w, -7); }
  const strength = store.sets.filter(s => isWork(s) && !isCardio(store.groupOf(s.exercise)) && !isTimed(s.exercise));
  return starts.map(ws => {
    const we = addDays(ws, 7);
    return [ws, sum(strength.filter(s => s.time >= ws && s.time < we), s => s.weight * s.reps)];
  });
}

/** Geschätzte kcal pro Woche (letzte count Wochen, älteste zuerst); null ohne Körpergewicht – wie weeklyKcal */
export function weeklyKcal(store, count) {
  if (!store.weights.length) return null;
  const starts = [];
  let w = startOfWeek();
  for (let i = 0; i < count; i++) { starts.unshift(w); w = addDays(w, -7); }
  const sessions = allSessions(store);
  return starts.map(ws => {
    const we = addDays(ws, 7);
    return [ws, sum(sessions.filter(t => t.start >= ws && t.start < we), t => sessionStats(store, t).kcal ?? 0)];
  });
}

// ---------- Progressions-Vorschlag (doppelte Progression) ----------

/** Schema einer Übung ohne bekanntes Workout (Übungsdetails): aus dem zuletzt trainierten Workout, das eins hat (wie repSchemeOf) */
export function repSchemeOf(store, exercise) {
  const w = latestWorkoutWith(store, exercise, x => x.reps?.[exercise] != null);
  return w ? repSchemeFor(store, w, exercise) : null;
}

/** Zuletzt trainiertes Workout mit der Übung, das `has` erfüllt (für Übungsdetails ohne Workout) */
function latestWorkoutWith(store, exercise, has) {
  const candidates = store.workouts.filter(w => w.exercises.includes(exercise) && has(w));
  if (!candidates.length) return null;
  const lastStart = new Map();
  for (const t of allSessions(store)) lastStart.set(t.workoutId, Math.max(lastStart.get(t.workoutId) ?? 0, t.start));
  return candidates.reduce((a, b) => ((lastStart.get(b.id) ?? 0) > (lastStart.get(a.id) ?? 0) ? b : a));
}

/** %-Vorgabe ohne bekanntes Workout (Roadmap 76): aus dem zuletzt trainierten Workout, das eine hat */
export function loadOf(store, exercise) {
  const w = latestWorkoutWith(store, exercise, x => x.load?.[exercise] != null);
  return w ? loadFor(store, w, exercise) : null;
}

/** Zielgewicht des nächsten Arbeitssatzes (Roadmap 76): { pct, orm, kg, setNo } oder null (keine Vorgabe, kein 1RM, Deload-Woche) */
export function loadTarget(store, w, exercise, done, before) {
  const values = loadFor(store, w, exercise);
  if (!values || cycleIsDeload()) return null;
  const orm = recentOneRm(store, exercise, before);
  if (orm == null) return null;
  const scheme = repSchemeFor(store, w, exercise);
  const pct = loadPct(values, scheme, done);
  const pyramid = scheme?.kind === 'PYRAMID' && new Set(values).size > 1;
  return { pct, orm, kg: roundPlate(orm * pct / 100), setNo: pyramid ? Math.min(done, scheme.values.length - 1) + 1 : null };
}

export function progressionSuggestion(store, name, before, scheme = repSchemeOf(store, name), load = loadOf(store, name)) {
  if (isCardio(store.groupOf(name)) || isStretchGroup(store.groupOf(name))) return null;
  const prev = store.setsFor(name).filter(s => s.time < before && isTop(s)); // ohne Aufwärm-/Drop-Sätze
  if (!prev.length) return null;
  const lastDay = dayKey(prev[0].time);
  const last = prev.filter(s => dayKey(s.time) === lastDay);

  if (isTimed(name)) {
    const best = max(last, s => s.reps);
    return {
      title: tr(`Ziel: ${fmtSeconds(best + 10)}`, `Goal: ${fmtSeconds(best + 10)}`),
      reason: tr(`Letztes Mal max. ${fmtSeconds(best)} – 10 s länger versuchen`, `Last time max ${fmtSeconds(best)} – try 10 s longer`),
      weight: null,
    };
  }
  const top = max(last, s => s.weight);
  const atTop = last.filter(s => s.weight === top);
  const minReps = Math.min(...atTop.map(s => s.reps));
  const maxReps = Math.max(...atTop.map(s => s.reps));
  if (top <= 0) {
    return {
      title: tr(`Ziel: ${maxReps + 1} Wdh.`, `Goal: ${maxReps + 1} reps`),
      reason: tr(`Letztes Mal max. ${maxReps} Wdh.`, `Last time max ${maxReps} reps`),
      weight: null,
    };
  }
  const eq = equipmentOf(name);
  const step = isLb() ? plateStep() : eq === 'KURZHANTEL' || eq === 'KETTLEBELL' ? 2 : 2.5; // lbs: 5 lbs
  // nächstes Gewicht; in lbs auf 5 lbs runden (alte kg-Einträge ergeben sonst krumme Werte wie 170,3)
  const next = isLb() ? roundPlate(top + step) : top + step;
  // Deload-Woche (cycle.js): leichter statt schwerer
  if (cycleIsDeload()) {
    const d = roundPlate(top * 0.6);
    return {
      title: `Deload: ${fmtKg(d)}`,
      reason: tr(`Leichte Woche – ca. 60 % von ${fmtKg(top)} und weniger Sätze, damit du dich erholst`, `Light week – about 60 % of ${fmtKg(top)} and fewer sets so you recover`),
      weight: d,
    };
  }
  // % vom 1RM (Roadmap 76): Gewicht aus dem 1RM statt Schritt für Schritt – steigt mit dem 1RM von selbst
  if (load) {
    const orm = recentOneRm(store, name, before);
    if (orm != null) {
      const pct = load[0], kg = roundPlate(orm * pct / 100), k = fmtKg(kg), o = fmtKg(orm);
      return {
        title: tr(`Heute ${k}?`, `Try ${k} today?`),
        reason: tr(`${pct} % von deinem 1RM ≈ ${o} (beste Sätze der letzten 90 Tage)`, `${pct} % of your 1RM ≈ ${o} (best sets of the last 90 days)`),
        weight: kg,
      };
    }
  }
  // Ziel erreicht → mehr Gewicht. Ohne Schema: 2 Sätze mit 8+ Wdh.; mit Schema (Roadmap 29): fest = alle Sätze mit der Zahl,
  // Bereich = alle mit der Obergrenze, Pyramide = jeder Satz (in Reihenfolge) mit seinem Ziel
  const chrono = [...last].sort((a, b) => a.time - b.time);
  const reached = !scheme ? atTop.length >= 2 && minReps >= 8
    : scheme.kind === 'PYRAMID' ? chrono.length >= scheme.values.length && scheme.values.every((v, i) => chrono[i].reps >= v)
      : atTop.length >= 2 && minReps >= schemeTop(scheme);
  // Wdh. in Reserve (effort.js): noch ≥ 3 im Tank → gleich mehr Gewicht, auch ohne 8+ Wdh. (wie Progression.kt)
  const rirs = atTop.map(s => s.rir).filter(r => r != null);
  const minRir = rirs.length ? Math.min(...rirs) : null;
  if (minRir != null && minRir >= 3 && !reached) {
    const n = minRir >= 4 ? '4+' : minRir;
    return {
      title: tr(`Heute ${fmtKg(next)}?`, `Try ${fmtKg(next)} today?`),
      reason: tr(`Letztes Mal bei ${fmtKg(top)} noch ${n} Wdh. in Reserve – das geht schwerer`, `Last time at ${fmtKg(top)} you had ${n} reps in reserve – go heavier`),
      weight: next,
    };
  }
  if (scheme) {
    const short = schemeShort(scheme), lo = scheme.values[0], hi = schemeTop(scheme);
    if (reached) {
      return {
        title: tr(`Heute ${fmtKg(next)}?`, `Try ${fmtKg(next)} today?`),
        reason: scheme.kind === 'FIXED'
          ? tr(`Letztes Mal alle Sätze mit ${fmtKg(top)} und mind. ${hi} Wdh. – Zeit für mehr Gewicht`,
            `Last time all sets at ${fmtKg(top)} with at least ${hi} reps – time to go heavier`)
          : scheme.kind === 'RANGE'
            ? tr(`Letztes Mal ${atTop.length} Sätze mit ${fmtKg(top)} und mind. ${hi} Wdh. (Bereich ${short}) – mehr Gewicht, wieder ab ${lo} Wdh.`,
              `Last time ${atTop.length} sets at ${fmtKg(top)} with at least ${hi} reps (range ${short}) – go heavier, back to ${lo} reps`)
            : tr(`Letztes Mal alle Pyramiden-Sätze (${short}) geschafft – Zeit für mehr Gewicht`,
              `Last time you completed every pyramid set (${short}) – time to go heavier`),
        weight: next,
      };
    }
    if (scheme.kind === 'FIXED') {
      return {
        title: tr(`${fmtKg(top)}, Ziel: ${hi} Wdh.`, `${fmtKg(top)}, goal: ${hi} reps`),
        reason: tr(`Erst wenn alle Sätze ${hi} Wdh. schaffen, lohnt sich mehr Gewicht`, `Go heavier once all sets hit ${hi} reps`),
        weight: top,
      };
    }
    if (scheme.kind === 'RANGE') {
      const goal = Math.min(hi, Math.max(lo, maxReps + 1));
      return {
        title: tr(`${fmtKg(top)}, Ziel: ${goal}+ Wdh.`, `${fmtKg(top)}, goal: ${goal}+ reps`),
        reason: tr(`Bei ${hi} Wdh. in allen Sätzen lohnt sich mehr Gewicht (Bereich ${short})`, `Go heavier once all sets hit ${hi} reps (range ${short})`),
        weight: top,
      };
    }
    return {
      title: tr(`${fmtKg(top)}, Ziel: ${short}`, `${fmtKg(top)}, goal: ${short}`),
      reason: tr('Erst wenn jeder Satz sein Ziel schafft, lohnt sich mehr Gewicht', 'Go heavier once every set hits its goal'),
      weight: top,
    };
  }
  if (reached) {
    return {
      title: tr(`Heute ${fmtKg(next)}?`, `Try ${fmtKg(next)} today?`),
      reason: tr(
        `Letztes Mal ${atTop.length} Sätze mit ${fmtKg(top)} und mind. ${minReps} Wdh. – Zeit für mehr Gewicht`,
        `Last time ${atTop.length} sets at ${fmtKg(top)} with at least ${minReps} reps – time to go heavier`),
      weight: next,
    };
  }
  return {
    title: tr(`${fmtKg(top)}, Ziel: ${maxReps + 1}+ Wdh.`, `${fmtKg(top)}, goal: ${maxReps + 1}+ reps`),
    reason: tr('Erst bei 2 Sätzen mit 8+ Wdh. lohnt sich mehr Gewicht', 'Go heavier once you hit 8+ reps on 2 sets'),
    weight: top,
  };
}

// ---------- Pulszonen (wie Stats.kt) ----------

/** Geschätzte maximale Herzfrequenz (220 − Alter); null ohne Geburtsjahr im Profil. */
export function maxHeartRate(store, time) {
  const y = store.profile.birthYear;
  return y ? Math.max(120, 220 - (new Date(time).getFullYear() - y)) : null;
}

/** Namen der 5 Pulszonen (< 60, 60–70, 70–80, 80–90, > 90 % der max. Herzfrequenz). */
export const heartZoneNames = () => [tr('1 Aufwärmen', '1 Warm-up'), tr('2 Locker', '2 Easy'), tr('3 Aerob', '3 Aerobic'),
  tr('4 Schwelle', '4 Threshold'), tr('5 Maximal', '5 Maximum')];

/** Minuten je Pulszone (jeder Wert der Kurve = eine Minute, 0 = keine Messung). */
export function heartZoneMinutes(hr, maxHr) {
  const minutes = [0, 0, 0, 0, 0];
  for (const bpm of hr.curve) if (bpm > 0) minutes[Math.min(4, Math.max(0, Math.floor((Math.floor(bpm * 100 / maxHr) - 50) / 10)))]++;
  return minutes;
}

// ---------- Puls pro Satz (wie setHeartRates in Stats.kt) ----------

const FINE_STEP = 10000;
/** Puls zum Zeitpunkt (nächster Messwert im Umkreis von 10 s), null = keine Messung */
function hrAt(hr, start, time) {
  const i = Math.floor((time - start) / FINE_STEP);
  for (const j of [i, i - 1, i + 1]) if (hr.fine[j] > 0) return hr.fine[j];
  return null;
}
const hrIdx = (hr, start, from, to) => {
  const out = [];
  for (let i = Math.max(0, Math.floor((from - start) / FINE_STEP)); i <= Math.min(hr.fine.length - 1, Math.floor((to - start) / FINE_STEP)); i++)
    if (hr.fine[i] > 0) out.push(i);
  return out;
};

/**
 * Puls pro Kraftsatz: { set, label, peak, after60, beforeNext, recovered } – Spitze am Satzende, 1 min danach,
 * tiefster Wert vor dem nächsten Satz; recovered = false → vor dem nächsten Satz nicht einmal halb erholt.
 */
export function setHeartRates(store, t, results) {
  const hr = t.hr;
  if (!hr?.fine?.length) return [];
  const all = results.flatMap(r => r.sets).sort((a, b) => a.time - b.time);
  const labels = new Map();
  for (const r of results) {
    const s = [...r.sets].sort((a, b) => a.time - b.time);
    setLabels(s).forEach((l, i) => labels.set(s[i], l));
  }
  const out = [];
  all.forEach((s, i) => {
    if (isCardio(store.groupOf(s.exercise))) return;
    const idx = hrIdx(hr, t.start, s.time - 60000, s.time + 30000);
    if (!idx.length) return;
    const pi = idx.reduce((a, b) => (hr.fine[b] > hr.fine[a] ? b : a));
    const peak = hr.fine[pi], peakTime = t.start + pi * FINE_STEP;
    const after60 = hrAt(hr, t.start, peakTime + 60000);
    const next = all[i + 1];
    let beforeNext = null;
    if (next && next.time - 45000 - (s.time + 30000) >= 10000) {
      const w = hrIdx(hr, t.start, s.time + 30000, next.time - 45000);
      if (w.length) beforeNext = Math.min(...w.map(j => hr.fine[j]));
    }
    const recovered = beforeNext == null ? null : peak - hr.min <= 5 || (peak - beforeNext) * 2 >= peak - hr.min;
    out.push({ set: s, label: labels.get(s) ?? '', peak, after60, beforeNext, recovered });
  });
  return out;
}

// ---------- Geschätzte Workout-Dauer (Roadmap 32, wie WorkoutDuration.kt) ----------
export const DURATION_SESSIONS = 3;
const MIN_SESSION_MS = 5 * 60000, MAX_SESSION_MS = 4 * 3600000, SET_SECONDS = 40, SWITCH_SECONDS = 60;

/** { minutes, measured, sessions } oder null (Workout ohne Übungen). Mit Verlauf: Ø der letzten 3 Trainings, sonst Schätzung */
export function workoutDuration(store, w) {
  return store.memo('duration:' + w.id, () => {
    if (!w.exercises.length) return null;
    const recent = store.sessionsFor(w.id).filter(t => t.end - t.start >= MIN_SESSION_MS && t.end - t.start <= MAX_SESSION_MS).slice(0, DURATION_SESSIONS);
    if (recent.length) {
      const avg = sum(recent, t => t.end - t.start) / recent.length;
      return { minutes: Math.max(1, Math.round(avg / 60000)), measured: true, sessions: recent.length };
    }
    let seconds = 0;
    for (const ex of w.exercises) {
      const cardio = isCardio(store.groupOf(ex)), timed = isTimed(ex);
      // letzter Trainingstag dieser Übung: Satzzahl und Länge als Anhaltspunkt
      const sets = store.setsOf(ex).filter(isWork);
      const latest = sets.reduce((a, s) => (!a || s.time > a.time ? s : a), null);
      const lastDay = latest ? sets.filter(s => dayKey(s.time) === dayKey(latest.time)) : [];
      const avgReps = lastDay.length ? sum(lastDay, s => s.reps) / lastDay.length : null;
      const count = (w.targets?.[ex] || 0) || lastDay.length || (cardio ? 1 : 3);
      const setSeconds = cardio ? Math.trunc(avgReps ?? 20) * 60 : timed ? Math.trunc(avgReps ?? 45) : SET_SECONDS;
      const rest = cardio ? 0 : store.restFor(w, ex);
      seconds += count * (setSeconds + rest) + SWITCH_SECONDS;
    }
    // auf 5 Minuten runden – eine Schätzung soll nicht genauer wirken, als sie ist
    return { minutes: Math.max(5, Math.round(seconds / 60 / 5) * 5), measured: false, sessions: 0 };
  });
}

/** „~ 55 min“ / „~ 1:15 h“ */
export const fmtWorkoutDuration = d => d.minutes < 60 ? `~ ${d.minutes} min`
  : `~ ${Math.floor(d.minutes / 60)}:${String(d.minutes % 60).padStart(2, '0')} h`;

/** Erklärung im Workout-Überblick */
export const workoutDurationNote = d => d.measured && d.sessions === 1 ? tr('Dauer deines letzten Trainings', 'Duration of your last workout')
  : d.measured ? tr(`Ø deiner letzten ${d.sessions} Trainings`, `Average of your last ${d.sessions} workouts`)
  : tr('Geschätzt aus Ziel-Sätzen und Pausen – nach dem ersten Training wird es genauer', 'Estimated from target sets and rest times – gets more accurate after your first workout');
