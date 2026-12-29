// Bilanz & Gewichtstrend – entspricht Balance.kt.
// Bilanz eines Tages = gegessen − geschätzter Verbrauch (Grundumsatz × 1,4 + aktive kcal der Trainings des Tages, activeKcal).
// Nur Tage mit Einträgen zählen; heute läuft noch → nicht in der Summe; unter der Hälfte des Verbrauchs = unvollständig
// erfasst (partial), zählt auch nicht. 7.700 kcal ≈ 1 kg. Zielvorschlag (nutrition.js) nutzt denselben Verbrauch.
// Trend = zeitabhängig geglättetes Gewicht (10 % pro Tag), Tempo = Regressionsgerade der Messungen der letzten 3 Wochen.

import { nowMs } from './core.js';
import { store } from './store.js';
import { tr, fmtKcal, fmtKg, fmtDate, fmtShortDate, plural, dayKey } from './core.js';
import { h, iconBtn, dialog, muted, undoToast } from './ui.js';
import { rerender } from './nav.js';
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

/** Bilanz eines Tages { day, eaten, burned, protein, today, diff, partial, counts } (null ohne Einträge oder Gewicht) */
export function dayBalance(day, today = dayKey(nowMs())) {
  const entries = dayEntries(day);
  if (!entries.length) return null;
  const burned = burnedOn(day);
  if (burned == null) return null;
  const { kcal: eaten, protein } = totalsOf(entries);
  const isToday = day === today, partial = !isToday && eaten < burned * MIN_LOGGED_SHARE;
  return { day, eaten, burned, protein, today: isToday, diff: eaten - burned, partial, counts: !isToday && !partial };
}

/** Die letzten `days` Tage (heute zuerst) mit Einträgen und bekanntem Verbrauch */
export function recentBalances(days = 7) {
  const today = dayKey(nowMs());
  const out = [];
  for (let i = 0; i < days; i++) {
    const b = dayBalance(shiftDay(today, -i), today);
    if (b) out.push(b);
  }
  return out;
}

// ---------- Gemessener Verbrauch (Release 1.28) – wie measuredBurn in Balance.kt ----------
// Ø gegessen − Gewichtsänderung (Regressionsgerade) × 7.700 ÷ Tage; Fenster = letzte 28 abgeschlossene Tage ab dem ersten Eintrag,
// mind. 14 vollständig erfasste Tage (≥ 80 % des Fensters), mind. 3 Messungen über 10 Tage; auf 70–140 % der Formel begrenzt,
// gemischt mit der Formel (Gewicht = erfasste Tage ÷ 28, mind. 0,5).
const BURN_WINDOW_DAYS = 28, BURN_MIN_DAYS = 14, BURN_MIN_COVERAGE = 0.8, BURN_MIN_WEIGH_SPAN = 10;
const avg = xs => xs.reduce((a, b) => a + b, 0) / xs.length;

/** { status: 'OK'|'NEED_DAYS'|'GAPS'|'NEED_WEIGHT', kcal, formula, days, logged, missing, eaten, kgPerWeek } oder null */
export function measuredBurn() {
  return store.memo('measuredBurn', () => {
    const today = dayKey(nowMs());
    if (!store.foodLog.length) return null;
    const firstLog = Math.min(...store.foodLog.map(e => dayKey(e.time)));
    const window = [];
    for (let i = 1; i <= BURN_WINDOW_DAYS; i++) { const d = shiftDay(today, -i); if (d >= firstLog) window.push(d); }
    const counted = window.map(d => dayBalance(d, today)).filter(b => b?.counts);
    const formula = counted.length ? avg(counted.map(b => b.burned)) : burnedOn(shiftDay(today, -1));
    if (formula == null) return null;
    const eaten = counted.length ? avg(counted.map(b => b.eaten)) : 0;
    const result = (status, kcal = null, kgPerWeek = null) => ({ status, kcal, formula, days: window.length, logged: counted.length,
      missing: Math.max(0, BURN_MIN_DAYS - counted.length), eaten, kgPerWeek });
    if (counted.length < BURN_MIN_DAYS) return result('NEED_DAYS');
    if (counted.length < window.length * BURN_MIN_COVERAGE) return result('GAPS');
    const from = timeForDay(window.at(-1)) - 12 * 3600000; // Beginn des ersten Fenstertags
    const ws = store.weights.filter(w => w.time >= from);
    if (ws.length < 3 || ws.at(-1).time - ws[0].time < BURN_MIN_WEIGH_SPAN * DAY) return result('NEED_WEIGHT');
    const xs = ws.map(w => (w.time - from) / DAY), ys = ws.map(w => w.kg);
    const mx = avg(xs), my = avg(ys);
    const sxx = xs.reduce((a, x) => a + (x - mx) ** 2, 0);
    const slope = sxx > 0 ? xs.reduce((a, x, i) => a + (x - mx) * (ys[i] - my), 0) / sxx : 0; // kg pro Tag
    const measured = Math.min(formula * 1.4, Math.max(formula * 0.7, eaten - slope * KCAL_PER_KG));
    const w = Math.min(1, Math.max(0.5, counted.length / BURN_WINDOW_DAYS));
    return result('OK', w * measured + (1 - w) * formula, slope * 7);
  });
}

