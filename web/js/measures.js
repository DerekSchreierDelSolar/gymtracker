// Körpermaße + Körperfett (Roadmap Schritt 15) – entspricht Measures.kt.
// store.measures = [{ time, type, value }], älteste zuerst. Körperfett aus Health Connect gibt es nur auf Android.

import { nowMs } from './core.js';
import { store, MEASURE_TYPES } from './store.js';
import { tr, fmtW, fmtDate, fmtShortDate, parseNum } from './core.js';
import { h, chip, textField, dialog, lineChart, dateField, isoDay, timeOfIsoDay, muted, undoToast, toast, iconBtn } from './ui.js';
import { openDialog, closeDialog, rerender } from './nav.js';

const label = t => tr(MEASURE_TYPES[t][3], MEASURE_TYPES[t][4]);
const unit = t => MEASURE_TYPES[t][0];
/** Mess-Anleitung, graue Zeile unter der Eingabe (Roadmap 92, wie MeasureType.hint) */
const hint = t => ({
  WAIST: () => tr('Auf Höhe des Bauchnabels, morgens nüchtern, entspannt ausgeatmet – Bauch nicht einziehen',
    "At navel height, in the morning before eating, relaxed after breathing out – don't pull your belly in"),
  CHEST: () => tr('Über die Brustwarzen, Arme hängen locker, entspannt ausgeatmet', 'Across the nipples, arms hanging loosely, relaxed after breathing out'),
  ARM: () => tr('Dickste Stelle des Oberarms, angespannt (Arm gebeugt) – immer derselbe Arm', 'Thickest part of the upper arm, flexed (arm bent) – always the same arm'),
  ARM_L: () => tr('Dickste Stelle des Oberarms, angespannt (Arm gebeugt)', 'Thickest part of the upper arm, flexed (arm bent)'),
  NECK: () => tr('Knapp unter dem Kehlkopf, Kopf gerade, Schultern locker', 'Just below the larynx, head straight, shoulders relaxed'),
  SHOULDERS: () => tr('Um die breiteste Stelle der Schultern, Arme hängen locker, entspannt ausgeatmet',
    'Around the widest part of the shoulders, arms hanging loosely, relaxed after breathing out'),
  FOREARM: () => tr('Dickste Stelle unterhalb des Ellbogens, Arm gestreckt, Hand locker – immer derselbe Arm',
    'Thickest part below the elbow, arm straight, hand relaxed – always the same arm'),
  FOREARM_L: () => tr('Dickste Stelle unterhalb des Ellbogens, Arm gestreckt, Hand locker', 'Thickest part below the elbow, arm straight, hand relaxed'),
  WRIST: () => tr('Direkt oberhalb des Handgelenkknochens (zum Ellbogen hin)', 'Just above the wrist bone (towards the elbow)'),
  THIGH_L: () => tr('Dickste Stelle, im Stehen, Bein entspannt', 'Thickest part, standing, leg relaxed'),
  CALF: () => tr('Dickste Stelle, im Stehen, Gewicht auf beiden Beinen – immer dasselbe Bein', 'Thickest part, standing, weight on both legs – always the same leg'),
  CALF_L: () => tr('Dickste Stelle, im Stehen, Gewicht auf beiden Beinen', 'Thickest part, standing, weight on both legs'),
  HIP: () => tr('Breiteste Stelle des Gesäßes, Füße zusammen', 'Widest part of the buttocks, feet together'),
  THIGH: () => tr('Dickste Stelle, im Stehen, Bein entspannt – immer dasselbe Bein', 'Thickest part, standing, leg relaxed – always the same leg'),
  BODYFAT: () => tr('Immer gleiche Methode (Waage, Zange) und Tageszeit – Waagen schwanken mit dem Wasserhaushalt',
    'Always the same method (scale, calipers) and time of day – scales vary with your hydration'),
})[t.endsWith('_R') ? t.slice(0, -1) + 'L' : t]() + (unit(t) === 'cm' ? tr('. Maßband waagerecht, anliegend, nicht einschnüren.', '. Tape level and snug, not tight.') : '.');
const valid = (t, v) => v != null && v >= MEASURE_TYPES[t][1] && v <= MEASURE_TYPES[t][2];

const ui = { type: 'WAIST', input: '' };

/** Sichtbare Chips: Standard-Maße + alle schon gemessenen + das gewählte (Roadmap 42, wie visibleMeasureTypes) */
export function visibleMeasureTypes(selected) {
  const used = new Set(store.measures.map(m => m.type));
  return Object.keys(MEASURE_TYPES).filter(k => MEASURE_TYPES[k][6] || used.has(k) || k === selected);
}

