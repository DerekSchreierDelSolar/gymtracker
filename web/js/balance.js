// Bilanz & Gewichtstrend – entspricht Balance.kt.
// Bilanz eines Tages = gegessen − geschätzter Verbrauch (Grundumsatz × 1,4 + aktive kcal der Trainings des Tages, activeKcal).
// Nur Tage mit Einträgen zählen; heute läuft noch → nicht in der Summe; unter der Hälfte des Verbrauchs = unvollständig
// erfasst (partial), zählt auch nicht. 7.700 kcal ≈ 1 kg. Zielvorschlag (nutrition.js) nutzt denselben Verbrauch.
// Trend = zeitabhängig geglättetes Gewicht (10 % pro Tag), Tempo = Regressionsgerade der Messungen der letzten 3 Wochen.

import { nowMs } from './core.js';
import { store } from './store.js';
import { tr, fmtKcal, fmtKg, fmtDate, fmtShortDate, plural, dayKey } from './core.js';
import { h, iconBtn, dialog, muted } from './ui.js';
import { openDialog, closeDialog } from './nav.js';
import { allSessions, activeKcal, bmrKcalPerDay, weekdayOf, weekdayShort } from './stats.js';
import { goalProgress } from './goals.js';
import { dayEntries, totalsOf, timeForDay, shiftDay } from './nutrition.js';

export const KCAL_PER_KG = 7700;
export const ACTIVITY_FACTOR = 1.4;
const MIN_LOGGED_SHARE = 0.5; // darunter gilt ein Tag als unvollständig erfasst
const TREND_ALPHA = 0.1;
const DAY = 86400000;

/** Geschätzter Verbrauch an einem Tag (null ohne Körpergewicht) */
function burnedOn(day) {
  const t = timeForDay(day);
  const kg = store.weightAt(t);
  if (kg == null) return null;
  const bmr = bmrKcalPerDay(store.profile, kg, t) ?? 22 * kg;
  const training = allSessions(store).filter(s => dayKey(s.start) === day).reduce((a, s) => a + (activeKcal(store, s) ?? 0), 0);
  return bmr * ACTIVITY_FACTOR + training;
}

/** Ø aktive Trainings-kcal pro Tag der letzten 4 Wochen (Zielvorschlag, wie avgTrainingKcalPerDay) */
export function avgTrainingKcalPerDay() {
  const since = nowMs() - 28 * DAY;
  return allSessions(store).filter(s => s.start >= since).reduce((a, s) => a + (activeKcal(store, s) ?? 0), 0) / 28;
}

/** Die letzten `days` Tage (heute zuerst) mit Einträgen und bekanntem Verbrauch: { day, eaten, burned, today, diff, partial, counts } */
export function recentBalances(days = 7) {
  const today = dayKey(nowMs());
  const out = [];
  for (let i = 0; i < days; i++) {
    const day = shiftDay(today, -i);
    const entries = dayEntries(day);
    if (!entries.length) continue;
    const burned = burnedOn(day);
    if (burned == null) continue;
    const eaten = totalsOf(entries).kcal;
    const isToday = day === today, partial = !isToday && eaten < burned * MIN_LOGGED_SHARE;
    out.push({ day, eaten, burned, today: isToday, diff: eaten - burned, partial, counts: !isToday && !partial });
  }
  return out;
}

