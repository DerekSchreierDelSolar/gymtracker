// Wochen-/Monatsrückblick (Karte auf der Startseite) – entspricht Review.kt.
// Zeigt den letzten ABGESCHLOSSENEN Zeitraum (letzte Woche Mo–So bzw. letzten Kalendermonat) im Vergleich zum Zeitraum davor.

import { nowMs } from './core.js';
import { fmtVol, appLocale, tr, exName, fmtW, fmtVolume, fmtKcal, fmtDate, plural, startOfWeek, addDays, isWork, isTop, isCardio, isTimed, groupLabel, dayKey, fmtDuration } from './core.js';
import { h, chip, horizontalBars, icon, statusNotice } from './ui.js';
import { allSessions, goalSessions, sessionStats, recordEvents, weekdayOf, weekdayPlural, avgRest, MIN_RESTS_PERIOD } from './stats.js';
import { regionScore, muscleScoreOf, relativeLoad, muscleLabel } from './bodymap.js';
import { MUSCLES } from './body-data.js';
import { nav, update } from './nav.js';
import { store } from './store.js';
import { yearReviewButton, defaultReviewYear } from './wrapped.js';
import { dayBalance, fmtSignedKcal, fmtSignedKg, KCAL_PER_KG } from './balance.js';
import { fmtProtein } from './nutrition.js';
import { pauseWeeks } from './pause.js';
import { repSchemeFor, schemeShort, schemeRepsFor, estimatedRepGoal } from './repscheme.js';
import { openExerciseTab } from './screens/exercise.js';
import { explain, explainable } from './explain.js';

/** Beginn des Zeitraums `back` Zeiträume vor dem laufenden (1 = letzte Woche bzw. letzter Monat) */
export function reviewStart(period, back, now = nowMs()) {
  if (period === 'WEEK') return addDays(startOfWeek(now), -7 * back);
  const d = new Date(now);
  return new Date(d.getFullYear(), d.getMonth() - back, 1).getTime();
}

// ---------- Ø Ruhetage (Roadmap 37, wie avgRestDays in Review.kt) ----------
/** Ø Ruhetage erst ab so vielen Abständen (= 3 Trainingstage) */
export const MIN_REST_DAY_GAPS = 2;
const midnight = t => { const d = new Date(t); d.setHours(0, 0, 0, 0); return d.getTime(); };
/** Ø Ruhetage zwischen aufeinanderfolgenden Trainingstagen (Mo + Mi = 1 Ruhetag); null bei zu wenigen Tagen */
export function avgRestDays(starts) {
  const days = [...new Set(starts.map(midnight))].sort((a, b) => a - b);
  if (days.length < MIN_REST_DAY_GAPS + 1) return null;
  // round: Zeitumstellung macht einen Tag 23 bzw. 25 Stunden lang
  const gaps = days.slice(1).map((d, i) => Math.round((d - days[i]) / 86400000) - 1);
  return gaps.reduce((a, g) => a + g, 0) / gaps.length;
}

function periodSummary(store, start, end) {
  const list = allSessions(store).filter(t => t.start >= start && t.start < end);
  const stats = list.map(t => sessionStats(store, t));
  const kcal = stats.map(s => s.kcal).filter(k => k != null);
  return {
    sessions: list.length,
    // Trainingstage (Roadmap 97): verschiedene Kalendertage – freies Training + Workout am selben Tag = 1
    days: new Set(list.map(t => dayKey(t.start))).size,
    sets: stats.reduce((a, s) => a + s.sets, 0),
    volume: stats.reduce((a, s) => a + s.volume, 0),
    // nur gestartete Workouts – freie Trainings haben keine echte Dauer
    duration: list.filter(t => t.id >= 0).reduce((a, t) => a + Math.max(0, t.end - t.start), 0),
    kcal: kcal.length ? kcal.reduce((a, k) => a + k, 0) : null,
    avgRest: avgRest(stats.flatMap(s => s.rests), MIN_RESTS_PERIOD), // Roadmap 34
    restDays: avgRestDays(list.map(t => t.start)), // Roadmap 37
  };
}

