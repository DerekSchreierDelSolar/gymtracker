// Ernährung – entspricht Nutrition.kt + NutritionScreens.kt.
// Lebensmittel (Nährwerte pro 100 g) → Mahlzeit-Vorlagen (Zutaten + Gramm) → Tagebuch-Einträge mit KOPIE der Nährwerte.
// Karte „Ernährung“ oben im Tab Körper (nav.nutritionDay), Bildschirm „Hinzufügen“ (nav.foodSlot), Vorlage bearbeiten (nav.mealEdit),
// kompakte Karte auf der Startseite.

import { nowMs } from './core.js';
import { store, MEAL_SLOTS, NUTRITION_LIMITS as L, FOOD_CATEGORIES } from './store.js';
import { tr, fmtW, fmtKcal, fmtDate, fmtDateTime, plural, parseNum, dayKey, appLocale } from './core.js';
import { statusNotice, h, ring, icon, iconBtn, chip, dialog, textField, muted, undoToast, toast } from './ui.js';
import { nav, go, update, rerender, openDialog, closeDialog, goBack } from './nav.js';
import { screen } from './layout.js';
import { bmrKcalPerDay } from './stats.js';
import { offSearch, offByBarcode, offDisplayName, offErrorText } from './off.js';
import { balanceLine, avgTrainingKcalPerDay, ACTIVITY_FACTOR, measuredBurn, kcalGoalFor, gainGoal } from './balance.js';

// ---------- Modell / Berechnungen (wie Nutrition.kt) ----------

const SLOT_TEXT = {
  BREAKFAST: ['🍳', 'Frühstück', 'Breakfast'],
  LUNCH: ['🍝', 'Mittagessen', 'Lunch'],
  DINNER: ['🍲', 'Abendessen', 'Dinner'],
  SNACK: ['🍎', 'Snacks', 'Snacks'],
};
const slotLabel = s => tr(SLOT_TEXT[s][1], SLOT_TEXT[s][2]);
const slotFull = s => `${SLOT_TEXT[s][0]} ${slotLabel(s)}`;

/** Tag (dayKey) → Zeitpunkt für neue Einträge: heute = jetzt, sonst 12:00 Ortszeit */
export function timeForDay(day) {
  if (day === dayKey(nowMs())) return nowMs();
  return new Date(Math.floor(day / 10000), Math.floor(day / 100) % 100 - 1, day % 100, 12).getTime();
}
export const shiftDay = (day, n) => { const d = new Date(timeForDay(day)); d.setDate(d.getDate() + n); return dayKey(d.getTime()); };

export const dayEntries = day => store.foodLog.filter(e => dayKey(e.time) === day);
export const totalsOf = list => list.reduce((a, e) => ({ kcal: a.kcal + e.kcal, protein: a.protein + e.protein }), { kcal: 0, protein: 0 });
const kcalFor = (f, g) => f.kcal * g / 100;
const proteinFor = (f, g) => f.protein * g / 100;
export function mealTotals(items) {
  return items.reduce((a, it) => {
    const f = store.food(it.food);
    return f ? { kcal: a.kcal + kcalFor(f, it.grams), protein: a.protein + proteinFor(f, it.grams) } : a;
  }, { kcal: 0, protein: 0 });
}

/**
 * Vorschlag für Tagesziele (wie suggestedNutritionGoal): Eiweiß 1,8 g/kg, kcal = Verbrauch wie in der Bilanz
 * (Grundumsatz × 1,4 + Ø aktive Trainings-kcal pro Tag der letzten 4 Wochen) − 500
 */
function suggestedGoal() {
  const kg = store.weights.at(-1)?.kg;
  if (kg == null) return null;
  const bmr = bmrKcalPerDay(store.profile, kg, nowMs()) ?? 22 * kg;
  // gemessener Verbrauch (balance.js), sobald genug Daten da sind, sonst die Formel
  const mb = measuredBurn();
  const burn = mb?.status === 'OK' ? mb.kcal : bmr * ACTIVITY_FACTOR + avgTrainingKcalPerDay();
  return { kcal: kcalGoalFor(burn), protein: Math.round(kg * 1.8 / 5) * 5 };
}

/** Menge ändern: Nährwerte im Verhältnis (wie FoodEntry.withGrams/withFactor) */
const withGrams = (e, g) => ({ ...e, grams: g, kcal: e.kcal * g / e.grams, protein: e.protein * g / e.grams });
const withFactor = (e, f) => ({ ...e, factor: f, kcal: e.kcal * f / e.factor, protein: e.protein * f / e.factor });

export const fmtProtein = p => (p < 10 ? fmtW(Math.round(p * 10) / 10) : fmtKcal(p));
export function fmtNutrients(kcal, protein) {
  const k = fmtKcal(kcal), p = fmtProtein(protein);
  return tr(`${k} kcal · ${p} g Eiweiß`, `${k} kcal · ${p} g protein`);
}
const entryAmount = e => (e.grams != null ? `${fmtW(e.grams)} g` : e.factor != null ? fmtFactor(e.factor) : '');

// ---------- Menge einer Vorlage als Bruch (wie factorFraction/fmtFactor in Nutrition.kt) ----------
const MAX_PARTS = 16; // Vorlagen teilen: höchstens in so viele Stücke (z. B. ein Kuchen in 16)
/** [Stücke, Teile] mit Nenner 1–16; null, wenn keiner genau passt (ältere Einträge wie 0,33) */
function factorFraction(f) {
  for (let d = 1; d <= MAX_PARTS; d++) {
    const n = Math.round(f * d);
    if (n > 0 && Math.abs(f * d - n) < 1e-6) return [n, d];
  }
  return null;
}
/** Nächster Bruch mit Nenner 1–16 */
function nearestFraction(f) {
  const exact = factorFraction(f);
  if (exact) return exact;
  let best = null;
  for (let d = 1; d <= MAX_PARTS; d++) {
    const n = Math.max(1, Math.round(f * d));
    if (!best || Math.abs(n / d - f) < Math.abs(best[0] / best[1] - f)) best = [n, d];
  }
  return best;
}
/** „2 ד (ganze Mahlzeiten), „3/16“, „1 1/2“; ohne passenden Bruch „0,3 ד */
function fmtFactor(f) {
  const fr = factorFraction(f);
  if (!fr) return `${fmtW(f)} ×`;
  const [n, d] = fr;
  if (d === 1) return `${n} ×`;
  const whole = Math.floor(n / d);
  return whole > 0 ? `${whole} ${n % d}/${d}` : `${n}/${d}`;
}
/** Gewählte Menge ungekürzt: „2/16“ (so wie man den Kuchen geteilt hat), ganze Mahlzeiten „2 ד */
const fractionText = (n, d) => (d === 1 ? `${n} ×` : `${n}/${d}`);
const QUICK_FRACTIONS = [[1, 4, '¼'], [1, 2, '½'], [1, 1, '1'], [3, 2, '1½'], [2, 1, '2']];

/**
 * Menge einer Vorlage als „Stücke von Teilen“ (wie FactorPicker): z. B. Kuchen in 16 Teile geteilt, davon 2 gegessen = 2/16.
 * st = { n: Stücke, d: Teile }; Teile 1–16, Stücke bis zum L.factor-Fachen.
 */
function fractionPicker(st, onChange) {
  const stepper = (label, value, min, max, set) => h('div', { class: 'stepper' },
    h('span', { class: 'grow' }, label),
    h('button', { class: 'step', disabled: value <= min, onclick: () => set(value - 1) }, '−'),
    h('span', { class: 'step-value' }, String(value)),
    h('button', { class: 'step', disabled: value >= max, onclick: () => set(value + 1) }, '+'));
  return h('div', { class: 'fraction-picker' },
    h('div', { class: 'amount-choices' }, QUICK_FRACTIONS.map(([n, d, label]) =>
      chip(label, n * st.d === st.n * d, () => { st.n = n; st.d = d; onChange(); }))),
    stepper(tr('Geteilt in', 'Divided into'), st.d, 1, MAX_PARTS, v => { st.d = v; st.n = Math.min(st.n, v * L.factor); onChange(); }),
    stepper(tr('Davon gegessen', 'Eaten'), st.n, 1, st.d * L.factor, v => { st.n = v; onChange(); }));
}
const shortNutrients = (kcal, protein) => `${fmtKcal(kcal)} kcal · ${fmtProtein(protein)} g`;

/** „Heute“, „Gestern“ oder Datum */
function dayLabel(day) {
  const today = dayKey(nowMs());
  return day === today ? tr('Heute', 'Today') : day === shiftDay(today, -1) ? tr('Gestern', 'Yesterday') : fmtDate(timeForDay(day));
}

const num = text => (text.trim() === '' ? null : parseNum(text));
const inRange = (v, lo, hi, loOpen = false) => v != null && (loOpen ? v > lo : v >= lo) && v <= hi;
const norm = s => s.toLowerCase().normalize('NFD').replace(/\p{M}+/gu, '').replace(/ß/g, 'ss');
const matches = (name, q) => !q.trim() || norm(name).includes(norm(q.trim()));
const byName = (a, b) => a.name.localeCompare(b.name, appLocale());
/** Gewählten Chip beim Zeichnen ins Bild scrollen (app.js: data-autoscroll) */
const autoscroll = (el, on) => { if (on) el.setAttribute('data-autoscroll', ''); return el; };

