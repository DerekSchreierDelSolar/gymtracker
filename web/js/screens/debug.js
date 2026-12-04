// Debug-Menü (Roadmap 67) – entspricht Debug.kt. Nur sichtbar mit ?debug auf dem lokalen Test-Server (oder solange die App-Uhr verstellt ist).
// Texte bewusst ohne tr(): reines Entwickler-Werkzeug, wird nicht übersetzt.

import { store, MEAL_SLOTS } from '../store.js';
import { nowMs, clockOffset, setClockOffset, fmtDateTime, fmtDuration, startOfWeek, catalogEntry, equipmentOf, isCardio, isTimed, roundPlate, tr } from '../core.js';
import { TEMPLATES } from '../data.js';
import { h, toast, resetHints, dialog } from '../ui.js';
import { openDialog, closeDialog, rerender } from '../nav.js';
import { screen } from '../layout.js';
import { weekdayShort, weekdayOf, dueToday, planPick } from '../stats.js';

/** Lokaler Test-Server (serve.mjs: localhost, Emulator 10.0.2.2, Handy im WLAN) – nicht die veröffentlichte Seite (GitHub Pages) */
const isLocal = () => /^(localhost|127\.|10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.|\[::1\]$)/.test(location.hostname);

/**
 * Debug-Menü anbieten? ?debug in der URL, aber nur auf dem lokalen Test-Server (Testdaten/Uhr sollen in der veröffentlichten
 * Version nicht erreichbar sein). Ist die Uhr verstellt, immer – damit man sie zurückstellen kann.
 */
export const debugEnabled = () => (isLocal() && new URLSearchParams(location.search).has('debug')) || clockOffset() !== 0;

const BACKUP_KEY = 'gym_data_before_testdata';
const DAY = 24 * 3600 * 1000, MIN = 60 * 1000;

/** Kleine rote Plakette oben, solange die App-Uhr verstellt ist. */
export function debugClockBadge() {
  if (clockOffset() === 0) return '';
  return h('div', { class: 'debug-clock' }, '🕒 ' + weekdayShort(weekdayOf(nowMs())) + ' ' + fmtDateTime(nowMs()));
}

/** Uhr stellen (null = echte Zeit) und neu laden, damit alle Bildschirme den neuen Tag sehen. */
function setClock(t) {
  setClockOffset(t == null ? 0 : t - Date.now());
  location.reload();
}

const dayStart = t => { const d = new Date(t); d.setHours(0, 0, 0, 0); return d.getTime(); };
const at = (day, hh, mm) => { const d = new Date(day); d.setHours(hh, mm, 0, 0); return d.getTime(); };

/** Seed-Zufall (mulberry32) – gleiche Testdaten bei jedem Aufruf */
function random(seed) {
  return () => {
    seed |= 0; seed = seed + 0x6D2B79F5 | 0;
    let t = Math.imul(seed ^ seed >>> 15, 1 | seed);
    t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t;
    return ((t ^ t >>> 14) >>> 0) / 4294967296;
  };
}

function baseWeight(eq) {
  switch (eq) {
    case 'LANGHANTEL': return 40;
    case 'KURZHANTEL': case 'KETTLEBELL': return 12;
    case 'MASCHINE': return 35;
    case 'KABEL': return 20;
    case 'KOERPER': case 'BAND': case 'CARDIO_GERAET': return 0;
    default: return 20;
  }
}

/**
 * Testdaten wie TestData.generate in Debug.kt: ersetzt Sätze, Trainings, Gewicht, Maße und Ernährungs-Tagebuch durch ~6 Monate
 * erfundene Daten (Mo/Mi/Fr, Woche 10 ohne Training, steigende Gewichte); Workouts (sonst 3 Vorlagen), Lebensmittel, Ziele bleiben.
 */