/** Ziel-kcal aus einem Verbrauch: −500; offenes Gewichtsziel über dem Trend → +250 (wie kcalGoalFor) */
export function gainGoal() {
  const t = weightTrend();
  return t?.target != null && t.target > t.trend;
}
export const kcalGoalFor = burn => Math.max(1200, Math.round((burn + (gainGoal() ? 250 : -500)) / 50) * 50);

/** Vorschlag fürs kcal-Ziel (wie goalAdjustment): nur mit Ziel + gemessenem Verbrauch, Abstand > 100, Schritt ±150 */
export function goalAdjustment() {
  const current = store.nutritionGoal.kcal;
  if (current <= 0) return null;
  const mb = measuredBurn();
  if (mb?.status !== 'OK') return null;
  const diff = kcalGoalFor(mb.kcal) - current;
  if (Math.abs(diff) <= 100) return null;
  return Math.round((current + Math.max(-150, Math.min(150, diff))) / 10) * 10;
}

// höchstens einmal pro Woche (gerätegebunden, nicht im Export)
const HINT_KEY = 'gym_goal_hint';
const hintDue = () => nowMs() - Number(localStorage.getItem(HINT_KEY) || 0) >= 7 * DAY;
const markHint = () => { try { localStorage.setItem(HINT_KEY, String(nowMs())); } catch { /* voll – egal */ } };

/** „🔥 Dein Verbrauch“ + ggf. Vorschlag fürs Tagesziel (wie MeasuredBurnSection) */
function measuredBurnSection() {
  const mb = measuredBurn();
  if (!mb) return null;
  const formula = fmtKcal(mb.formula);
  const missing = plural(mb.missing, tr('Tag', 'day'), tr('Tage', 'days'));
  const next = goalAdjustment();
  return [
    h('hr', { class: 'card-divider' }),
    mb.status === 'OK' ? [
      h('p', { class: 'balance-trend' }, (k => tr(`🔥 Dein Verbrauch (gemessen): ≈ ${k} kcal pro Tag`, `🔥 Your expenditure (measured): ≈ ${k} kcal per day`))(fmtKcal(mb.kcal))),
      muted((d => tr(`Formel: ${formula} kcal · aus ${d} Essen + Gewichtstrend`, `Formula: ${formula} kcal · from ${d} of food + weight trend`))(plural(mb.logged, tr('Tag', 'day'), tr('Tagen', 'days'))), 'small'),
    ] : [
      h('p', { class: 'balance-trend' }, tr('🔥 Gemessener Verbrauch – bald', '🔥 Measured expenditure – soon')),
      muted(mb.status === 'NEED_DAYS'
        ? tr(`Noch ${missing} vollständig erfassen – dann rechnet die App aus Essen und Gewicht deinen echten Verbrauch aus (bisher Formel: ${formula} kcal).`,
          `Log ${missing} more in full – then the app works out your real expenditure from food and weight (formula so far: ${formula} kcal).`)
        : mb.status === 'GAPS'
          ? tr(`In den letzten 4 Wochen fehlen zu viele Tage – trag möglichst jeden Tag alles ein (bisher Formel: ${formula} kcal).`,
            `Too many days are missing in the last 4 weeks – try to log everything every day (formula so far: ${formula} kcal).`)
          : tr(`Wieg dich dafür mindestens 3× über 10 Tage (bisher Formel: ${formula} kcal).`,
            `For this, weigh yourself at least 3 times over 10 days (formula so far: ${formula} kcal).`), 'small'),
    ],
    next != null && hintDue() ? (() => {
      const from = fmtKcal(store.nutritionGoal.kcal), to = fmtKcal(next);
      return h('div', { class: 'goal-hint' },
        h('b', null, tr(`🎯 Tagesziel anpassen: ${from} → ${to} kcal?`, `🎯 Adjust daily goal: ${from} → ${to} kcal?`)),
        h('small', null, tr('Passt zu deinem gemessenen Verbrauch (in Schritten von höchstens 150 kcal pro Woche).',
          'Matches your measured expenditure (in steps of at most 150 kcal per week).')),
        h('div', { class: 'row end' },
          h('button', { class: 'btn text', onclick: () => { markHint(); rerender(); } }, tr('Später', 'Later')),
          h('button', { class: 'btn text', onclick: () => {
            const old = { ...store.nutritionGoal };
            markHint();
            store.changeNutritionGoal({ ...old, kcal: next });
            undoToast(tr(`Tagesziel: ${to} kcal`, `Daily goal: ${to} kcal`), () => store.changeNutritionGoal(old));
          } }, tr('Übernehmen', 'Apply'))));
    })() : null,
  ];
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
const tone = diff => Math.abs(diff) < 0.5 ? '' : diff < 0 ? 'deficit' : 'surplus';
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
  return h('small', { class: tone(sum) },
    tr(`⚖️ Letzte 7 Tage: ${fmtSignedKcal(sum)} kcal ≈ ${fmtSignedKg(sum / KCAL_PER_KG)}`, `⚖️ Last 7 days: ${fmtSignedKcal(sum)} kcal ≈ ${fmtSignedKg(sum / KCAL_PER_KG)}`));
}