// ---------- Karte „Ernährung“ (Tab Körper) ----------

/** Balken kcal bzw. Eiweiß: kcal über dem Ziel = rot, Eiweiß über dem Ziel = ✓ (wie NutrientBar) */
function nutrientBar(value, goal, protein, compact = false) {
  const v = protein ? fmtProtein(value) : fmtKcal(value);
  const unit = protein ? tr('g Eiweiß', 'g protein') : 'kcal';
  let rest = null, cls = 'muted';
  if (goal > 0) {
    const r = goal - value, abs = Math.abs(r);
    const restText = protein ? fmtProtein(abs) + ' g' : fmtKcal(abs);
    if (r > 0) rest = tr(`noch ${restText}`, `${restText} left`);
    else if (protein || Math.round(-r) === 0) { rest = tr('Ziel erreicht ✓', 'Goal reached ✓'); cls = 'ok'; }
    else { rest = tr(`${restText} drüber`, `${restText} over`); cls = 'over'; }
  }
  const over = !protein && goal > 0 && value > goal + 0.5;
  const remaining = rest ? h('small', { class: 'nutrient-rest ' + cls }, rest) : null;
  if (!compact) {
    const color = over ? 'var(--error)' : protein ? 'var(--success)' : 'var(--primary)';
    return h('div', { class: 'diary-target', style: '--nutrient:' + color },
      goal > 0 ? ring(value / goal, 52, { color, text: Math.round(value / goal * 100) + '%' }) : null,
      h('div', { class: 'grow' }, h('b', null, v + ' ' + unit),
        goal > 0 ? h('small', { class: 'muted' }, tr('Ziel: ', 'Goal: ') + fmtKcal(goal) + (protein ? ' g' : ' kcal')) : null),
      remaining ?? icon('edit', 18));
  }
  return h('div', { class: 'nutrient' },
    h('div', { class: 'nutrient-head' }, h('b', null, v), h('span', { class: 'muted grow' }, (goal > 0 ? ` / ${fmtKcal(goal)} ` : ' ') + unit),
    ),
    goal > 0 ? h('div', { class: ['nutrient-bar', protein && 'protein', over && 'over'] },
      h('span', { style: `width:${Math.min(100, value / goal * 100)}%` })) : null,
    remaining);
}

function entryRow(e, onClick) {
  const amount = entryAmount(e);
  return h('button', { class: 'food-entry', onclick: onClick },
    h('span', { class: 'grow ellipsis' }, e.name),
    h('small', { class: 'muted' }, (amount ? amount + ' · ' : '') + shortNutrients(e.kcal, e.protein)));
}

/** Einträge kopieren + Undo (Roadmap 27) */
function copyEntries(list, day, msg) {
  const added = store.copyFoodEntries(list, timeForDay(day));
  undoToast(msg, () => store.deleteFoodEntries(added));
}

/** ⋮ einer Mahlzeit (wie das DropdownMenu in NutritionCard): Auf heute kopieren (andere Tage), Als Vorlage speichern */
function slotMenu(day, slot, list, today) {
  const option = (emoji, title, onClick) => h('button', { class: 'add-option', onclick: () => { closeDialog(); onClick(); } },
    h('span', { class: 'add-emoji' }, emoji), h('span', { class: 'grow' }, h('b', null, title)));
  openDialog(() => dialog(slotFull(slot), [
    day < today ? option('📋', tr('Auf heute kopieren', 'Copy to today'), () => {
      copyEntries(list, today, tr('Auf heute kopiert', 'Copied to today'));
      update({ nutritionDay: null });
    }) : null,
    option('🍱', tr('Als Vorlage speichern', 'Save as template'), () => openMealEditorFrom(day, slot)),
  ], [{ label: tr('Abbrechen', 'Cancel'), onClick: closeDialog }], closeDialog));
}

export function nutritionCard() {
  const today = dayKey(nowMs());
  const day = Math.min(nav.nutritionDay ?? today, today);
  // Tag wechseln; heute = null (wechselt um Mitternacht mit)
  const goTo = d => update({ nutritionDay: d >= today ? null : d });
  const entries = dayEntries(day);
  const total = totalsOf(entries);
  const goal = store.nutritionGoal;
  const noGoal = !(goal.kcal > 0) && !(goal.protein > 0);
  return h('div', { class: 'card pad-m nutrition-card' },
    h('div', { class: 'row' },
      h('h3', { class: 'grow' }, tr('🍽 Ernährung', '🍽 Nutrition')),
      iconBtn('chevronLeft', () => goTo(shiftDay(day, -1)), { label: tr('Vorheriger Tag', 'Previous day'), cls: 'small' }),
      // Datum antippen = zurück zu heute
      day < today ? h('button', { class: 'day-label accent', onclick: () => goTo(today), 'aria-label': tr('Zu heute', 'Go to today') }, dayLabel(day))
        : h('b', { class: 'day-label' }, dayLabel(day)),
      iconBtn('chevron', () => goTo(shiftDay(day, 1)), { label: tr('Nächster Tag', 'Next day'), cls: day >= today ? 'small invisible' : 'small' })),
    h('button', { class: 'nutrient-bars', onclick: goalDialog },
      nutrientBar(total.kcal, goal.kcal, false),
      nutrientBar(total.protein, goal.protein, true),
      noGoal ? h('small', { class: 'accent' }, tr('🎯 Tippen, um Tagesziele für kcal und Eiweiß festzulegen', '🎯 Tap to set daily goals for calories and protein')) : null),
    MEAL_SLOTS.map(slot => {
      const list = entries.filter(e => e.slot === slot);
      const t = totalsOf(list);
      return h('div', { class: 'meal-slot' },
        h('div', { class: 'row' },
          h('div', { class: 'grow' }, h('b', null, slotFull(slot)),
            list.length ? h('small', { class: 'muted' }, shortNutrients(t.kcal, t.protein)) : null),
          list.length ? iconBtn('more', () => slotMenu(day, slot, list, today), { label: tr('Mehr', 'More'), cls: 'small muted' }) : null,
          iconBtn('add', () => go({ nutritionDay: day, foodSlot: slot }), { label: tr('Hinzufügen', 'Add'), cls: 'accent' })),
        list.map(e => entryRow(e, () => entryDialog(e))),
        list.length ? null : sameAsYesterday(day, slot));
    }),
    store.foodLog.length ? null : muted(tr('Tipp: Leg deine Standard-Mahlzeiten einmal als Vorlage an – danach ist jeder Eintrag ein Tipp.',
      'Tip: create your usual meals once as templates – after that, logging is a single tap.'), 'small'));
}

/** Mahlzeit leer, am Vortag gab es etwas → „↻ Wie gestern“ (ein Tipp) */
function sameAsYesterday(day, slot) {
  const before = dayEntries(shiftDay(day, -1)).filter(e => e.slot === slot);
  if (!before.length) return null;
  const count = plural(before.length, tr('Eintrag', 'entry'), tr('Einträge', 'entries'));
  const kcal = fmtKcal(totalsOf(before).kcal);
  return h('button', { class: 'food-entry accent', onclick: () => copyEntries(before, day, tr('Eingetragen', 'Logged')) },
    tr(`↻ Wie gestern · ${count} · ${kcal} kcal`, `↻ Same as yesterday · ${count} · ${kcal} kcal`));
}

/** Kompakte Karte auf der Startseite (nur, wenn Ernährung genutzt wird) – wie HomeNutritionCard */
export function homeNutritionCard() {
  const goal = store.nutritionGoal;
  if (!(goal.kcal > 0) && !(goal.protein > 0) && !store.foodLog.length) return null;
  const total = totalsOf(dayEntries(dayKey(nowMs())));
  return h('button', { class: 'card pad-m nutrition-card home', onclick: () => update({ tab: 3, nutritionDay: null }) },
    h('div', { class: 'row' }, h('b', { class: 'grow' }, tr('🍽 Heute gegessen', '🍽 Eaten today')), icon('chevron', 18)),
    h('div', { class: 'home-nutrients' },
      nutrientBar(total.kcal, goal.kcal, false, true),
      nutrientBar(total.protein, goal.protein, true, true)),
    // Bilanz der letzten 7 Tage (balance.js), sobald ein abgeschlossener Tag erfasst ist
    balanceLine());
}

// ---------- Dialoge ----------