export function generateTestData(root, now, seed = 42) {
  const rnd = random(seed);
  const int = n => Math.floor(rnd() * n);
  let usable = (root.workouts ?? []).filter(w => w.exercises?.length > 0);
  if (!usable.length) {
    usable = TEMPLATES.slice(0, 3).map((t, i) => ({ id: now + i, name: tr(t.de, t.en), exercises: [...t.exercises], targets: {} }));
    root.workouts = usable;
  }
  const start = startOfWeek(now) - 25 * 7 * DAY, span = now - start;
  const sets = [], sessions = [];
  let k = 0;
  for (let week = 0; week < 26; week++) {
    if (week === 9) continue; // eine Woche Lücke → Joker
    for (const dayOffset of [0, 2, 4]) {
      if (rnd() < 0.1) continue;
      const day = dayStart(start + (week * 7 + dayOffset) * DAY + 12 * 3600 * 1000);
      const begin = rnd() < 0.05 ? day + (6 * 60 + 30) * MIN : day + 18 * 60 * MIN + int(60) * MIN;
      if (begin + 90 * MIN > now) continue;
      const w = usable[k++ % usable.length];
      const targets = w.targets ?? {};
      const progress = (begin - start) / span;
      let t = begin;
      const add = (ex, weight, reps, type = null, rir = null, minutes = 2.5) => {
        t += Math.round(minutes * MIN);
        sets.push({ id: t, exercise: ex, weight, reps, time: t, ...(type ? { type } : {}), ...(rir != null ? { rir } : {}) });
      };
      for (const ex of w.exercises) {
        const cat = catalogEntry(ex);
        if (cat && isCardio(cat.group)) { const m = 20 + int(16); add(ex, 0, m, null, null, m); }
        else if (isTimed(ex)) for (let i = 0; i < 3; i++) add(ex, 0, 30 + Math.round(progress * 6) * 5, null, null, 2);
        else {
          const base = baseWeight(cat?.equipment ?? equipmentOf(ex));
          const weight = base > 0 ? roundPlate(base * (1 + 0.3 * progress)) : 0;
          if (weight > 0) add(ex, roundPlate(weight * 0.5), 10, 'WARMUP', null, 2);
          const n = targets[ex] > 0 ? targets[ex] : 3;
          for (let i = 0; i < n; i++) add(ex, weight, 8 + int(5), null, rnd() < 0.3 ? 1 + int(3) : null);
        }
        t += MIN;
      }
      sessions.push({ id: begin, workoutId: w.id, workoutName: w.name, exercises: [...w.exercises], start: begin, end: t + 3 * MIN, targets });
    }
  }
  root.sets = sets;
  root.sessions = sessions;

  root.weights = [];
  for (let d = start; d < now; d += 3 * DAY) {
    const time = dayStart(d) + (7 * 60 + 30) * MIN;
    if (time < now) root.weights.push({ time, kg: Math.round((86 - 5 * (d - start) / span + (rnd() - 0.5) * 0.8) * 10) / 10 });
  }
  root.measures = [];
  for (let d = start; d < now; d += 28 * DAY) {
    const p = (d - start) / span, time = dayStart(d) + 8 * 60 * MIN;
    root.measures.push({ time, type: 'WAIST', value: Math.round((94 - 4 * p) * 10) / 10 });
    root.measures.push({ time: time + MIN, type: 'BODYFAT', value: Math.round((22 - 3 * p) * 10) / 10 });
  }
  const meals = [['BREAKFAST', 8 * 60, 450], ['LUNCH', 12 * 60 + 30, 700], ['SNACK', 16 * 60, 200], ['DINNER', 19 * 60, 750]];
  root.foodLog = [];
  for (let back = 20; back >= 0; back--) {
    const day = dayStart(now - back * DAY);
    for (const [slot, minute, kcal0] of meals) {
      const time = day + minute * MIN;
      if (time > now || !MEAL_SLOTS.includes(slot)) continue;
      const kcal = Math.round(kcal0 * (0.85 + rnd() * 0.3));
      root.foodLog.push({ id: time, time, slot, name: 'Testeintrag', kcal, protein: Math.round(kcal * 0.07) });
    }
  }
  return root;
}

/** Nachfrage vor dem Ersetzen der Daten */
function confirmTestData() {
  const has = localStorage.getItem(BACKUP_KEY) != null;
  openDialog(() => dialog('Testdaten erzeugen?',
    h('p', null, has ? 'Ersetzt Sätze, Trainings, Gewicht, Maße und Tagebuch. Die vorhandene Sicherung (Stand vor den ersten Testdaten) bleibt erhalten.'
      : 'Ersetzt deine Sätze, Trainings, Gewicht, Maße und Tagebuch. Der jetzige Stand wird vorher gesichert.'),
    [{ label: 'Abbrechen', onClick: closeDialog }, { label: 'Ersetzen', onClick: () => { closeDialog(); applyTestData(); } }], closeDialog));
}

/** Testdaten einspielen; eine vorhandene Sicherung bleibt (sonst überschriebe ein zweites Erzeugen die echten Daten) */
function applyTestData() {
  const json = store.exportJson();
  if (localStorage.getItem(BACKUP_KEY) == null) localStorage.setItem(BACKUP_KEY, json);
  store.importJson(JSON.stringify(generateTestData(JSON.parse(json), nowMs())));
  toast(`Testdaten erzeugt: ${store.sessions.length} Trainings, ${store.sets.length} Sätze`);
}