/** Rückblick auf den Zeitraum `back` Zeiträume vor dem laufenden (1 = letzte Woche bzw. letzter Monat, 2 = vorletzter …) */
export function review(store, period, back = 1, now = nowMs()) {
  const start = reviewStart(period, back, now), end = reviewStart(period, back - 1, now);
  const prev = reviewStart(period, back + 1, now), earlier = reviewStart(period, back + 3, now);
  const load = relativeLoad(muscleScoreOf(regionScore(store.sets.filter(s => s.time >= start && s.time < end))));
  const usual = muscleScoreOf(regionScore(store.sets.filter(s => s.time >= earlier && s.time < start)));
  return {
    start, end,
    now: periodSummary(store, start, end),
    before: periodSummary(store, prev, start),
    records: recordEvents(store).filter(r => r.set.time >= start && r.set.time < end),
    topMuscles: Object.entries(load).filter(([, v]) => v > 0).sort((a, b) => b[1] - a[1]).slice(0, 3).map(([k]) => k),
    // in den 3 Zeiträumen davor trainiert, jetzt kaum (< 20 % des Spitzenmuskels)
    neglected: Object.keys(MUSCLES).filter(m => (usual[m] ?? 0) > 0 && (load[m] ?? 0) < 0.2),
  };
}

/** Veränderung: [Text, CSS-Klasse] oder null (wie deltaOf in Review.kt) */
function deltaOf(now, before, percent) {
  if (before <= 0 && now <= 0) return null;
  if (percent && before <= 0) return [tr('neu', 'new'), 'accent'];
  const diff = now - before;
  const n = Math.round(percent ? (diff / before) * 100 : diff);
  const text = (n > 0 ? '+' + n : n < 0 ? '−' + -n : '±0') + (percent ? ' %' : '');
  return [text, diff > 0 ? 'delta-up' : diff < 0 ? 'delta-down' : 'muted'];
}

const fmtHoursMinutes = ms => { const m = Math.floor(ms / 60000); return m >= 60 ? `${Math.floor(m / 60)} h ${m % 60}\u00A0min` : `${m}\u00A0min`; };

// e = Erklärung beim Antippen (Roadmap 84)
const stat = (label, value, delta, sub = null, e = null) => explainable(h('div', { class: 'review-stat' },
  h('b', null, value), h('small', { class: 'muted' }, label), h('small', { class: delta?.[1] ?? '' }, delta?.[0] ?? ' '),
  // unter dem Δ, damit die Δ-Zeilen der Reihe auf einer Höhe bleiben
  sub ? h('small', { class: 'muted review-sub' }, sub) : null), e);

/** Wie viele abgeschlossene Monate sich zurückblättern lassen: bis zum Monat des ersten Satzes (1–36), wie reviewMonths in Review.kt */
export function reviewMonths(store, now = nowMs()) {
  if (!store.sets.length) return 1;
  const a = new Date(Math.min(...store.sets.map(s => s.time))), b = new Date(now);
  const diff = (b.getFullYear() - a.getFullYear()) * 12 + b.getMonth() - a.getMonth();
  return Math.min(36, Math.max(1, diff));
}

/** „Oktober“, aus einem anderen Jahr „Dezember 2025“ */
function reviewMonthLabel(start, now = nowMs()) {
  const d = new Date(start);
  const opts = d.getFullYear() === new Date(now).getFullYear() ? { month: 'long' } : { month: 'long', year: 'numeric' };
  return d.toLocaleDateString(appLocale(), opts);
}

/**
 * Karte „Rückblick“ mit Umschalter Woche/Monat; bei Monat darunter wischbare Monats-Chips (letzter Monat zuerst,
 * zurück bis zum ersten Training). Nichts, solange es in beiden Zeiträumen (Woche und Monat) kein Training gibt.
 */
// ---------- „Hier steckt noch Potenzial“ (Roadmap 35, wie challengingExercises in Review.kt) ----------
export const MIN_CHALLENGE_DAYS = 3;