function goalDialog() {
  const g = store.nutritionGoal;
  const st = { kcal: g.kcal > 0 ? String(g.kcal) : '', protein: g.protein > 0 ? String(g.protein) : '' };
  const sug = suggestedGoal();
  const training = fmtKcal(avgTrainingKcalPerDay());
  const measured = (mb => (mb?.status === 'OK' ? mb : null))(measuredBurn());
  const gain = gainGoal();
  const parse = () => {
    const k = st.kcal.trim() === '' ? 0 : Number(st.kcal), p = st.protein.trim() === '' ? 0 : Number(st.protein);
    return { k: Number.isInteger(k) && (k === 0 || (k >= 800 && k <= 8000)) ? k : null, p: Number.isInteger(p) && p >= 0 && p <= 500 ? p : null };
  };
  openDialog(() => {
    const { k, p } = parse();
    const matches = sug && k === sug.kcal && p === sug.protein;
    const burn = measured && fmtKcal(measured.kcal);
    const days = measured && plural(measured.logged, tr('Tag', 'day'), tr('Tage', 'days'));
    return dialog(tr('Tagesziele', 'Daily goals'), [
      textField({ id: 'goal-kcal', label: tr('Kalorien (kcal)', 'Calories (kcal)'), value: st.kcal, inputmode: 'numeric', error: k == null ? '800–8000 kcal' : null,
        oninput: v => { st.kcal = v.replace(/\D/g, ''); rerender(); } }),
      textField({ id: 'goal-protein', label: tr('Eiweiß (g)', 'Protein (g)'), value: st.protein, inputmode: 'numeric', error: p == null ? '0–500 g' : null,
        oninput: v => { st.protein = v.replace(/\D/g, ''); rerender(); } }),
      muted(tr('Leer oder 0 deaktiviert das jeweilige Ziel.', 'Leave blank or enter 0 to disable that goal.'), 'small'),
      sug ? [
        amountPreview(gain ? tr('Vorschlag zum Zunehmen', 'Suggested for weight gain')
          : tr('Vorschlag zum Abnehmen', 'Suggested for weight loss'), sug),
        h('button', { class: 'btn goal-apply', disabled: matches, onclick: () => {
          st.kcal = String(sug.kcal); st.protein = String(sug.protein); rerender();
        } }, matches ? tr('Entspricht dem Vorschlag', 'Matches suggestion') : tr('Vorschlag übernehmen', 'Use suggestion')),
        muted((measured
          ? tr(`Gemessener Verbrauch (${days}) · ${burn} kcal`, `Measured expenditure (${days}) · ${burn} kcal`)
          : tr(`Grundumsatz × 1,4 + Training (Ø ${training} kcal/Tag über 4 Wochen)`,
            `Basal metabolic rate × 1.4 + training (avg. ${training} kcal/day over 4 weeks)`))
          + (gain ? ' + 250 kcal' : ' − 500 kcal'), 'small'),
        muted(tr('Eiweiß · 1,8 g pro kg Körpergewicht', 'Protein · 1.8 g per kg body weight'), 'small'),
      ] : muted(tr('Trag im Tab „Körper“ dein Gewicht ein, dann schlägt die App passende Ziele vor.', 'Log your weight in the Body tab and the app will suggest suitable goals.'), 'small'),
    ], [
      { label: tr('Abbrechen', 'Cancel'), onClick: closeDialog },
      { label: tr('Speichern', 'Save'), disabled: k == null || p == null, onClick: () => { closeDialog(); store.changeNutritionGoal({ kcal: k, protein: p }); } },
    ], closeDialog);
  });
}


/** Menge eines Lebensmittels in g mit Live-Nährwerten (wie FoodAmountDialog) */
function amountPreview(label, nutrients) {
  return h('div', { class: 'amount-preview' }, label ? h('small', null, label) : null,
    h('b', null, nutrients ? fmtNutrients(nutrients.kcal, nutrients.protein) : '–'));
}

function gramChoices(portion, current, onPick) {
  const values = portion ? [1, 2, 3].map(n => n * portion).filter(g => g <= L.grams) : [50, 100, 150, 200, 250];
  return h('div', { class: 'amount-choices' }, values.map((g, i) =>
    chip((portion ? (i + 1) + ' ×\n' : '') + fmtW(g) + ' g', current === num(fmtW(g)), () => { onPick(fmtW(g)); rerender(); })));
}

function amountDialog(food, grams, confirm, onConfirm) {
  const st = { text: grams != null ? fmtW(grams) : '' };
  openDialog(() => {
    const g = num(st.text);
    const ok = inRange(g, 0, L.grams, true);
    return dialog(food.name, [
      muted(tr('Pro 100 g: ', 'Per 100 g: ') + fmtNutrients(food.kcal, food.protein), 'small'),
      textField({ id: 'food-grams', label: tr('Menge (g)', 'Amount (g)'), value: st.text, inputmode: 'decimal', error: !ok && st.text ? ' ' : null,
        oninput: v => { st.text = v; rerender(); }, onenter: () => { if (ok) { closeDialog(); onConfirm(g); } } }),
      gramChoices(food.portion, g, v => { st.text = v; }),
      amountPreview(ok ? fmtW(g) + ' g' : '', ok ? { kcal: kcalFor(food, g), protein: proteinFor(food, g) } : null),
    ], [
      { label: tr('Abbrechen', 'Cancel'), onClick: closeDialog },
      { label: confirm, disabled: !ok, onClick: () => { closeDialog(); onConfirm(g); } },
    ], closeDialog);
  });
}

/** Wie viel von der Vorlage? Stücke von Teilen, 1/1 = ganze Mahlzeit (wie MealFactorDialog) */
function factorDialog(meal, initial, onConfirm) {
  const [n, d] = nearestFraction(initial);
  const st = { n, d };
  const per = mealTotals(meal.items);
  openDialog(() => {
    const f = st.n / st.d;
    return dialog(meal.name, [
      fractionPicker(st, rerender),
      amountPreview(fractionText(st.n, st.d), { kcal: per.kcal * f, protein: per.protein * f }),
    ], [
      { label: tr('Abbrechen', 'Cancel'), onClick: closeDialog },
      { label: tr('Hinzufügen', 'Add'), onClick: () => { closeDialog(); onConfirm(f); } },
    ], closeDialog);
  });
}

/** kcal + Eiweiß aus Texten (Schnelleintrag); Eiweiß leer = 0 */
function quickValues(st) {
  const k = num(st.kcal), p = st.protein.trim() === '' ? 0 : num(st.protein);
  const energyOk = inRange(k, 0, L.entryKcal), proteinOk = inRange(p, 0, L.entryProtein);
  return { energyOk, proteinOk, nutrients: energyOk && proteinOk ? { kcal: k, protein: p } : null };
}

function quickFields(st, prefix, values) {
  return [
    textField({ id: prefix + '-kcal', label: tr('Kalorien (kcal)', 'Calories (kcal)'), value: st.kcal, inputmode: 'decimal',
      error: !values.energyOk && st.kcal ? '0–' + fmtKcal(L.entryKcal) + ' kcal' : null,
      oninput: x => { st.kcal = x; rerender(); } }),
    textField({ id: prefix + '-protein', label: tr('Eiweiß in g (optional)', 'Protein in g (optional)'), value: st.protein, inputmode: 'decimal',
      error: !values.proteinOk ? '0–' + L.entryProtein + ' g' : null,
      oninput: x => { st.protein = x; rerender(); } }),
    textField({ id: prefix + '-name', label: tr('Bezeichnung (optional)', 'Name (optional)'), value: st.name, oninput: x => { st.name = x; } }),
  ];
}

/** Tagebuch-Eintrag ändern: Menge bzw. kcal/Eiweiß, Mahlzeit, Löschen mit Undo (wie EntryEditDialog) */
function entryDialog(e) {
  const st = { amount: fmtW(e.grams ?? 0), name: e.name, kcal: fmtW(e.kcal), protein: fmtW(e.protein), slot: e.slot };
  // Vorlage: Stücke von Teilen; ältere Werte ohne passenden Bruch (z. B. 0,33) bleiben, bis man die Menge ändert
  const [n0, d0] = nearestFraction(e.factor ?? 1);
  const frac = { n: n0, d: d0, touched: false };
  openDialog(() => {
    const a = num(st.amount);
    const quick = e.grams == null && e.factor == null ? quickValues(st) : null;
    let upd = null;
    if (e.grams != null) upd = inRange(a, 0, L.grams, true) ? withGrams(e, a) : null;
    else if (e.factor != null) upd = frac.touched ? withFactor(e, frac.n / frac.d) : { ...e };
    else if (quick.nutrients) upd = { ...e,
      kcal: st.kcal === fmtW(e.kcal) ? e.kcal : quick.nutrients.kcal,
      protein: st.protein === fmtW(e.protein) ? e.protein : quick.nutrients.protein };
    if (upd) upd = { ...upd, slot: st.slot };
    const field = (id, label, key) => textField({ id, label, value: st[key], inputmode: 'decimal', error: upd ? null : ' ', oninput: x => { st[key] = x; rerender(); } });
    return dialog(quick ? tr('Schnelleintrag', 'Quick entry') : e.name, [
      h('div', { class: 'entry-context' }, fmtDateTime(e.time)),
      h('div', { class: 'meal-slots' }, MEAL_SLOTS.map(s => chip(slotFull(s), st.slot === s, () => { st.slot = s; rerender(); }))),
      e.grams != null ? [field('entry-amount', tr('Menge (g)', 'Amount (g)'), 'amount'),
        gramChoices(store.food(e.food)?.portion, a, v => { st.amount = v; })]
        : e.factor != null ? fractionPicker(frac, () => { frac.touched = true; rerender(); })
          : quickFields(st, 'entry', quick),
      e.grams != null || e.factor != null ? amountPreview(e.factor != null
        ? (frac.touched ? fractionText(frac.n, frac.d) : fmtFactor(e.factor)) : upd ? fmtW(a) + ' g' : '', upd) : null,
    ], [
      { label: tr('Löschen', 'Delete'), danger: true, onClick: () => {
        closeDialog(); store.deleteFoodEntry(e); undoToast(tr('Eintrag gelöscht', 'Entry deleted'), () => store.restoreFoodEntry(e));
      } },
      { label: tr('Speichern', 'Save'), disabled: !upd, onClick: () => {
        if (quick) upd.name = st.name.trim() || tr('Schnelleintrag', 'Quick entry');
        closeDialog(); store.updateFoodEntry(upd);
      } },
    ], closeDialog);
  });
}