/** Geglätteter Trend, Tempo (kg/Woche), Ziel + Prognose, letzte Messung – wie weightTrend in Balance.kt */
export function weightTrend() {
  const weights = store.weights;
  if (weights.length < 2) return null;
  // ein Wert pro Tag (letzter Eintrag); n Tage Abstand → neue Messung zählt mit 1 − 0,9^n
  const daily = [...new Map(weights.map(w => [dayKey(w.time), w])).values()];
  let trend = daily[0].kg, prev = daily[0].time;
  for (const w of daily.slice(1)) {
    const gap = Math.max(1, (w.time - prev) / DAY);
    trend += (1 - Math.pow(1 - TREND_ALPHA, gap)) * (w.kg - trend);
    prev = w.time;
  }
  // Tempo: Regressionsgerade der Messungen der 21 Tage bis zur letzten Messung (mind. 3 über mind. 7 Tage)
  const last = weights.at(-1).time;
  const recent = weights.filter(w => w.time >= last - 21 * DAY);
  let perWeek = null;
  if (recent.length >= 3 && (last - recent[0].time) / DAY >= 7) {
    const xs = recent.map(w => (w.time - last) / DAY), ys = recent.map(w => w.kg);
    const mx = xs.reduce((a, b) => a + b) / xs.length, my = ys.reduce((a, b) => a + b) / ys.length;
    const sxx = xs.reduce((a, x) => a + (x - mx) ** 2, 0);
    if (sxx > 0) perWeek = xs.reduce((a, x, i) => a + (x - mx) * (ys[i] - my), 0) / sxx * 7;
  }
  const goal = store.goals.find(g => g.type === 'BODYWEIGHT' && goalProgress(g).reachedAt == null);
  const target = goal?.target ?? null;
  let eta = null;
  if (target != null && perWeek != null && Math.abs(perWeek) >= 0.05 && (target - trend) / perWeek > 0) {
    const daysLeft = (target - trend) / perWeek * 7;
    if (daysLeft < 3 * 365) eta = nowMs() + daysLeft * DAY;
  }
  return { trend, perWeek, target, eta, lastWeighed: last };
}

/** „−2.800“ mit Vorzeichen (Minus = Defizit) */
export const fmtSignedKcal = v => (v > 0.5 ? '+' : v < -0.5 ? '−' : '') + fmtKcal(Math.abs(v));
/** „−0,4 kg“ – erst runden, dann das Vorzeichen (sonst „−0 kg“) */
export function fmtSignedKg(kg) {
  const r = Math.round(Math.abs(kg) * 10) / 10;
  return (r === 0 ? '±' : kg > 0 ? '+' : '−') + fmtKg(r);
}

/** Zeile für die Startseiten-Karte (null ohne abgeschlossenen erfassten Tag) */
export function balanceLine() {
  const done = recentBalances().filter(b => b.counts);
  if (!done.length) return null;
  const sum = done.reduce((a, b) => a + b.diff, 0);
  return h('small', { class: sum < 0 ? 'deficit' : 'surplus' },
    tr(`⚖️ Letzte 7 Tage: ${fmtSignedKcal(sum)} kcal ≈ ${fmtSignedKg(sum / KCAL_PER_KG)}`, `⚖️ Last 7 days: ${fmtSignedKcal(sum)} kcal ≈ ${fmtSignedKg(sum / KCAL_PER_KG)}`));
}

function infoDialog() {
  openDialog(() => dialog(tr('Wie wird gerechnet?', 'How is this calculated?'),
    h('p', { class: 'pre-line' }, tr(
      'Verbrauch pro Tag ≈ Grundumsatz × 1,4 (Alltag) + kcal deiner Trainings an dem Tag (ohne den Grundumsatz, der während des Trainings ohnehin anfällt). Der Grundumsatz kommt aus deinem Profil (Einstellungen) und Gewicht, ohne Profil grob 22 kcal pro kg. Es zählen nur Tage, an denen du Essen eingetragen hast – und nur, wenn es mindestens die Hälfte des Verbrauchs ist (sonst fehlt vermutlich etwas). Heute läuft noch und zählt erst morgen mit. 7.700 kcal ≈ 1 kg Körperfett.\n\nDer Gewichtstrend glättet dein Gewicht (Wasser, Salz und Verdauung lassen es täglich um 1–2 kg schwanken). Das Tempo kommt aus deinen Messungen der letzten 3 Wochen. Alles sind Schätzungen – der Trend über Wochen ist das, was zählt.',
      'Daily expenditure ≈ basal metabolic rate × 1.4 (daily life) + calories from your workouts that day (without the basal rate you burn during the workout anyway). The metabolic rate comes from your profile (settings) and weight, roughly 22 kcal per kg without a profile. Only days with logged food count – and only if it is at least half of the expenditure (otherwise something is probably missing). Today is still ongoing and counts from tomorrow. 7,700 kcal ≈ 1 kg of body fat.\n\nThe weight trend smooths your weight (water, salt and digestion make it vary by 1–2 kg a day). The pace comes from your weigh-ins of the last 3 weeks. All of this is an estimate – the trend over weeks is what matters.')),
    [{ label: 'OK', onClick: closeDialog }], closeDialog));
}