function infoDialog() {
  openDialog(() => dialog(tr('Wie wird gerechnet?', 'How is this calculated?'),
    h('p', { class: 'pre-line' }, tr(
      'Gemessener Verbrauch: Nach 14 vollständig erfassten Tagen (in den letzten 4 Wochen, höchstens jeder fünfte Tag fehlt) und mindestens 3 Wiegungen über 10 Tage rechnet die App zurück: Ø gegessen − Gewichtsänderung × 7.700 kcal. Das ist genauer als jede Formel, weil es deinen echten Alltag enthält. Anfangs wird er mit der Formel gemischt, nach 4 Wochen zählt nur noch die Messung.\n\n',
      'Measured expenditure: after 14 fully logged days (within the last 4 weeks, at most every fifth day missing) and at least 3 weigh-ins over 10 days, the app calculates backwards: average eaten − weight change × 7,700 kcal. This is more accurate than any formula because it reflects your real daily life. At first it is blended with the formula; after 4 weeks only the measurement counts.\n\n') + tr(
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
  const peak = Math.max(1, ...done.map(b => Math.abs(b.diff)));
  return h('div', { class: 'card pad-m balance-card' },
    h('div', { class: 'row' }, h('h3', { class: 'grow' }, tr('⚖️ Bilanz & Trend', '⚖️ Balance & trend')),
      iconBtn('info', infoDialog, { label: tr('Erklärung', 'Explanation'), cls: 'info-btn accent' })),
    done.length ? h('div', { class: 'balance-total' },
      h('small', { class: 'muted' }, tr(`Letzte 7 Tage (${daysText} erfasst)`, `Last 7 days (${daysText} logged)`)),
      h('div', { class: 'balance-sum' }, h('b', { class: tone(sum) }, `${fmtSignedKcal(sum)} kcal`),
        h('span', null, '≈ ' + fmtSignedKg(sum / KCAL_PER_KG))),
    ) : null,
    balances.length ? muted(tr('Gegessen / Verbrauch (kcal)', 'Eaten / burned (kcal)'), 'small') : null,
    balances.map(b => h('div', { class: 'balance-row' },
      h('span', { class: 'balance-day' }, b.today ? tr('Heute', 'Today') : weekdayShort(weekdayOf(timeForDay(b.day))) + ' ' + fmtShortDate(timeForDay(b.day))),
      h('small', { class: 'muted grow' }, `${fmtKcal(b.eaten)} / ${fmtKcal(b.burned)}`),
      h('b', { class: b.counts ? tone(b.diff) : 'muted' },
        b.today ? tr('läuft', 'ongoing') : b.partial ? tr('unvollständig?', 'incomplete?') : fmtSignedKcal(b.diff)),
      b.counts ? h('div', { class: 'balance-track', 'aria-hidden': 'true' },
        h('span', { class: tone(b.diff), style: (b.diff < 0 ? 'right' : 'left') + ':50%;width:' + Math.abs(b.diff) / peak * 50 + '%' })) : null)),
    balances.some(b => b.partial) ? muted(tr('„unvollständig?“ = weniger als die Hälfte des Verbrauchs eingetragen – zählt nicht mit.',
      '“incomplete?” = less than half of the expenditure logged – not counted.'), 'small') : null,
    balances.length ? null : muted(tr('Trag dein Essen ein – dann siehst du hier, ob du im Defizit bist.', 'Log your food – then you\'ll see here whether you\'re in a deficit.'), 'small'),
    measuredBurnSection(),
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