function restoreTestData() {
  const json = localStorage.getItem(BACKUP_KEY);
  if (!json) return;
  store.importJson(json);
  localStorage.removeItem(BACKUP_KEY); // verbraucht – nächstes Erzeugen sichert neu
  rerender();
  toast('Stand vor den Testdaten wiederhergestellt');
}

const card = (title, ...content) => h('div', { class: 'card pad debug-card' }, h('b', null, title), ...content);
const btn = (label, onclick, cls = 'outline') => h('button', { class: `btn ${cls}`, onclick }, label);
const row = (...buttons) => h('div', { class: 'debug-row' }, ...buttons);

export function debugScreen() {
  const now = nowMs();
  const year = new Date(now).getFullYear();
  const nextMonth = new Date(now); nextMonth.setMonth(nextMonth.getMonth() + 1, 1);
  return screen({
    title: '🛠 Debug', back: true, key: 'debug',
    content: h('div', { class: 'stack pad' },
      card('🕒 App-Uhr',
        h('p', null, h('b', null, 'App: ' + weekdayShort(weekdayOf(now)) + ' ' + fmtDateTime(now))),
        clockOffset() !== 0 ? h('small', { class: 'muted' }, 'Echt: ' + fmtDateTime(Date.now()) + ' · Abstand ' + fmtDuration(Math.abs(clockOffset()))) : null,
        h('small', { class: 'muted' }, 'Ändern lädt die App neu. Neue Sätze/Trainings bekommen die App-Zeit.'),
        row(
          btn('−1 Tag', () => setClock(now - DAY)),
          btn('+1 Std', () => setClock(now + 3600 * 1000)),
          btn('+1 Tag', () => setClock(now + DAY)),
          btn('+1 Woche', () => setClock(now + 7 * DAY)),
          h('label', { class: 'btn outline debug-date' }, 'Datum wählen …',
            h('input', { type: 'date', onchange: e => {
              if (!e.target.value) return;
              const d = new Date(now), [y, m, dd] = e.target.value.split('-').map(Number);
              setClock(new Date(y, m - 1, dd, d.getHours(), d.getMinutes()).getTime());
            } })),
          btn('Silvester 23:55', () => setClock(new Date(year, 11, 31, 23, 55).getTime())),
          btn('1. Januar 9:00', () => setClock(new Date(year + 1, 0, 1, 9, 0).getTime())),
          btn('Nächster Montag 8:00', () => setClock(at(startOfWeek(now) + 7 * DAY + 12 * 3600 * 1000, 8, 0))),
          btn('Monatserster 9:00', () => setClock(at(nextMonth.getTime(), 9, 0))),
          btn('Früh 6:30', () => setClock(at(now, 6, 30))),
          btn('Spät 21:30', () => setClock(at(now, 21, 30))),
          clockOffset() !== 0 ? btn('✓ Echte Zeit', () => setClock(null), '') : null)),
      card('🧪 Testdaten',
        h('p', null, 'Ersetzt Sätze, Trainings, Gewicht, Maße und Ernährungs-Tagebuch durch ~6 Monate erfundene Daten ' +
          '(Mo/Mi/Fr, steigende Gewichte, eine Lücken-Woche). Workouts, Lebensmittel, Ziele und Einstellungen bleiben. ' +
          `Vorher wird der Stand im localStorage unter ${BACKUP_KEY} gesichert (eine vorhandene Sicherung bleibt).`),
        row(btn('6 Monate Testdaten erzeugen', confirmTestData, ''),
          localStorage.getItem(BACKUP_KEY) ? btn('Stand vor den Testdaten wiederherstellen', restoreTestData) : null)),
      card('🔔 Auslösen',
        h('small', { class: 'muted' }, 'Erinnerung und Pausen-Benachrichtigung gibt es nur in Android.'),
        row(btn('Vorschlag „Heute dran“ zeigen', () => {
          const w = dueToday(store) ?? planPick(store)?.workout;
          toast(w ? `${planPick(store)?.title ?? 'Heute dran'}: ${w.name}` : 'Kein Workout geplant');
        }))),
      card('🧹 Sonstiges',
        row(btn('Bedienhinweise zurücksetzen', () => { resetHints(); toast('Hinweise werden wieder gezeigt'); }),
          btn('Zwischenspeicher leeren', () => { store.invalidate(); toast('Cache geleert'); })),
        h('small', { class: 'muted' }, `${store.sets.length} Sätze · ${store.sessions.length} Trainings · ${store.weights.length} Gewichte · ` +
          `${store.foodLog.length} Ernährungs-Einträge`))),
  });
}