/** Übungen, deren Arbeitssätze (top) im Zeitraum am häufigsten unter dem Wdh.-Ziel lagen: [{ exercise, under, total, scheme }], max. 3 */
export function challengingExercises(store, start, end) {
  return store.memo(`challenging:${start}:${end}`, () => {
    const days = new Map(), under = new Map(), total = new Map(), schemes = new Map();
    const sessions = allSessions(store).filter(t => t.start >= start && t.start < end).sort((a, b) => a.start - b.start);
    for (const t of sessions) {
      const w = store.workouts.find(x => x.id === t.workoutId);
      for (const r of sessionStats(store, t).results) {
        const name = r.name;
        if (isCardio(store.groupOf(name)) || isTimed(name)) continue;
        const sets = r.sets.filter(isTop).sort((a, b) => a.time - b.time);
        if (!sets.length) continue;
        // Schema von damals (Kopie im Training, Roadmap 91); ältere Trainings ohne Kopie: aktuelles Workout
        const scheme = t.reps ? r.scheme : (w ? repSchemeFor(store, w, name) : null);
        let goals;
        if (scheme) goals = sets.map((_, i) => schemeRepsFor(scheme, i));
        else {
          const g = estimatedRepGoal(store, name, t.start);
          if (g == null) continue;
          goals = sets.map(() => g);
        }
        if (!days.has(name)) days.set(name, new Set());
        days.get(name).add(dayKey(t.start));
        total.set(name, (total.get(name) ?? 0) + sets.length);
        under.set(name, (under.get(name) ?? 0) + sets.filter((s, i) => s.reps < goals[i]).length);
        if (scheme) schemes.set(name, scheme);
      }
    }
    return [...days.keys()].filter(n => days.get(n).size >= MIN_CHALLENGE_DAYS && under.get(n) > 0)
      .map(n => ({ exercise: n, under: under.get(n), total: total.get(n), scheme: schemes.get(n) ?? null }))
      .sort((a, b) => b.under / b.total - a.under / a.total || b.under - a.under)
      .slice(0, 3);
  });
}

/** Abschnitt „🌱 Hier steckt noch Potenzial“ (antippen = Übung, Reiter Fortschritt) */
function challengeLines(r) {
  if (r.now.sessions === 0) return null;
  const list = challengingExercises(store, r.start, r.end);
  if (!list.length) return null;
  return [h('hr'), h('b', { class: 'small-title' }, tr('🌱 Hier steckt noch Potenzial', '🌱 Room to grow')),
    h('small', { class: 'muted' }, tr('Sätze unter dem Wdh.-Ziel – genau hier wächst du als Nächstes.', 'Sets below the rep goal – this is where you grow next.')),
    list.map(c => {
      const sets = plural(c.total, tr('Satz', 'set'), tr('Sätzen', 'sets')), count = c.under;
      return h('button', { class: 'challenge-row', onclick: () => openExerciseTab(c.exercise, 1) },
        h('span', { class: 'challenge-name' }, exName(c.exercise) + (c.scheme ? ' · ' + schemeShort(c.scheme) : '')),
        h('small', { class: 'muted' }, tr(`${count} von ${sets} unter dem Ziel`, `${count} of ${sets} below goal`)),
        h('progress', { class: 'xp-bar', max: c.total, value: count }), icon('chevron', 18));
    })];
}