/** Lebensmittel anlegen/ändern (food = null → neu); Löschen entfernt es auch aus Vorlagen (wie FoodDialog) */
const catLabel = c => `${FOOD_CATEGORIES[c][0]} ${tr(FOOD_CATEGORIES[c][1], FOOD_CATEGORIES[c][2])}`;
const catOf = f => f.category ?? 'OTHER';

function foodDialog(food, onSaved = () => {}, initialName = '', prefill = null, initialCategory = null) {
  // prefill = Treffer aus Open Food Facts (off.js): Felder vorausgefüllt, Barcode wird mitgespeichert
  const st = {
    name: food?.name ?? (prefill ? offDisplayName(prefill) : initialName),
    kcal: food ? fmtW(food.kcal) : prefill?.kcal != null ? fmtW(prefill.kcal) : '',
    protein: food ? fmtW(food.protein) : prefill?.protein != null ? fmtW(prefill.protein) : '',
    portion: (food?.portion ?? prefill?.serving) ? fmtW(food?.portion ?? prefill.serving) : '',
    // Kategorie: vorhandene, aus Open Food Facts erkannte oder die gerade gefilterte
    category: food?.category ?? prefill?.category ?? initialCategory ?? null,
  };
  const barcode = food?.barcode ?? (prefill?.code || null);
  openDialog(() => {
    const k = num(st.kcal), p = num(st.protein), por = st.portion.trim() ? num(st.portion) : null;
    const kOk = inRange(k, 0, L.kcal100), pOk = inRange(p, 0, L.protein100), porOk = !st.portion.trim() || inRange(por, 0, L.grams, true);
    const ok = kOk && pOk && porOk; // Name wird beim Speichern geprüft (kein Neuzeichnen je Buchstabe)
    const save = () => {
      if (!st.name.trim()) { toast(tr('Bitte einen Namen eingeben.', 'Please enter a name.')); document.getElementById('food-name')?.focus(); return; }
      closeDialog();
      const saved = store.saveFood({ id: food?.id ?? 0, name: st.name.trim(), kcal: k, protein: p, ...(por ? { portion: por } : {}), ...(barcode ? { barcode } : {}), ...(st.category ? { category: st.category } : {}) });
      onSaved(saved);
    };
    const usedIn = food ? store.meals.filter(m => m.items.some(it => it.food === food.id)).length : 0;
    return dialog(food ? tr('Lebensmittel bearbeiten', 'Edit food') : tr('Neues Lebensmittel', 'New food'), [
      textField({ id: 'food-name', label: tr('Name', 'Name'), value: st.name, oninput: x => { st.name = x; } }),
      h('label', { class: 'meal-category' }, catLabel(st.category ?? 'OTHER'), icon('chevron', 18),
        h('select', { 'aria-label': tr('Kategorie', 'Category'), onchange: e => { st.category = e.target.value; rerender(); } },
          Object.keys(FOOD_CATEGORIES).map(c => h('option', { value: c, selected: (st.category ?? 'OTHER') === c }, catLabel(c))))),
      barcode ? h('div', { class: 'row accent' }, icon('barcode', 22), barcode) : null,
      muted(tr('Nährwerte pro 100 g (steht auf der Packung)', 'Nutrition per 100 g (see the package)'), 'small'),
      h('div', { class: 'row' },
        textField({ id: 'food-kcal', label: 'kcal', value: st.kcal, inputmode: 'decimal', error: !kOk && st.kcal ? ' ' : null, oninput: x => { st.kcal = x; rerender(); } }),
        textField({ id: 'food-protein', label: tr('Eiweiß (g)', 'Protein (g)'), value: st.protein, inputmode: 'decimal', error: !pOk && st.protein ? ' ' : null, oninput: x => { st.protein = x; rerender(); } })),
      // Ampel rechnet live mit (Getränke ohne Sättigungspunkt)
      ratingLine(kOk && pOk ? foodRating(k, p, st.category === 'DRINKS') : null, st),
      textField({ id: 'food-portion', label: tr('Portion in g (optional)', 'Portion in g (optional)'), value: st.portion, inputmode: 'decimal', error: porOk ? null : ' ',
        oninput: x => { st.portion = x; rerender(); } }),
      por && porOk && kOk && pOk ? amountPreview(plural(1, tr('Portion', 'portion'), tr('Portionen', 'portions')) + ' · ' + fmtW(por) + ' g',
        { kcal: k * por / 100, protein: p * por / 100 }) : muted(tr('z. B. 1 Ei = 60 g – dann kannst du in Portionen eintragen', 'e.g. 1 egg = 60 g – then you can log in portions'), 'small'),
      prefill?.name ? h('small', { class: 'accent' }, tr('🌍 Aus Open Food Facts (Werte von der Community) – bitte kurz mit der Packung vergleichen.',
        '🌍 From Open Food Facts (community data) – please check against the package.')) : null,
    ], [
      food ? { label: tr('Löschen', 'Delete'), danger: true, onClick: () => {
        closeDialog();
        const snap = store.deleteFood(food.id);
        if (snap) undoToast(usedIn > 0 ? tr(`Gelöscht und aus ${usedIn} Vorlage(n) entfernt`, `Deleted and removed from ${usedIn} template(s)`)
          : tr('Lebensmittel gelöscht', 'Food deleted'), () => store.restoreFood(snap));
      } } : { label: tr('Abbrechen', 'Cancel'), onClick: closeDialog },
      { label: tr('Speichern', 'Save'), disabled: !ok, onClick: save },
    ], closeDialog);
  });
}

// ---------- Bildschirm „Hinzufügen“ einer Mahlzeit (wie FoodPickerScreen) ----------
// Gegliedert wie „Zutat wählen“: „Zuletzt verwendet“ + eine Karte je Kategorie (eigene Wahl, sonst nach den Hauptzutaten).

const picker = { query: '', cat: null, fromCat: false }; // fromCat = per Kategorie-Karte geöffnet (Zurück = Übersicht)

/** Kategorie einer Vorlage ohne eigene Wahl: die der Hauptzutaten (meiste Gramm je Kategorie), sonst Sonstiges (wie autoMealCategory) */
function autoMealCategory(items) {
  const grams = {};
  for (const it of items) { const f = store.food(it.food); if (f) grams[catOf(f)] = (grams[catOf(f)] ?? 0) + it.grams; }
  let best = 'OTHER', max = -1;
  for (const c of Object.keys(grams)) if (grams[c] > max) { best = c; max = grams[c]; }
  return best;
}
const mealCategory = m => (FOOD_CATEGORIES[m.category] ? m.category : autoMealCategory(m.items));
/** Zuletzt in dieser Mahlzeit eingetragene Vorlagen; noch keine → Vorlagen dieser Mahlzeit (wie recentMeals) */
function recentMeals(slot, limit) {
  const ids = new Set();
  for (const e of [...store.foodLog].reverse()) if (e.slot === slot && e.meal != null) ids.add(e.meal);
  const logged = [...ids].map(id => store.meal(id)).filter(Boolean);
  return (logged.length ? logged : store.meals.filter(m => m.slot === slot).sort(byName)).slice(0, limit);
}

function foodBadge(emoji) {
  return h('span', { class: 'food-badge', 'aria-hidden': 'true' }, emoji);
}

function foodCategories(used, subtitle, onPick) {
  return h('div', { class: 'food-categories' }, used.map(c =>
    h('button', { class: 'card food-category', onclick: () => onPick(c) },
      h('span', { class: 'row' }, foodBadge(FOOD_CATEGORIES[c][0]), icon('chevron', 18)),
      h('b', null, tr(FOOD_CATEGORIES[c][1], FOOD_CATEGORIES[c][2])),
      h('small', { class: 'muted' }, subtitle(c)))));
}