/** „＋ Weitere“: übrige Maße nach Rumpf/Arme/Beine */
function moreDialog(visible) {
  const rest = Object.keys(MEASURE_TYPES).filter(k => !visible.includes(k));
  const groups = [tr('Rumpf', 'Torso'), tr('Arme', 'Arms'), tr('Beine', 'Legs')];
  openDialog(() => dialog(tr('Weitere Maße', 'More measurements'),
    groups.map((g, i) => (keys => (keys.length ? [h('h4', { class: 'measure-group' }, g),
      h('div', { class: 'chips wrap' }, keys.map(k => chip(label(k), false, () => { closeDialog(); ui.type = k; ui.input = ''; rerender(); })))] : null))(
      rest.filter(k => MEASURE_TYPES[k][5] === i))),
    [{ label: tr('Abbrechen', 'Cancel'), onClick: closeDialog }], closeDialog));
}

function editDialog(m) {
  const st = { text: fmtW(m.value), day: isoDay(m.time) };
  openDialog(() => {
    const v = parseNum(st.text);
    const ok = valid(m.type, v);
    return dialog(tr(`${label(m.type)} bearbeiten`, `Edit ${label(m.type)}`), [
      textField({ id: 'measure-edit', label: `${label(m.type)} (${unit(m.type)})`, value: st.text, inputmode: 'decimal', error: ok ? null : ' ',
        oninput: x => { st.text = x; rerender(); } }),
      h('label', { class: 'date-row' }, dateField({ id: 'measure-edit-date', value: st.day, max: isoDay(nowMs()), onchange: x => { st.day = x; } })),
    ], [
      { label: tr('Löschen', 'Delete'), danger: true, onClick: () => { closeDialog(); store.deleteMeasure(m); undoToast(tr('Eintrag gelöscht', 'Entry deleted'), () => store.restoreMeasure(m)); } },
      { label: tr('Speichern', 'Save'), disabled: !ok, onClick: () => {
        closeDialog();
        store.updateMeasure(m, v, st.day === isoDay(m.time) ? m.time : timeOfIsoDay(st.day));
      } },
    ], closeDialog);
  });
}

/** Karte „Körpermaße“ im Tab Körper (wie MeasuresCard). */
export function measuresCard() {
  const t = ui.type;
  const list = store.measures.filter(m => m.type === t);
  const last = list.at(-1);
  const latest = new Map(store.measures.map(m => [m.type, m.value]));
  const add = () => {
    const v = parseNum(ui.input);
    if (!valid(t, v)) { toast(tr(`Bitte einen Wert zwischen ${MEASURE_TYPES[t][1]} und ${MEASURE_TYPES[t][2]} ${unit(t)} eingeben.`, `Please enter a value between ${MEASURE_TYPES[t][1]} and ${MEASURE_TYPES[t][2]} ${unit(t)}.`)); return; }
    ui.input = '';
    document.activeElement?.blur();
    store.addMeasure(t, v);
  };
  let body, summary;
  if (!list.length) {
    body = muted(t === 'BODYFAT' ? tr('Noch kein Wert. In der Android-App kommt das Körperfett auch automatisch über Health Connect.', 'No value yet. In the Android app body fat also comes in automatically via Health Connect.')
      : tr('Noch kein Wert.', 'No value yet.'), 'small');
  } else {
    const first = list[0];
    const diff = last.value - first.value;
    const shown = list.slice(-30);
    summary = h('div', { class: 'measure-now' },
      h('small', null, label(t) + ' · ' + fmtDate(last.time)),
      h('b', null, `${fmtW(last.value)} ${unit(t)}`),
        h('div', { class: 'measure-deltas' },
          list.length >= 2 ? h('small', { class: 'muted' }, fmtDelta(diff, v => `${fmtW(v)} ${unit(t)}`) + ' ' + tr('seit ', 'since ') + fmtDate(first.time)) : null,
          // Δ zur vorherigen Messung (Roadmap 93), neutral grau
          (p => (p ? h('small', { class: 'muted' }, p) : null))(previousDeltaText(list.map(m => [m.time, m.value]), v => `${fmtW(v)} ${unit(t)}`))));
    body = [
      lineChart(shown.map(m => m.value), unit(t), i => editDialog(shown[i])),
      h('div', { class: 'axis' }, h('small', null, fmtShortDate(shown[0].time)), shown.length > 1 ? h('small', null, fmtShortDate(shown.at(-1).time)) : null),
    ];
  }
  return h('div', { class: 'card pad-m measures-card' },
    h('h3', null, tr('📏 Körpermaße', '📏 Body measurements')),
    // umbrechend statt scrollend, damit „＋ Weitere“ sichtbar bleibt
    (visible => h('div', { class: 'chips wrap' }, visible.map(k => chip(label(k) + (latest.has(k) ? " · " + fmtW(latest.get(k)) + " " + unit(k) : ""), k === t, () => { ui.type = k; ui.input = ''; rerender(); })),
      visible.length < Object.keys(MEASURE_TYPES).length ? chip(tr('＋ Weitere', '＋ More'), false, () => moreDialog(visible)) : null))(visibleMeasureTypes(t)),
    summary,
    h('div', { class: 'row measure-entry' },
      textField({ id: 'measure-in', label: `${label(t)} (${unit(t)})` + (last ? tr(' · zuletzt ', ' · last ') + fmtW(last.value) : ''), value: ui.input, inputmode: 'decimal',
        oninput: v => { ui.input = v; }, onenter: add }),
      h('button', { class: 'btn', onclick: add }, tr('Eintragen', 'Log'))),
    muted('📐 ' + hint(t), 'small'),
    body);
}