export function reviewCard() {
  const period = nav.reviewPeriod;
  const months = reviewMonths(store);
  const back = period === 'MONTH' ? Math.min(Math.max(1, nav.reviewMonth), months) : 1;
  const r = review(store, period, back);
  const empty = x => x.now.sessions === 0 && x.before.sessions === 0;
  if (period === 'WEEK' && empty(r) && empty(review(store, 'MONTH')) && defaultReviewYear() == null) return null;
  const vs = period === 'WEEK' ? tr('ggü. Vorwoche', 'vs. week before') : tr('ggü. Vormonat', 'vs. month before');
  const recordNames = [...new Set(r.records.map(x => x.exercise))];
  return h('div', { class: 'card pad-m review-card' },
    h('div', { class: 'row' }, h('h3', { class: 'grow' }, tr('Rückblick', 'Review')),
      h('button', { id: 'review-toggle', class: 'btn text', 'aria-expanded': String(nav.reviewExpanded),
        onclick: () => update({ reviewExpanded: !nav.reviewExpanded }) },
        nav.reviewExpanded ? tr('Weniger anzeigen', 'Show less') : tr('Details', 'Details'), icon('chevron', 18))),
    h('div', { class: 'segments' },
      chip(tr('Letzte Woche', 'Last week'), period === 'WEEK', () => update({ reviewPeriod: 'WEEK' })),
      chip(tr('Monat', 'Month'), period === 'MONTH', () => update({ reviewPeriod: 'MONTH' }))),
    // Monats-Chips; der gewählte wird nach dem Neuzeichnen per data-autoscroll wieder ins Bild geholt (app.js)
    period === 'MONTH' && months > 1 ? h('div', { class: 'chips scroll-chips' },
      Array.from({ length: months }, (_, i) => i + 1).map(b => {
        const c = chip(reviewMonthLabel(reviewStart('MONTH', b)), b === back, () => update({ reviewMonth: b }));
        if (b === back && b > 1) c.dataset.autoscroll = '';
        return c;
      })) : null,
    h('small', { class: 'muted' }, `${fmtDate(r.start)} – ${fmtDate(r.end - 1)} · ${vs}`),
    r.now.sessions === 0 ? statusNotice(tr('Keine Trainingseinheiten in diesem Zeitraum.', 'No workouts in this period.'), 'calendar') : [
      (scope => h('div', { class: 'review-grid' },
        // Trainingstage nur, wenn es weniger Tage als Einheiten sind (Roadmap 97)
        stat(tr('Einheiten', 'Workouts'), String(r.now.sessions), deltaOf(r.now.sessions, r.before.sessions, false),
          r.now.days !== r.now.sessions ? (d => tr(`an ${d}`, `on ${d}`))(plural(r.now.days, tr('Tag', 'day'), tr('Tagen', 'days'))) : null, explain.sessions(scope)),
        stat(tr('Sätze', 'Sets'), String(r.now.sets), deltaOf(r.now.sets, r.before.sets, false), null, explain.sets(scope)),
        stat(tr('Volumen', 'Volume'), `${fmtVol(r.now.volume)}`, deltaOf(r.now.volume, r.before.volume, true), null, explain.volume(scope)),
        nav.reviewExpanded ? [stat(tr('Trainingszeit', 'Training time'), r.now.duration > 0 ? fmtHoursMinutes(r.now.duration) : '–',
          r.now.duration > 0 ? deltaOf(r.now.duration, r.before.duration, true) : null, null, explain.trainingTime(scope)),
        stat('🔥 kcal', r.now.kcal != null ? `~${fmtKcal(r.now.kcal)}` : '–', r.now.kcal != null ? deltaOf(r.now.kcal, r.before.kcal ?? 0, true) : null, null, explain.kcal(null, nowMs(), scope)),
        stat(tr('Rekorde', 'Records'), `🏆 ${r.records.length}`, null, null, explain.records())] : null))(period === 'WEEK' ? 'reviewWeek' : 'reviewMonth'),
      nav.reviewExpanded ? [recordNames.length ? h('div', { class: 'chips hscroll-chips' },
        recordNames.map(name => h('button', { class: 'chip', onclick: () => openExerciseTab(name, 1) },
          '🏆 ' + exName(name), icon('chevron', 16)))) : null,
      // tatsächliche Ø-Pause (Roadmap 34), neutral neben der eingestellten – lange Pausen sind für Kraft richtig
      r.now.avgRest != null ? h('p', { class: 'review-line' }, h('span', null, '⏱️'), (rest => tr(`Ø Pause ${rest} zwischen Sätzen`, `Avg rest ${rest} between sets`))(fmtDuration(r.now.avgRest)) +
        (store.restSeconds > 0 ? (s => tr(` · eingestellt ${s}`, ` · set to ${s}`))(fmtDuration(store.restSeconds * 1000)) : '')) : null,
      // Ø Ruhetage zwischen Trainings (Roadmap 37), neutral – mehr Ruhe ist nicht schlechter
      r.now.restDays != null ? h('p', { class: 'review-line' }, h('span', null, '🛌'),
        (days => tr(`Ø ${days} Ruhetage zwischen Trainings`, `Avg ${days} rest days between workouts`))(fmtW(Math.round(r.now.restDays * 10) / 10)) +
        (r.before.restDays != null ? (b => tr(` · davor Ø ${b}`, ` · before avg ${b}`))(fmtW(Math.round(r.before.restDays * 10) / 10)) : '')) : null,
      r.topMuscles.length ? h('p', { class: 'review-line' }, h('span', null, '💪'), tr('Am meisten: ', 'Most: ') + r.topMuscles.map(muscleLabel).join(', ')) : null,
      r.neglected.length ? h('p', { class: 'review-line' }, h('span', null, '💤'), tr('Kaum trainiert: ', 'Barely trained: ') + r.neglected.map(muscleLabel).join(', ')) : null,
      ] : null,
    ],
    // Ernährung (Release 1.28): auch ohne Training im Zeitraum
    nav.reviewExpanded || !r.now.sessions ? nutritionLines(period, back, r) : null,
    // Roadmap 35: wo noch Luft nach oben ist
    nav.reviewExpanded ? challengeLines(r) : null,
    // „Über dich“ und „Dein Jahr“ auch ohne Training im gewählten Zeitraum (z. B. Pause über die Feiertage → 1. Januar)
    // Über dich (Schritt 10): unabhängig vom Zeitraum
    nav.reviewExpanded ? (me => (me.length ? [h('hr'), h('b', { class: 'small-title' }, tr('Über dich', 'About you')),
      me.map(([icon, text]) => h('p', { class: 'review-line' }, h('span', null, icon), text)),
      // Trainings-Zeitfenster als Balken (Roadmap 37)
      (times => (times ? [h('small', { class: 'muted block' }, tr('Wann du trainierst (90 Tage)', 'When you train (90 days)')),
        horizontalBars(times, v => String(v))] : null))(trainingTimes())] : null))(identityLines()) : null,
    // Jahresrückblick (wrapped.js)
    yearReviewButton());
}