function pickRow(title, subtitle, onClick, onEdit = null, rating = null, emoji = '🌍', detail = null) {
  return h('div', { class: 'card food-option' },
    h('button', { class: 'grow row', onclick: onClick }, foodBadge(emoji),
      h('span', { class: 'grow food-copy' },
        h('b', null, title),
        detail ? h('small', { class: 'muted' }, detail) : null,
        h('span', { class: 'row' }, h('small', { class: 'grow accent' }, subtitle), ratingDots(rating))),
      onEdit ? null : icon('chevron', 18)),
    onEdit ? iconBtn('edit', onEdit, { label: tr('Bearbeiten', 'Edit') + ' · ' + title, cls: 'accent' }) : null);
}

// ---------- Sättigungs-/Eiweiß-Ampel (Roadmap 96, wie FoodRating.kt) ----------
// Links Sättigung (Kaloriendichte: grün < 1,5 kcal/g, gelb < 4), rechts Eiweiß pro 100 kcal (grün ≥ 10 g, gelb ≥ 5 g), sonst grau.
// Getränke ohne Sättigungspunkt, unter 5 kcal/100 g keine Punkte.

const RATING_MIN_KCAL = 5;
export function foodRating(kcal100, protein100, drink) {
  if (!(kcal100 >= RATING_MIN_KCAL)) return null;
  const density = kcal100 / 100, perKcal = protein100 / kcal100 * 100;
  return {
    satiety: drink ? null : density < 1.5 ? 'GOOD' : density < 4 ? 'OK' : 'LOW',
    protein: perKcal >= 10 ? 'GOOD' : perKcal >= 5 ? 'OK' : 'LOW',
  };
}
const ratingOfFood = f => foodRating(f.kcal, f.protein, f.category === 'DRINKS');
/** Vorlage: Summe der vorhandenen Zutaten auf 100 g; Getränk nur, wenn alle Zutaten Getränke sind */
function mealRating(items) {
  const valid = items.map(it => [store.food(it.food), it.grams]).filter(([x]) => x);
  const grams = valid.reduce((a, [, g]) => a + g, 0);
  if (grams <= 0) return null;
  const t = mealTotals(items);
  return foodRating(t.kcal / grams * 100, t.protein / grams * 100, valid.every(([x]) => x.category === 'DRINKS'));
}
const satietyText = l => ({ GOOD: tr('sättigend', 'filling'), OK: tr('mittel sättigend', 'moderately filling'), LOW: tr('energiedicht', 'energy-dense') })[l];
const proteinText = l => ({ GOOD: tr('eiweißreich', 'high in protein'), OK: tr('etwas Eiweiß', 'some protein'), LOW: tr('wenig Eiweiß', 'low in protein') })[l];
const ratingText = r => [r.satiety ? satietyText(r.satiety) : null, proteinText(r.protein)].filter(Boolean).join(' · ');
const dot = l => h('span', { class: 'rating-dot ' + (l ? l.toLowerCase() : 'none') });
function ratingDots(r) {
  if (!r) return null;
  return h('span', { class: 'rating-dots', role: 'img', 'aria-label': ratingText(r), title: ratingText(r) }, dot(r.satiety), dot(r.protein));
}
const RATING_INFO = () => tr(
  'Linker Punkt = Sättigung (Kaloriendichte): grün unter 150 kcal pro 100 g – viel Menge für wenige kcal (Gemüse, Obst, Magerquark, Kartoffeln), gelb unter 400 kcal, grau = energiedicht (Nüsse, Öl, Süßes; nicht verboten, aber kleine Portionen sättigen weniger).\n\nRechter Punkt = Eiweiß pro 100 kcal: grün ab 10 g, gelb ab 5 g, sonst grau.\n\nGetränke bekommen keinen Sättigungspunkt (wenig kcal, aber sie machen nicht satt), unter 5 kcal pro 100 g gibt es keine Punkte. Bei Vorlagen zählt die Summe der Zutaten.',
  "Left dot = satiety (energy density): green below 150 kcal per 100 g – lots of food for few calories (vegetables, fruit, low-fat quark, potatoes), yellow below 400 kcal, grey = energy-dense (nuts, oil, sweets; not forbidden, but small portions fill you up less).\n\nRight dot = protein per 100 kcal: green from 10 g, yellow from 5 g, otherwise grey.\n\nDrinks get no satiety dot (few calories, but they don't fill you up); below 5 kcal per 100 g there are no dots. For templates the sum of the ingredients counts.");
/** Zeile im Lebensmittel-Dialog (wie RatingLine): Punkte + Text + ⓘ klappt die Erklärung auf */
function ratingLine(r, st) {
  return [
    h('div', { class: 'row rating-line' },
      r ? h('div', { class: 'grow rating-items' }, r.satiety ? [dot(r.satiety), h('small', null, satietyText(r.satiety))] : null, dot(r.protein), h('small', null, proteinText(r.protein)))
        : h('small', { class: 'muted grow' }, tr('Ampel: erscheint, sobald kcal und Eiweiß eingetragen sind', 'Rating: appears once calories and protein are filled in')),
      iconBtn('info', () => { st.ratingInfo = !st.ratingInfo; rerender(); }, { label: tr('Was bedeuten die Punkte?', 'What do the dots mean?'), cls: 'small accent' })),
    st.ratingInfo ? h('small', { class: 'muted pre-line' }, RATING_INFO()) : null,
  ];
}

/** Runder ＋-Knopf unten rechts */
const roundAdd = (onClick, label) => h('button', { class: 'fab round', onclick: onClick, 'aria-label': label }, icon('add', 30));

export function foodPickerScreen() {
  const day = nav.nutritionDay ?? dayKey(nowMs());
  const slot = MEAL_SLOTS.includes(nav.foodSlot) ? nav.foodSlot : 'SNACK';
  const added = dayEntries(day).filter(e => e.slot === slot);
  const q = picker.query;
  const cat = FOOD_CATEGORIES[picker.cat] ? picker.cat : null;
  const searching = !!q.trim();
  const catOfMeal = new Map(store.meals.map(m => [m.id, mealCategory(m)]));
  const counts = {};
  for (const c of catOfMeal.values()) counts[c] = (counts[c] ?? 0) + 1;
  const used = Object.keys(FOOD_CATEGORIES).filter(c => counts[c]);
  const overview = !searching && !cat && used.length > 1;
  const recent = overview ? recentMeals(slot, 5) : [];
  const meals = store.meals.filter(m => matches(m.name, q) && (!cat || catOfMeal.get(m.id) === cat)).sort(byName);

  const logMeal = (m, factor) => {
    const t = mealTotals(m.items);
    logEntry({ id: 0, time: timeForDay(day), slot, name: m.name, kcal: t.kcal * factor, protein: t.protein * factor, meal: m.id, factor });
  };
  const row = m => {
    const t = mealTotals(m.items);
    // nur vorhandene Zutaten zählen; ohne Zutaten → bearbeiten statt 0 kcal eintragen
    const ingredients = m.items.map(it => store.food(it.food)?.name).filter(Boolean);
    const count = ingredients.length;
    const emoji = FOOD_CATEGORIES[catOfMeal.get(m.id)][0];
    if (!count) return pickRow(m.name, tr('⚠ Keine Zutaten – antippen zum Bearbeiten', '⚠ No ingredients – tap to edit'),
      () => openMealEditor(m.id), () => openMealEditor(m.id), null, emoji);
    return pickRow(m.name, fmtNutrients(t.kcal, t.protein),
      () => factorDialog(m, 1, x => logMeal(m, x)), () => openMealEditor(m.id), mealRating(m.items), emoji,
      plural(count, tr('Zutat', 'ingredient'), tr('Zutaten', 'ingredients')) + ' · ' + ingredients.slice(0, 3).join(', ') + (count > 3 ? ' …' : ''));
  };

  return screen({
    title: slotFull(slot), subtitle: dayLabel(day), back: true, key: 'food-picker',
    content: h('div', { class: 'stack pad food-picker' },
      added.length ? h('div', { class: 'card pad-s' },
        h('b', null, slotLabel(slot) + ': ' + fmtNutrients(totalsOf(added).kcal, totalsOf(added).protein)),
        added.map(e => entryRow(e, () => entryDialog(e)))) : null,
      textField({ id: 'food-search', label: tr('Suchen', 'Search'), value: q, oninput: v => { picker.query = v; rerender(); } }),
      // Kategorie-Chips nur in der Liste (in der Übersicht stehen dafür die Karten); abwählen = zurück zur Übersicht
      !overview && used.length > 1 ? h('div', { class: 'chips scroll-chips' },
        chip(tr('Alle', 'All') + ' ' + store.meals.length, !cat, () => { picker.cat = null; rerender(); }),
        used.map(c => autoscroll(chip(catLabel(c) + ' ' + counts[c], cat === c, () => { picker.cat = cat === c ? null : c; rerender(); }), cat === c))) : null,
      recent.length ? [h('h4', { class: 'section-title' }, tr('🕘 Zuletzt verwendet', '🕘 Recently used')), recent.map(row)] : null,
      overview ? [
        recent.length ? h('h4', { class: 'section-title' }, tr('Kategorien', 'Categories')) : null,
        foodCategories(used, c => plural(counts[c], tr('Vorlage', 'template'), tr('Vorlagen', 'templates')),
          c => { Object.assign(picker, { cat: c, fromCat: true }); rerender(); }),
      ] : meals.map(row),
      !store.meals.length || (!overview && !meals.length) ? statusNotice(store.meals.length ? tr('Keine Vorlage gefunden.', 'No template found.')
        : tr(`Noch keine Vorlagen für ${slotLabel(slot)}. Tippe unten rechts auf ＋, um eine anzulegen – z. B. „Haferflocken mit Quark“. Dort kannst du auch einzelne Lebensmittel oder nur kcal eintragen.`,
          `No templates for ${slotLabel(slot)} yet. Tap ＋ at the bottom right to create one – e.g. “Oats with quark”. There you can also log single foods or just calories.`)) : null),
    // schnell zu den eigenen Lebensmitteln (ansehen, ändern, einzeln eintragen)
    actions: [h('button', { class: 'btn text', onclick: () => { ingredientMode = 'log'; go({ ingredientPick: true }); } }, tr('🥚 Lebensmittel', '🥚 Foods'))],
    fab: roundAdd(() => addMenu(day, slot), tr('Hinzufügen', 'Add')),
  });
}