/** Karte „⚖️ Bilanz & Trend“ im Tab Körper (wie BalanceCard); null, wenn es noch nichts zu zeigen gibt */
export function balanceCard() {
  const balances = recentBalances();
  const trend = weightTrend();
  if (!balances.length && !trend) return null;
  const done = balances.filter(b => b.counts);
  const sum = done.reduce((a, b) => a + b.diff, 0);
  const daysText = plural(done.length, tr('Tag', 'day'), tr('Tage', 'days'));
  const kgR = Math.round((trend?.trend ?? 0) * 10) / 10;
  return h('div', { class: 'card pad-m balance-card' },
    h('div', { class: 'row' }, h('h3', { class: 'grow' }, tr('⚖️ Bilanz & Trend', '⚖️ Balance & trend')),
      iconBtn('info', infoDialog, { label: tr('Erklärung', 'Explanation'), cls: 'info-btn accent' })),
    done.length ? [
      h('small', { class: 'muted' }, tr(`Letzte 7 Tage (${daysText} erfasst)`, `Last 7 days (${daysText} logged)`)),
      h('div', { class: 'balance-sum' }, h('b', { class: sum < 0 ? 'deficit' : 'surplus' }, `${fmtSignedKcal(sum)} kcal`),
        h('span', null, '≈ ' + fmtSignedKg(sum / KCAL_PER_KG))),
    ] : null,
    balances.map(b => h('div', { class: 'balance-row' },
      h('span', { class: 'balance-day' }, b.today ? tr('Heute', 'Today') : weekdayShort(weekdayOf(timeForDay(b.day))) + ' ' + fmtShortDate(timeForDay(b.day))),
      h('small', { class: 'muted grow' }, `${fmtKcal(b.eaten)} / ${fmtKcal(b.burned)}`),
      h('b', { class: b.today || b.partial ? 'muted' : b.diff < 0 ? 'deficit' : 'surplus' },
        b.today ? tr('läuft', 'ongoing') : b.partial ? tr('unvollständig?', 'incomplete?') : fmtSignedKcal(b.diff)))),
    balances.some(b => b.partial) ? muted(tr('„unvollständig?“ = weniger als die Hälfte des Verbrauchs eingetragen – zählt nicht mit.',
      '“incomplete?” = less than half of the expenditure logged – not counted.'), 'small') : null,
    balances.length ? null : muted(tr('Trag dein Essen ein – dann siehst du hier, ob du im Defizit bist.', 'Log your food – then you\'ll see here whether you\'re in a deficit.'), 'small'),
    trend ? [
      h('hr', { class: 'card-divider' }),
      h('p', { class: 'balance-trend' }, tr(`📉 Gewichtstrend: ${fmtKg(kgR)}`, `📉 Weight trend: ${fmtKg(kgR)}`) +
        (trend.perWeek != null ? tr(` · ${fmtSignedKg(trend.perWeek)} pro Woche`, ` · ${fmtSignedKg(trend.perWeek)} per week`) : '')),
      trend.perWeek == null ? muted(tr('Für das Tempo braucht es mindestens 3 Messungen über eine Woche.', 'The pace needs at least 3 weigh-ins over one week.'), 'small') : null,
      nowMs() - trend.lastWeighed > 7 * DAY ? muted(tr(`Zuletzt gewogen am ${fmtDate(trend.lastWeighed)} – am besten 2–3× pro Woche morgens wiegen.`,
        `Last weighed on ${fmtDate(trend.lastWeighed)} – ideally weigh yourself 2–3 times a week in the morning.`), 'small') : null,
      trend.target != null ? h('small', { class: 'accent' }, trend.eta != null
        ? tr(`🎯 ${fmtKg(trend.target)} etwa am ${fmtDate(trend.eta)} – bei diesem Tempo`, `🎯 ${fmtKg(trend.target)} around ${fmtDate(trend.eta)} – at this pace`)
        : tr(`🎯 Ziel ${fmtKg(trend.target)} – für eine Prognose muss der Trend in diese Richtung zeigen.`, `🎯 Goal ${fmtKg(trend.target)} – a forecast needs the trend to head that way.`)) : null,
    ] : null);
}