// ---------- Ernährung im Rückblick (Release 1.28) – wie periodNutrition in Review.kt ----------
// Nur vollständig erfasste Tage (dayBalance.counts); Woche ab 4, Monat ab 12 solcher Tage; neutral ohne Farben.

export function periodNutrition(start, end) {
  const today = dayKey(nowMs());
  const days = [...new Set(store.foodLog.filter(e => e.time >= start && e.time < end).map(e => dayKey(e.time)))]
    .map(d => dayBalance(d, today)).filter(b => b?.counts);
  if (!days.length) return null;
  const avg = f => days.reduce((a, b) => a + f(b), 0) / days.length;
  const eaten = avg(b => b.eaten), burned = avg(b => b.burned);
  return { days: days.length, eaten, burned, protein: avg(b => b.protein), balance: (eaten - burned) * days.length };
}
const minNutritionDays = period => (period === 'WEEK' ? 4 : 12);

function nutritionLines(period, back, r) {
  const n = periodNutrition(r.start, r.end);
  if (!n || n.days < minNutritionDays(period)) return null;
  const b = periodNutrition(reviewStart(period, back + 1), r.start);
  const before = b && b.days >= minNutritionDays(period) ? b : null;
  const eaten = fmtKcal(n.eaten), burned = fmtKcal(n.burned), days = plural(n.days, tr('Tag', 'day'), tr('Tage', 'days'));
  const bal = fmtSignedKcal(n.balance), kg = fmtSignedKg(n.balance / KCAL_PER_KG), protein = fmtProtein(n.protein);
  return [
    h('p', { class: 'review-line' }, h('span', null, '🍽'), tr(`Ø ${eaten} kcal gegessen · Ø ${burned} verbraucht (${days} erfasst)`, `Avg ${eaten} kcal eaten · avg ${burned} burned (${days} logged)`) +
      (before ? (x => tr(` · davor Ø ${x}`, ` · before avg ${x}`))(fmtKcal(before.eaten)) : '')),
    h('p', { class: 'review-line' }, h('span', null, '⚖️'), tr(`Bilanz ${bal} kcal ≈ ${kg} · Ø ${protein} g Eiweiß`, `Balance ${bal} kcal ≈ ${kg} · avg ${protein} g protein`)),
  ];
}

// ---------- „Über dich“ (Roadmap Schritt 10) – wie identityLines in Review.kt ----------