/** Eintrag ins Tagebuch + „Rückgängig“ */
function logEntry(e) {
  const saved = store.addFoodEntry(e);
  undoToast(tr(`„${e.name}“ hinzugefügt`, `“${e.name}” added`), () => store.deleteFoodEntry(saved));
}

/** Letzte Menge dieses Lebensmittels, sonst Portion, sonst 100 g */
const lastGrams = f => [...store.foodLog].reverse().find(e => e.food === f.id)?.grams ?? f.portion ?? 100;

/** Auswahl am runden ＋ (wie das ModalBottomSheet in FoodPickerScreen): Vorlage, einzelnes Lebensmittel, nur kcal */
function addMenu(day, slot) {
  const option = (emoji, title, sub, onClick) => h('button', { class: 'add-option', onclick: () => { closeDialog(); onClick(); } },
    h('span', { class: 'add-emoji' }, emoji), h('span', { class: 'grow' }, h('b', null, title), h('small', { class: 'muted' }, sub)));
  openDialog(() => dialog(null, [
    option('🍱', tr('Neue Vorlage', 'New template'), tr('Mahlzeit aus Zutaten, danach mit einem Tipp eintragen', 'Meal from ingredients, then log it with one tap'),
      () => openMealEditor(0, slot)),
    option('🥚', tr('Einzelnes Lebensmittel', 'Single food'), tr('z. B. eine Banane – suchen, scannen oder neu anlegen', 'e.g. a banana – search, scan or create'),
      () => { ingredientMode = 'log'; go({ ingredientPick: true }); }),
    option('⚡', tr('Nur kcal', 'Calories only'), tr('Schnelleintrag ohne Lebensmittel, z. B. im Restaurant', 'Quick entry without a food, e.g. at a restaurant'),
      () => quickDialog(slot, day, (name, v) => logEntry({ id: 0, time: timeForDay(day), slot, name, ...v }))),
  ], [{ label: tr('Abbrechen', 'Cancel'), onClick: closeDialog }], closeDialog));
}

/** Schnelleintrag ohne Lebensmittel (wie QuickEntryDialog) */
function quickDialog(slot, day, onConfirm) {
  const st = { name: '', kcal: '', protein: '' };
  openDialog(() => {
    const values = quickValues(st), v = values.nutrients;
    return dialog(tr('Schnelleintrag', 'Quick entry'), [
      h('div', { class: 'entry-context' }, slotFull(slot) + ' · ' + dayLabel(day)),
      quickFields(st, 'quick', values),
    ], [
      { label: tr('Abbrechen', 'Cancel'), onClick: closeDialog },
      { label: tr('Hinzufügen', 'Add'), disabled: !v, onClick: () => { closeDialog(); onConfirm(st.name.trim() || tr('Schnelleintrag', 'Quick entry'), v); } },
    ], closeDialog);
  });
}

/** Beim Schließen des Bildschirms Suche leeren (app.js) */
export function resetFoodPicker() { Object.assign(picker, { query: '', cat: null, fromCat: false }); }

/** app.js, Zurück: über eine Kategorie-Karte geöffnete Liste → zurück zur Übersicht, Filter + Suche leeren (true = erledigt) */
export function foodGroupBack() {
  if (!picker.fromCat) return false;
  picker.fromCat = false;
  if (!picker.cat) return false; // Chip schon von Hand abgewählt → Bildschirm schließen
  Object.assign(picker, { cat: null, query: '' });
  rerender();
  return true;
}

// ---------- Vorlage bearbeiten (wie MealEditorScreen) ----------

let draft = null; // { id, name, slot, category, items: [{ food, grams }] } – Entwurf, erst „Speichern“ übernimmt
let draftStart = ''; // Stand beim Öffnen (JSON) → ungespeicherte Änderungen erkennen
let leaveOk = false;  // Verlassen ohne Nachfrage (gespeichert, gelöscht oder „Verwerfen“ bestätigt)
const draftKey = d => JSON.stringify([d.name.trim(), d.slot ?? null, d.category ?? null, d.items]);
function newDraft(m, slot) {
  draft = { id: m?.id ?? 0, name: m?.name ?? '', slot: m ? m.slot ?? null : slot, category: m?.category ?? null, items: m ? m.items.map(it => ({ ...it })) : [] };
  draftStart = draftKey(draft);
  leaveOk = false;
}

/**
 * Entwurf für „Als Vorlage speichern“ (Roadmap 27, wie mealDraftFrom): Lebensmittel-Einträge = Zutat, Vorlagen-Einträge in Zutaten × Faktor
 * aufgelöst, gleiche Lebensmittel zusammengezählt; Schnelleinträge/Gelöschtes fallen weg (skipped → Hinweis im Editor).
 */
function mealDraftFrom(day, slot) {
  const grams = new Map();
  let skipped = 0, skippedKcal = 0;
  for (const e of dayEntries(day).filter(x => x.slot === slot)) {
    let parts = null;
    if (e.food != null && e.grams != null) parts = store.food(e.food) ? [{ food: e.food, grams: e.grams }] : null;
    else if (e.meal != null && e.factor != null) {
      const m = store.meal(e.meal);
      parts = m ? m.items.filter(it => store.food(it.food)).map(it => ({ food: it.food, grams: it.grams * e.factor })) : null;
      if (parts && !parts.length) parts = null;
    }
    if (!parts) { skipped++; skippedKcal += e.kcal; continue; }
    for (const p of parts) grams.set(p.food, (grams.get(p.food) ?? 0) + p.grams);
  }
  const items = [...grams].map(([food, g]) => ({ food, grams: Math.round(g * 10) / 10 }));
  return { id: 0, name: `${slotLabel(slot)} ${fmtDate(timeForDay(day))}`, slot, items, fromLog: { skipped, skippedKcal } };
}

function openMealEditorFrom(day, slot) {
  ingredientMode = 'meal';
  draft = mealDraftFrom(day, slot);
  draftStart = ''; // Entwurf ist noch nicht gespeichert → beim Verlassen immer nachfragen
  leaveOk = false;
  go({ mealEdit: 0 });
}
const ingredientUi = { query: '', cat: null, fromCat: false }; // fromCat = per Kategorie-Karte geöffnet (Zurück = Übersicht)

/** Zuletzt benutzte Lebensmittel: aus dem Tagebuch (neueste zuerst), danach Zutaten der zuletzt angelegten Vorlagen (wie recentFoods) */
function recentFoods(limit) {
  const ids = new Set();
  for (const e of [...store.foodLog].reverse()) if (e.food != null) ids.add(e.food);
  for (const m of [...store.meals].reverse()) for (const it of m.items) ids.add(it.food);
  return [...ids].map(id => store.food(id)).filter(Boolean).slice(0, limit);
}
/** Wofür die Seite „Zutat/Lebensmittel wählen“ offen ist: 'meal' = Zutat für die Vorlage, 'log' = einzelnes Lebensmittel eintragen */
let ingredientMode = 'meal';

/** Editor öffnen: id 0 = neue Vorlage (mit Mahlzeit `slot`) */
function openMealEditor(id, slot = null) {
  ingredientMode = 'meal';
  newDraft(id ? store.meal(id) : null, slot);
  go({ mealEdit: id || 0 });
}

const addIngredient = f => amountDialog(f, f.portion ?? 100, tr('Hinzufügen', 'Add'), g => { draft.items.push({ food: f.id, grams: g }); rerender(); });

/** Seite „Zutat wählen“: alle angelegten Lebensmittel, ✎ = Nährwerte ändern, runder ＋ = neues Lebensmittel (wie IngredientPage) */
// Online-Suche (Open Food Facts): Ergebnis gehört zu off.query; ändert sich der Suchbegriff, wird es ausgeblendet
// gen: wird beim Schließen der Seite bzw. „Abbrechen“ hochgezählt → Antworten älterer Abfragen werden verworfen
const off = { query: null, results: [], loading: false, error: null, detail: false, gen: 0 };