// ---------- BMI + FFMI (Roadmap 94) und Δ zur vorherigen Messung (Roadmap 93), wie BodyIndex.kt ----------
export const FFMI_FAT_DAYS = 30;
export const bmiOf = (kg, heightCm) => kg / (heightCm / 100) ** 2;
/** Normierter FFMI: fettfreie Masse / m² + 6,1 × (1,8 − m) */
export const ffmiOf = (kg, heightCm, fat) => { const m = heightCm / 100; return kg * (1 - fat / 100) / m ** 2 + 6.1 * (1.8 - m); };

/** { bmi, ffmi, fat } aus letztem Gewicht, Größe (Profil) und Körperfett (≤ 30 Tage); null ohne Gewicht oder Größe */
export function bodyIndex() {
  const kg = store.weights.at(-1)?.kg;
  const height = store.profile.height;
  if (kg == null || !height) return null;
  const f = store.measures.filter(m => m.type === 'BODYFAT').at(-1);
  const fat = f && nowMs() - f.time <= FFMI_FAT_DAYS * 86400000 ? f.value : null;
  return { bmi: bmiOf(kg, height), ffmi: fat != null ? ffmiOf(kg, height, fat) : null, fat };
}

/** „+0,4 cm“ / „±0 cm“: Vorzeichen nach dem Runden; fmt formatiert den Betrag samt Einheit (Gewicht: fmtKg wegen lbs) */
export function fmtDelta(diff, fmt) {
  const r = Math.round(Math.abs(diff) * 10) / 10;
  return (r === 0 ? '±' : diff > 0 ? '+' : '−') + fmt(r);
}

/** „−0,2 kg zur vorherigen Messung (02.12.2026)“ – erst ab 3 Werten; values = [[time, value], …] */
export function previousDeltaText(values, fmt) {
  if (values.length < 3) return null;
  const [prevTime, prev] = values.at(-2);
  const d = fmtDelta(values.at(-1)[1] - prev, fmt);
  return tr(`${d} zur vorherigen Messung (${fmtDate(prevTime)})`, `${d} vs. previous entry (${fmtDate(prevTime)})`);
}

const round1 = v => Math.round(v * 10) / 10;

/** Zeile „BMI 24,1 · FFMI 21,3 ⓘ“ in der Gewichtskarte */
export function bodyIndexLine() {
  if (!store.weights.length) return null;
  const idx = bodyIndex();
  const text = !idx ? tr('BMI/FFMI: Größe unter Einstellungen → Profil eintragen', 'BMI/FFMI: add your height under Settings → Profile')
    : idx.ffmi == null ? `BMI ${fmtW(round1(idx.bmi))} · ` + tr('FFMI braucht einen Körperfett-Wert', 'FFMI needs a body fat value')
      : `BMI ${fmtW(round1(idx.bmi))} · FFMI ${fmtW(round1(idx.ffmi))}`;
  const info = () => openDialog(() => dialog('BMI & FFMI', h('div', null,
    h('p', null, tr('BMI = Gewicht ÷ Größe². Er unterscheidet nicht zwischen Muskeln und Fett – mit viel Muskulatur ist er schnell „hoch“, ohne dass das etwas Schlechtes bedeutet.',
      "BMI = weight ÷ height². It doesn't distinguish muscle from fat – with a lot of muscle it quickly looks 'high' without that meaning anything bad.")),
    h('p', null, tr('FFMI = fettfreie Masse ÷ Größe² (auf 1,80 m normiert). Er zeigt, wie viel Muskulatur du im Verhältnis zur Größe hast. Grobe Einordnung für Männer: ~18–20 durchschnittlich trainiert, 20–22 gut trainiert, 22–25 sehr gut trainiert; bei Frauen etwa 3 Punkte weniger.',
      'FFMI = fat-free mass ÷ height² (normalised to 1.80 m). It shows how much muscle you carry relative to your height. Rough guide for men: ~18–20 average trained, 20–22 well trained, 22–25 very well trained; for women about 3 points lower.')),
    h('p', null, tr('Größe kommt aus dem Profil (Einstellungen), Körperfett aus den Körpermaßen bzw. Health Connect (höchstens 30 Tage alt).',
      'Height comes from your profile (Settings), body fat from body measurements or Health Connect (at most 30 days old).'))),
  [{ label: 'OK', onClick: closeDialog }], closeDialog));
  return h('div', { class: 'row body-index' }, h('small', { class: 'muted grow' }, text), iconBtn('info', info, { label: 'BMI & FFMI', cls: 'info-btn accent' }));
}