/** Zeilen [Symbol, Text] für „Über dich“; leer, solange es zu wenig Daten gibt. */
export function identityLines(now = nowMs()) {
  const out = [];
  const sessions = allSessions(store);
  if (sessions.length < 3) return out;
  // Wochenziel in den letzten (bis zu) 10 abgeschlossenen Wochen seit dem ersten Training
  const first = startOfWeek(Math.min(...sessions.map(t => t.start)));
  // Pausen-Wochen (pause.js) zählen nur mit, wenn das Ziel trotzdem geschafft wurde
  const perWeek = new Map();
  for (const t of goalSessions(store)) perWeek.set(startOfWeek(t.start), (perWeek.get(startOfWeek(t.start)) ?? 0) + 1); // ohne reine Dehn-Einheiten
  const paused = pauseWeeks(store, now);
  const weeks = [];
  for (let w = startOfWeek(addDays(startOfWeek(now), -7)); w >= first && weeks.length < 10; w = startOfWeek(addDays(w, -7)))
    if (!paused.has(w) || (perWeek.get(w) ?? 0) >= store.weeklyGoal) weeks.push(w);
  if (weeks.length >= 4) {
    const hit = weeks.filter(w => (perWeek.get(w) ?? 0) >= store.weeklyGoal).length;
    if (hit * 10 >= weeks.length * 6) out.push(['✅', tr(`${hit} von ${weeks.length} Wochen Ziel geschafft – das ist Routine`, `${hit} of ${weeks.length} weeks on target – that's a habit`)]);
    else if (hit * 10 >= weeks.length * 3) out.push(['✅', tr(`${hit} von ${weeks.length} Wochen Ziel geschafft – du bleibst dran`, `${hit} of ${weeks.length} weeks on target – you're sticking with it`)]);
  }
  const since = now - 90 * 86_400_000;
  const recent = store.sets.filter(s => isWork(s) && s.time >= since);
  const top = (items, key) => { const m = new Map(); for (const x of items) m.set(key(x), (m.get(key(x)) ?? 0) + 1); return [...m.entries()].sort((a, b) => b[1] - a[1]); };
  // Lieblingsübung: die meisten Sätze
  const fav = top(recent, s => s.exercise)[0];
  if (fav && fav[1] >= 5) out.push(['❤️', (sets => tr(`Lieblingsübung: ${exName(fav[0])} · ${sets}`, `Favourite exercise: ${exName(fav[0])} · ${sets}`))(plural(fav[1], tr('Satz', 'set'), tr('Sätze', 'sets')))]);
  // Typische Trainingszeit + Lieblings-Wochentag
  const starts = sessions.filter(t => t.start >= since).map(t => t.start);
  if (starts.length >= 3) {
    const bucket = t => [tr('morgens', 'in the morning'), tr('mittags', 'around midday'), tr('nachmittags', 'in the afternoon'),
      tr('abends', 'in the evening'), tr('spätabends', 'late at night')][timeSlot(t)];
    const time = top(starts, bucket)[0][0];
    const [day, n] = top(starts, weekdayOf)[0];
    const dayText = n * 10 >= starts.length * 3 ? tr(`, am liebsten ${weekdayPlural(day)}`, `, mostly on ${weekdayPlural(day)}`) : '';
    out.push(['🕐', tr(`Du trainierst meist ${time}${dayText}`, `You usually train ${time}${dayText}`)]);
  }
  // Stärkste Muskelgruppe (ohne Cardio/Sonstige)
  const g = top(recent.filter(s => !['CARDIO', 'SONSTIGE', 'DEHNEN'].includes(store.groupOf(s.exercise))), s => store.groupOf(s.exercise))[0];
  if (g && g[1] >= 5) out.push(['💪', tr(`Deine Stärke: ${groupLabel(g[0])}`, `Your strength: ${groupLabel(g[0])}`)]);
  return out;
}

// ---------- Trainings-Zeitfenster (Roadmap 37, wie timeSlot/trainingTimes in Review.kt) ----------
/** 0 morgens (bis 10 Uhr) · 1 mittags (11–14) · 2 nachmittags (15–17) · 3 abends (18–20) · 4 spätabends */
export function timeSlot(t) {
  const hr = new Date(t).getHours();
  return hr <= 10 ? 0 : hr <= 14 ? 1 : hr <= 17 ? 2 : hr <= 20 ? 3 : 4;
}

/** [[Label, Anzahl], …] der letzten 90 Tage je Tageszeit (alle 5), null unter 3 Trainings */
export function trainingTimes(now = nowMs()) {
  const since = now - 90 * 86400000;
  const starts = allSessions(store).filter(t => t.start >= since).map(t => t.start);
  if (starts.length < 3) return null;
  const counts = [0, 0, 0, 0, 0];
  for (const s of starts) counts[timeSlot(s)]++;
  const labels = [tr('🌅 Morgens', '🌅 Morning'), tr('☀️ Mittags', '☀️ Midday'), tr('🌤 Nachmittags', '🌤 Afternoon'), tr('🌆 Abends', '🌆 Evening'), tr('🌙 Spätabends', '🌙 Late')];
  return labels.map((l, i) => [l, counts[i]]);
}