async function searchOnline(q) {
  q = q.trim();
  if (!q || off.loading) return;
  document.activeElement?.blur(); // Tastatur zu, damit die Treffer sichtbar sind
  const gen = off.gen;
  Object.assign(off, { query: q, results: [], loading: true, error: null });
  rerender();
  let results = [], error = null;
  try { results = await offSearch(q); } catch (e) { console.warn('Open Food Facts', e); error = offErrorText(e); }
  if (gen !== off.gen) return; // Seite inzwischen geschlossen
  Object.assign(off, { results, error, loading: false });
  rerender();
}

/** Laden eines Treffers abbrechen (Knopf im Lade-Schleier) */
function cancelDetail() { off.gen++; off.detail = false; rerender(); }

/** Gibt es die EAN schon als Lebensmittel, direkt dieses nehmen – sonst Dialog vorausgefüllt */
function useProduct(p, pick) {
  const existing = p.code && store.foods.find(f => f.barcode === p.code);
  if (existing) pick(existing);
  else foodDialog(null, pick, '', p);
}

/** Suchtreffer: genaue Werte (inkl. Portion, Marke) über die EAN nachladen; klappt das nicht, Werte aus der Liste */
async function takeProduct(p, pick) {
  if (p.code && store.foods.some(f => f.barcode === p.code)) { useProduct(p, pick); return; }
  const gen = off.gen;
  off.detail = true;
  rerender();
  let full = null;
  try { full = await offByBarcode(p.code); } catch (e) { console.warn('Open Food Facts', e); }
  if (gen !== off.gen) return; // abgebrochen oder Seite verlassen → nichts mehr öffnen
  off.detail = false;
  rerender();
  useProduct(full ?? p, pick);
}

/**
 * EAN eintippen und nachschlagen (wie BarcodeDialog + lookupCode): erst eigene Lebensmittel (geht offline), dann Open Food Facts;
 * unbekannt → mit diesem Barcode selbst anlegen (dann wird er beim nächsten Mal sofort gefunden). Kamera-Scan gibt es nur in Android.
 */
function barcodeDialog(pick) {
  const st = { code: '', loading: false, message: null, unknown: false };
  const lookup = async () => {
    if (st.code.length < 8 || st.loading) return;
    const code = st.code;
    const own = store.foods.find(f => f.barcode === st.code || f.barcode === '0' + st.code);
    if (own) { closeDialog(); pick(own); return; }
    st.loading = true; st.message = null; st.unknown = false; rerender();
    try {
      const p = await offByBarcode(code);
      if (nav.dialog !== render) return; // Dialog inzwischen geschlossen
      st.loading = false;
      if (st.code !== code) { rerender(); return; }
      if (p) { closeDialog(); useProduct(p, pick); return; }
      st.unknown = true;
      st.message = tr(`${st.code} ist nicht in Open Food Facts (oder ohne Nährwerte). Leg das Lebensmittel selbst an – mit diesem Barcode findet der nächste Scan es sofort.`,
        `${st.code} is not in Open Food Facts (or has no nutrition data). Create the food yourself – with this barcode the next scan finds it right away.`);
    } catch (e) {
      console.warn('Open Food Facts', e);
      if (nav.dialog !== render) return;
      st.loading = false; if (st.code === code) st.message = offErrorText(e);
    }
    rerender();
  };
  const render = () => dialog(tr('Barcode eingeben', 'Enter barcode'), [
    h('div', { class: 'row barcode-hint' }, icon('barcode', 32), tr('EAN (Zahl unter dem Strichcode)', 'EAN (number below the barcode)')),
    textField({ id: 'ean', label: 'EAN', value: st.code, inputmode: 'numeric',
      oninput: v => { st.code = v.replace(/\D/g, '').slice(0, 14); st.message = null; st.unknown = false; rerender(); }, onenter: lookup }),
    muted(tr('Zuerst in deinen Lebensmitteln, dann bei Open Food Facts.', 'Searches your foods first, then Open Food Facts.'), 'small'),
    st.loading ? muted(tr('Suche läuft …', 'Searching …')) : null,
    st.message ? statusNotice(st.message, 'barcode', true) : null,
  ], [
    { label: tr('Abbrechen', 'Cancel'), onClick: closeDialog },
    st.unknown
      ? { label: tr('Selbst anlegen', 'Create it'), onClick: () => { closeDialog(); foodDialog(null, pick, '', { code: st.code, name: '', brand: null, kcal: null, protein: null, serving: null }); } }
      : { label: tr('Suchen', 'Search'), disabled: st.code.length < 8 || st.loading, onClick: lookup },
  ], closeDialog);
  openDialog(render);
}

/** Abschnitt „🌍 Open Food Facts“ unter den eigenen Lebensmitteln (nur mit Suchbegriff, Abfrage erst auf Knopfdruck) */
function offSection(q, pick) {
  if (!q.trim()) return null;
  const shown = off.query != null && off.query === q.trim();
  let body;
  if (!shown) body = h('button', { class: 'btn outline self-start', onclick: () => searchOnline(q) }, tr(`„${q.trim()}“ online suchen`, `Search “${q.trim()}” online`));
  else if (off.loading) body = muted(tr('Suche läuft …', 'Searching …'));
  else if (off.error) body = [statusNotice(off.error, 'info', true), h('button', { class: 'btn text self-start', onclick: () => { off.query = null; searchOnline(q); } }, tr('Nochmal versuchen', 'Try again'))];
  else if (!off.results.length) body = statusNotice(tr('Nichts gefunden – leg es mit ＋ selbst an.', 'Nothing found – create it yourself with ＋.'), 'search');
  else body = [
    off.results.map(p => pickRow(offDisplayName(p),
      p.kcal == null ? tr('Nährwerte beim Antippen', 'Nutrition on tap')
        : tr('pro 100 g: ', 'per 100 g: ') + `${fmtKcal(p.kcal)} kcal · ` + (p.protein != null ? fmtProtein(p.protein) + tr(' g Eiweiß', ' g protein') : tr('Eiweiß ?', 'protein ?')),
      () => takeProduct(p, pick))),
    h('small', { class: 'muted' }, tr('Daten: Open Food Facts (ODbL). Gesendet wird nur der Suchbegriff.', 'Data: Open Food Facts (ODbL). Only the search term is sent.')),
  ];
  return [h('h4', { class: 'section-title' }, '🌍 Open Food Facts'), body];
}

/**
 * Seite „Zutat wählen“ (wie IngredientPage): ohne Suche „Zuletzt verwendet“ + eine Karte je Kategorie (antippen = Liste mit
 * Kategorie-Chip, Zurück = Übersicht); ✎ = Nährwerte ändern, Online-Suche; runder ＋ = neues Lebensmittel, kleiner Kreis darüber
 * = Barcode (im Web ohne Kamera: EAN eintippen).
 */
export function ingredientScreen() {
  const q = ingredientUi.query;
  const cat = FOOD_CATEGORIES[ingredientUi.cat] ? ingredientUi.cat : null;
  const foods = store.foods.filter(f => matches(f.name, q) && (!cat || catOf(f) === cat)).sort(byName);
  const counts = {};
  for (const f of store.foods) counts[catOf(f)] = (counts[catOf(f)] ?? 0) + 1;
  const used = Object.keys(FOOD_CATEGORIES).filter(c => counts[c]);
  const overview = !q.trim() && !cat && used.length > 1;
  const recent = !q.trim() && !cat && store.foods.length > 6 ? recentFoods(5) : [];
  const row = f => pickRow(f.name, tr('pro 100 g: ', 'per 100 g: ') + fmtNutrients(f.kcal, f.protein), () => pick(f), () => foodDialog(f), ratingOfFood(f), FOOD_CATEGORIES[catOf(f)][0]);
  // gewählt → zurück in den Editor, dort die Menge
  const logMode = ingredientMode === 'log' && nav.mealEdit == null;
  const pick = logMode
    ? f => closeIngredients(() => amountDialog(f, lastGrams(f), tr('Hinzufügen', 'Add'), g => {
      const day = nav.nutritionDay ?? dayKey(nowMs()), slot = MEAL_SLOTS.includes(nav.foodSlot) ? nav.foodSlot : 'SNACK';
      logEntry({ id: 0, time: timeForDay(day), slot, name: f.name, kcal: kcalFor(f, g), protein: proteinFor(f, g), food: f.id, grams: g });
    }))
    : f => closeIngredients(() => addIngredient(f));
  return screen({
    title: logMode ? tr('Lebensmittel wählen', 'Choose food') : tr('Zutat wählen', 'Choose ingredient'), back: true, key: 'ingredients',
    content: h('div', { class: 'stack pad food-picker' },
      textField({ id: 'ingredient-search', label: tr('Suchen', 'Search'), value: q, oninput: v => { ingredientUi.query = v; rerender(); },
        onenter: () => searchOnline(ingredientUi.query) }),
      h('button', { class: 'btn barcode-open', onclick: () => barcodeDialog(pick) }, icon('barcode', 22), tr('Barcode eingeben', 'Enter barcode')),
      // Kategorie-Chips nur in der Liste (in der Übersicht stehen dafür die Karten); abwählen = zurück zur Übersicht
      !overview && used.length > 1 ? h('div', { class: 'chips scroll-chips' },
        chip(tr('Alle', 'All') + ' ' + store.foods.length, !cat, () => { ingredientUi.cat = null; rerender(); }),
        used.map(c => autoscroll(chip(catLabel(c) + ' ' + counts[c], cat === c, () => { ingredientUi.cat = cat === c ? null : c; rerender(); }), cat === c))) : null,
      recent.length ? [h('h4', { class: 'section-title' }, tr('🕘 Zuletzt verwendet', '🕘 Recently used')), recent.map(row)] : null,
      overview ? [
        recent.length ? h('h4', { class: 'section-title' }, tr('Kategorien', 'Categories')) : null,
        foodCategories(used, c => counts[c] === 1 ? tr('1 Lebensmittel', '1 food') : tr(`${counts[c]} Lebensmittel`, `${counts[c]} foods`),
          c => { Object.assign(ingredientUi, { cat: c, fromCat: true }); rerender(); }),
      ] : foods.map(row),
      foods.length || q.trim() ? null : statusNotice(tr('Noch keine Zutaten. Tippe unten rechts auf ＋ und leg ein Lebensmittel mit den Nährwerten pro 100 g von der Packung an.',
        'No ingredients yet. Tap ＋ at the bottom right and create a food with the nutrition per 100 g from the package.')),
      offSection(q, pick),
      off.detail ? h('div', { class: 'loading-veil' }, h('div', { class: 'veil-box' },
        h('span', null, tr('Lade Nährwerte …', 'Loading nutrition …')),
        h('button', { class: 'btn text', onclick: cancelDetail }, tr('Abbrechen', 'Cancel')))) : null),
    // Name aus der Suche vorbelegen, danach direkt als Zutat übernehmen
    fab: h('div', { style: 'display:contents' },
      roundAdd(() => foodDialog(null, pick, q.trim(), null, cat), tr('Neues Lebensmittel', 'New food'))),
  });
}

/** app.js, Zurück: über eine Kategorie-Karte geöffnete Liste → zurück zur Übersicht, Filter + Suche leeren (true = erledigt) */
export function ingredientGroupBack() {
  if (!ingredientUi.fromCat) return false;
  ingredientUi.fromCat = false;
  if (!ingredientUi.cat) return false; // Chip schon von Hand abgewählt → Seite schließen
  Object.assign(ingredientUi, { cat: null, query: '' });
  rerender();
  return true;
}

let afterClose = null;
/** „Zutat wählen“ schließen; `then` läuft erst danach (nach dem Zurück der History, sonst schlösse das den neuen Dialog) */
function closeIngredients(then = null) {
  afterClose = then;
  ingredientUi.fromCat = false; // sonst führte das Zurück nur zur Kategorie-Übersicht
  if (nav.ingredientPick) goBack();
}
/** app.js: Zutatenseite wurde per Zurück geschlossen */
export function ingredientsClosed() {
  ingredientUi.query = '';
  ingredientUi.cat = null;
  ingredientUi.fromCat = false;
  Object.assign(off, { query: null, results: [], loading: false, error: null, detail: false, gen: off.gen + 1 });
  const fn = afterClose;
  afterClose = null;
  fn?.();
}

export function mealEditorScreen() {
  if (!draft) newDraft(store.meal(nav.mealEdit), null);
  const original = draft.id ? store.meal(draft.id) : null;
  const total = mealTotals(draft.items);
  // gelöschte Lebensmittel werden beim Speichern entfernt
  const validItems = draft.items.filter(it => store.food(it.food));
  const canSave = validItems.length > 0; // Name wird beim Speichern geprüft (kein Neuzeichnen je Buchstabe)
  const close = () => goBack(); // fragt bei Änderungen nach (mealDraftCanLeave)
  const closeNow = () => { leaveOk = true; goBack(); };
  return screen({
    title: original ? tr('Vorlage bearbeiten', 'Edit template') : tr('Neue Vorlage', 'New template'),
    back: true, onBack: close, key: 'meal-editor',
    actions: original ? [iconBtn('delete', () => {
      const r = store.deleteMeal(original.id);
      if (r) undoToast(tr('Vorlage gelöscht', 'Template deleted'), () => store.restoreMeal(r));
      closeNow();
    }, { label: tr('Löschen', 'Delete') })] : [],
    content: h('div', { class: 'stack pad' },
      textField({ id: 'meal-name', label: tr('Name der Mahlzeit', 'Meal name'), value: draft.name, oninput: v => { draft.name = v; } }),
      h('div', { class: 'meal-slots' }, MEAL_SLOTS.map(s => chip(slotFull(s), draft.slot === s, () => { draft.slot = s; rerender(); }))),
      h('label', { class: 'meal-category' },
        draft.category ? tr('Kategorie', 'Category') + ' · ' + catLabel(draft.category) :
          tr(`Kategorie automatisch nach den Zutaten: ${catLabel(autoMealCategory(validItems))}`, `Category from the ingredients: ${catLabel(autoMealCategory(validItems))}`),
        icon('chevron', 18),
        h('select', { 'aria-label': tr('Kategorie', 'Category'), onchange: e => { draft.category = e.target.value || null; rerender(); } },
          h('option', { value: '', selected: !draft.category }, tr('Automatisch', 'Automatic')),
          Object.keys(FOOD_CATEGORIES).map(c => h('option', { value: c, selected: draft.category === c }, catLabel(c))))),
      h('div', { class: 'meal-total' },
        h('small', null, plural(validItems.length, tr('Zutat', 'ingredient'), tr('Zutaten', 'ingredients')) + ' · ' +
          fmtW(validItems.reduce((sum, it) => sum + it.grams, 0)) + ' g'),
        h('b', null, fmtNutrients(total.kcal, total.protein))),
      draft.fromLog?.skipped ? muted((() => {
        const count = plural(draft.fromLog.skipped, tr('Eintrag', 'entry'), tr('Einträge', 'entries'));
        const kcal = fmtKcal(draft.fromLog.skippedKcal);
        return tr(`⚠ Nicht übernommen: ${count} ohne Lebensmittel (${kcal} kcal, z. B. „Nur kcal“)`, `⚠ Not included: ${count} without a food (${kcal} kcal, e.g. "Calories only")`);
      })(), 'small') : null,
      draft.items.map((it, i) => {
        const f = store.food(it.food);
        return h('div', { class: 'card food-option' },
          h('button', { class: 'grow row', onclick: () => f && amountDialog(f, it.grams, tr('Übernehmen', 'Apply'), g => { draft.items[i] = { ...it, grams: g }; rerender(); }) },
            foodBadge(f ? FOOD_CATEGORIES[catOf(f)][0] : '–'),
            h('span', { class: 'grow food-copy' }, h('b', null, f?.name ?? tr('(gelöscht)', '(deleted)')),
            h('small', { class: 'muted' }, `${fmtW(it.grams)} g` + (f ? ' · ' + fmtNutrients(kcalFor(f, it.grams), proteinFor(f, it.grams)) : '')))),
          iconBtn('close', () => { draft.items.splice(i, 1); rerender(); }, { label: tr('Entfernen', 'Remove'), cls: 'muted' }));
      }),
      h('button', { class: 'btn outline wide', onclick: () => go({ ingredientPick: true }) }, icon('add', 18), tr('Zutat hinzufügen', 'Add ingredient'))),
    bottom: h('div', { class: 'bottom-actions safe' },
      h('button', { class: 'btn outline grow', onclick: close }, tr('Abbrechen', 'Cancel')),
      h('button', { class: 'btn grow', disabled: !canSave, onclick: () => {
        if (!draft.name.trim()) { toast(tr('Bitte einen Namen eingeben.', 'Please enter a name.')); document.getElementById('meal-name')?.focus(); return; }
        store.saveMeal({ id: draft.id, name: draft.name.trim(), items: validItems, ...(draft.slot ? { slot: draft.slot } : {}), ...(draft.category ? { category: draft.category } : {}) });
        closeNow();
      } }, tr('Speichern', 'Save'))),
  });
}

/**
 * Zurück aus dem Editor (app.js): ohne Änderungen bzw. nach Speichern sofort (Entwurf verwerfen, true),
 * sonst Nachfrage „Änderungen verwerfen?“ und false (Zurück wird abgefangen).
 */
export function mealDraftCanLeave() {
  if (leaveOk || !draft || draftKey(draft) === draftStart) { draft = null; leaveOk = false; return true; }
  openDialog(() => dialog(tr('Änderungen verwerfen?', 'Discard changes?'),
    h('p', null, tr('Die Vorlage wurde noch nicht gespeichert.', 'The template hasn’t been saved yet.')), [
      { label: tr('Weiter bearbeiten', 'Keep editing'), onClick: closeDialog },
      { label: tr('Verwerfen', 'Discard'), danger: true, onClick: () => { closeDialog(); leaveOk = true; goBack(); } },
    ], closeDialog));
  return false;
}
