// Trainingsmodus und Trainingsübersicht – entspricht TrainingScreen.kt und SummaryScreen.kt.

import { nowMs } from '../core.js';
import { wikiButton, safetyLine } from '../wiki.js';
import { similarExercises } from '../wizard.js';
import { heatCard, regionScore } from '../bodymap.js';
import { store } from '../store.js';
import { fmtVol, fmtKg,
  tr, exName, fmtSet, fmtW, fmtVolume, fmtKcal, fmtDate, fmtDateTime, fmtDuration, fmtTime, fmtShortDate, plural, isCardio, isTimed,
  goalCompletion, completionColor, dayKey, fmtSeconds, isWork, isTop, setTypeShort,
  sortByName, favoritesFirst, GROUP_KEYS, groupLabel, groupColor,
} from '../core.js';
import { sessionStats, maxHeartRate, heartZoneMinutes, heartZoneNames, setHeartRates } from '../stats.js';
import { exerciseIconHtml, exerciseImageUrl, muscleIconHtml } from '../pictograms.js';
import { statusNotice,
  h, chip, dialog, statBox, chartCard, horizontalBars, historyBars, lineChart, percentRing, onTick, muted, icon, iconBtn, showHint, hintUsed, toast, restSoundOn, textField, categoryRow,
} from '../ui.js';
import { nav, update, go, openDialog, closeDialog, onSwipe, rerender, emptyFilter } from '../nav.js';
import { matches } from '../filter.js';
import { machineHint, studioAllows, studioChip } from '../machines.js';
import { groupVariants, variantGroupRow, variantLabel } from '../variants.js';
import { isFav, nameWithStar } from '../favorites.js';
import { FREE_WORKOUT_ID, allExerciseNames, freeAddPage, saveAsWorkoutButton } from '../free.js';
import { screen } from '../layout.js';
import { setInput, setRows, historyDayCard, recordLine, noteButton } from './exercise.js';
import { achievements } from '../achievements.js';
import { achievementsCard, celebrateOnce } from '../celebration.js';
import { quoteFor, quoteBubble } from '../quotes.js';
import { explain, explainable } from '../explain.js';
import { supersetOf, supersetNext, supersetHint } from '../supersets.js';
import { repSchemeFor, schemeShort, schemeRepsFor, estimatedRepGoal, goalCredit } from '../repscheme.js';
import { loadTarget } from '../stats.js';
import { applyWeight, HINT_UNTIL_SETS } from './exercise.js';

// ---------- Ton, Vibration, Bildschirm an ----------

let audio = null;
/** Muss in einem Tipp-Ereignis aufgerufen werden – iOS erlaubt Ton erst nach einer Nutzeraktion. */
export function unlockAudio() {
  try {
    audio ??= new (window.AudioContext || window.webkitAudioContext)();
    if (audio.state === 'suspended') audio.resume();
  } catch { /* kein Ton verfügbar */ }
}
function beep(freq, ms, at = 0) {
  if (!audio) return;
  const t = audio.currentTime + at;
  const o = audio.createOscillator(), g = audio.createGain();
  o.frequency.value = freq;
  g.gain.setValueAtTime(0.0001, t);
  g.gain.exponentialRampToValueAtTime(0.4, t + 0.01);
  g.gain.exponentialRampToValueAtTime(0.0001, t + ms / 1000);
  o.connect(g).connect(audio.destination);
  o.start(t); o.stop(t + ms / 1000 + 0.02);
}
// Ton nur, wenn in den Einstellungen an (restSoundOn, ui.js); Vibration, wo der Browser sie kann
const tick = () => { if (restSoundOn()) beep(880, 80); navigator.vibrate?.(40); };
const alarm = () => { if (restSoundOn()) { beep(1046, 250); beep(1046, 250, 0.4); } navigator.vibrate?.([300, 150, 300]); };

let wakeLock = null;
async function keepScreenOn(on) {
  try {
    if (on && !wakeLock && 'wakeLock' in navigator && document.visibilityState === 'visible') {
      wakeLock = await navigator.wakeLock.request('screen');
      wakeLock.addEventListener('release', () => { wakeLock = null; });
    } else if (!on && wakeLock) {
      await wakeLock.release(); wakeLock = null;
    }
  } catch { /* nicht unterstützt */ }
}
// Nach dem Zurückkehren in die App die Sperre erneut anfordern
document.addEventListener('visibilitychange', () => { if (nav.trainingStart != null && nav.trainingOpen) keepScreenOn(true); });

// ---------- Pausen-Timer ----------

/** Pause nach einem Satz: eigene Pause der Übung bzw. Standard (Roadmap 28); bei Supersätzen die der letzten Übung */
function startRest(w, name) {
  unlockAudio();
  const sec = store.restFor(w, name);
  if (sec <= 0) return;
  const total = sec * 1000;
  update({ restEnd: nowMs() + total, restTotal: total });
}
function adjustRest(delta) {
  if (nav.restEnd == null) return;
  const end = nav.restEnd + delta;
  if (end <= nowMs()) update({ restEnd: null });
  else update({ restEnd: end, restTotal: Math.max(nav.restTotal + delta, end - nowMs()) });
}

// ---------- Drei Kreise pro Übung: Wiederholungen · Pause · Sätze (wie CircleStat in TrainingScreen.kt) ----------

/** Schlanker Kreis (SVG) mit Wert in der Mitte, Beschriftung darunter. set(progress, value, label, color) aktualisiert ihn. */
function circleStat(big, onClick) {
  const size = big ? 104 : 88, sw = big ? 7 : 5, r = (size - sw) / 2 - 4, c = 2 * Math.PI * r;
  const el = h('div', { class: 'circle-stat' },
    h(onClick ? 'button' : 'div', { class: ['circle', onClick && 'tap'], style: `max-width:${size}px`, onclick: onClick },
      h('span', { html: `<svg viewBox="0 0 ${size} ${size}"><circle cx="${size / 2}" cy="${size / 2}" r="${r}" fill="none" class="c-track" stroke-width="${sw}"/><circle cx="${size / 2}" cy="${size / 2}" r="${r}" fill="none" class="c-arc" stroke-width="${sw}" stroke-linecap="round" transform="rotate(-90 ${size / 2} ${size / 2})"/></svg>` }),
      h('b', { class: big ? 'big' : null })),
    h('small'));
  el.set = (progress, value, label, color) => {
    const p = Math.min(1, Math.max(0, progress));
    const arc = el.querySelector('.c-arc');
    arc.setAttribute('stroke', color);
    arc.setAttribute('stroke-dasharray', `${c * p} ${c}`);
    arc.style.opacity = p > 0 ? 1 : 0;
    el.querySelector('.c-track').setAttribute('stroke', color);
    if (onClick) {
      const button = el.querySelector('.circle');
      button.style.background = 'color-mix(in srgb, ' + color + ' 10%, transparent)';
      button.setAttribute('aria-label', label + ' · ' + value);
    }
    el.querySelector('b').textContent = value;
    el.querySelector('small').textContent = label;
  };
  return el;
}

/** Wiederholungs-Ziel (wie repsGoal in TrainingScreen.kt): [Wert, Beschriftung] oder null. */
/** „🎯 70 % von 1RM 100 kg ≈ 70 kg“ – antippen füllt das kg-Feld (wie LoadTargetLine in RepScheme.kt) */
function loadTargetLine(name, t) {
  const pct = t.pct, orm = fmtKg(t.orm), kg = fmtKg(t.kg);
  return h('button', { class: 'card load-target', onclick: () => applyWeight(name, t.kg) },
    h('span', null, '🎯 ' + (t.setNo ? (n => tr(`Satz ${n}: `, `Set ${n}: `))(t.setNo) : '') + tr(`${pct} % von 1RM ${orm} ≈ ${kg}`, `${pct} % of 1RM ${orm} ≈ ${kg}`)),
    h('small', { class: 'muted' }, tr('Antippen = ins kg-Feld übernehmen', 'Tap to fill the weight field')));
}

function repsGoal(name, before, scheme = null, done = 0) {
  // Wdh.-Schema aus dem Workout (Roadmap 29) statt Schätzung; Pyramide = Ziel des aktuellen Satzes
  if (scheme) {
    if (scheme.kind !== 'PYRAMID') return [schemeShort(scheme), tr('Wdh.-Ziel', 'Rep goal')];
    const n = Math.min(done, scheme.values.length - 1) + 1;
    return [String(schemeRepsFor(scheme, done)), tr(`Wdh. · Satz ${n}`, `Reps · set ${n}`)];
  }
  const prev = store.setsFor(name).filter(s => s.time < before && isTop(s)); // ohne Aufwärm-/Drop-Sätze
  if (!prev.length) return null;
  const lastDay = dayKey(prev[0].time);
  const last = prev.filter(s => dayKey(s.time) === lastDay);
  if (isCardio(store.groupOf(name))) return [String(last.reduce((a, s) => a + s.reps, 0)), tr('Minuten zuletzt', 'Minutes last time')];
  if (isTimed(name)) return [fmtSeconds(Math.max(...last.map(s => s.reps)) + 10), tr('Zeit-Ziel', 'Time goal')];
  return [String(estimatedRepGoal(store, name, before)), tr('Wdh.-Ziel', 'Rep goal')];
}

const REST_OPTIONS = [0, 60, 90, 120, 180];
let lastTickSecond = null;
/**
 * Ablauf der Pause (3-2-1-Ticks, Ton am Ende) – app.js ruft das im Takt auf, auch wenn das Training
 * minimiert ist (wie RestTimerEffect in GymApp).
 */
export function restWatch() {
  if (nav.restEnd == null) return;
  const remaining = nav.restEnd - nowMs();
  if (remaining <= 0) { // Pause vorbei
    alarm();
    lastTickSecond = null;
    update({ restEnd: null });
    return;
  }
  const secLeft = Math.ceil(remaining / 1000);
  if (secLeft <= 3 && secLeft !== lastTickSecond) { lastTickSecond = secLeft; tick(); }
}
/** Mittlerer Kreis: eingestellte Pause (antippen = ändern) bzw. Countdown nach einem Satz (antippen = überspringen). */
function restCircle(w, name) {
  // Freies Training hat kein gespeichertes Workout → Kreis ändert den Standard (wie bisher)
  const free = w.id === FREE_WORKOUT_ID;
  const el = circleStat(true, () => {
    if (nav.restEnd != null && nav.restEnd > nowMs()) { update({ restEnd: null }); return; }
    hintUsed('rest');
    const next = REST_OPTIONS.find(o => o > store.restFor(w, name)) ?? 0;
    if (free) { store.setRest(next); return; }
    store.setExerciseRest(w.id, originalOf(name) ?? name, next);
    // Einmal erklären: gilt nur für diese Übung (bis 1.28 galt der Kreis für alle)
    if (showHint('restExercise')) {
      hintUsed('restExercise');
      toast(tr('Gilt nur für diese Übung. Standard: Einstellungen → Pausen-Timer', 'Only for this exercise. Default: Settings → Rest timer'));
    }
  });
  const refresh = () => {
    const now = nowMs();
    if (nav.restEnd != null && nav.restEnd > now) { // Ton/Vibration am Ende: restWatch()
      const remaining = nav.restEnd - now;
      el.classList.toggle('final', remaining <= 3000);
      el.set(remaining / nav.restTotal, fmtDuration(remaining + 999), tr('Pause', 'Rest'), '#E8703A');
    } else {
      el.classList.remove('final');
      // w wird nach jeder Änderung neu aufgebaut (render) → w.rests ist aktuell
      const sec = free ? store.restSeconds : store.restFor(w, name);
      const own = !free && w.rests?.[name] != null;
      el.set(sec > 0 ? 1 : 0, sec > 0 ? fmtDuration(sec * 1000) : tr('Aus', 'Off'),
        showHint('rest') ? tr('Pause · tippen zum Ändern', 'Rest · tap to change')
          : own ? tr('Pause (Übung) ✎', 'Rest (exercise) ✎') : tr('Pause ✎', 'Rest ✎'), 'var(--primary)');
    }
  };
  refresh();
  onTick(refresh);
  return el;
}

// ---------- Automatisch zur nächsten Übung (Roadmap 33 + 78, wie AutoNext.kt) ----------
// Nach einem Satz: Leiste „Weiter zu: …“ mit 3-s-Countdown + „Abbrechen“, danach Seitenwechsel.
// Auslöser: Supersatz (immer) oder Satzziel erreicht (store.autoNextOn). Abbruch: „Abbrechen“, selbst blättern/wischen
// (anderer Index beim Zeichnen), ins Eingabefeld tippen.

const AUTO_NEXT_MS = 3000;
/** Anstehender Wechsel: { target, superset, from (Index), until, timer } oder null */
let autoNext = null;

function cancelAutoNext() {
  if (!autoNext) return;
  clearTimeout(autoNext.timer);
  autoNext = null;
  document.querySelector('.auto-next')?.remove();
}

/** Nächste offene Übung, wenn `name` gerade ihr Satzziel erreicht hat (ringsum; Ziel 0 löst nie aus und ist nie Ziel) */
function goalNext(w, name, start) {
  const done = e => store.setsBetween(e, start, Infinity).filter(isWork).length;
  const target = store.targetFor(w, name), i = w.exercises.indexOf(name), n = w.exercises.length;
  if (target <= 0 || done(name) !== target || i < 0) return null; // nur beim Erreichen, nicht bei Extra-Sätzen (wie AutoNext.kt)
  for (let k = 1; k < n; k++) {
    const e = w.exercises[(i + k) % n], g = store.targetFor(w, e);
    if (g > 0 && done(e) < g) return e;
  }
  return null;
}

/**
 * Roadmap 80: hat `name` mit diesem Satz genau ihr Satzziel erreicht und sind damit alle Ziele geschafft? (wie allGoalsJustDone)
 * Nur der Übergang zählt → kommt pro Training einmal, ohne Merker. Ziel-Summe 0 / freies Training: nie.
 */
function allGoalsJustDone(w, name, start) {
  if (w.id === FREE_WORKOUT_ID) return false;
  const done = e => store.setsBetween(e, start, Infinity).filter(isWork).length;
  const target = store.targetFor(w, name);
  if (target <= 0 || done(name) !== target) return false;
  return w.exercises.every(e => { const g = store.targetFor(w, e); return g <= 0 || done(e) >= g; });
}

function allGoalsDialog(onFinish) {
  openDialog(() => dialog(tr('Alle Ziele geschafft 🎉', 'All targets done 🎉'),
    h('p', null, tr('Du hast alle Ziel-Sätze erledigt. Training jetzt beenden?', "You've completed all target sets. Finish the workout now?")),
    [{ label: tr('Weitermachen', 'Keep going'), onClick: closeDialog },
     { label: tr('Beenden', 'Finish'), onClick: () => { closeDialog(); onFinish(null); } }], closeDialog));
}

function startAutoNext(w, from, target, superset) {
  cancelAutoNext();
  const until = nowMs() + AUTO_NEXT_MS;
  autoNext = { target, superset, from, until, timer: setTimeout(() => {
    autoNext = null;
    // nur, wenn das Training noch offen ist (nicht minimiert/beendet)
    if (nav.trainingStart != null && nav.trainingOpen && nav.trainingIndex === from) update({ trainingIndex: w.exercises.indexOf(target) });
    else rerender();
  }, AUTO_NEXT_MS) };
  rerender();
}

/** Leiste über „Vorherige / Nächste“ (wie AutoNextBar) */
function autoNextBar() {
  const a = autoNext, left = () => Math.max(0, a.until - nowMs());
  const num = h('b', null, String(Math.ceil(left() / 1000) || 1));
  onTick(() => { if (autoNext === a) num.textContent = String(Math.ceil(left() / 1000) || 1); });
  const name = exName(a.target);
  return h('div', { class: 'auto-next' },
    // Ring per CSS-Animation; negativer Delay setzt sie nach dem Neuzeichnen an der richtigen Stelle fort
    h('span', { class: 'auto-ring', style: `--dur:${AUTO_NEXT_MS}ms;--delay:-${AUTO_NEXT_MS - left()}ms` }, num),
    h('span', { class: 'grow' }, a.superset ? tr(`Supersatz: weiter zu ${name}`, `Superset: on to ${name}`) : tr(`Weiter zu: ${name}`, `Next: ${name}`)),
    h('button', { class: 'btn text', onclick: cancelAutoNext }, tr('Abbrechen', 'Cancel')));
}

// ---------- Trainingsmodus ----------

/** Ab so langer Zeit ohne neuen Satz bietet „Beenden“ an, beim letzten Satz zu enden (wie FORGOTTEN_END_MS in TrainingState.kt). */
const FORGOTTEN_END_MS = 30 * 60_000;

/** Zeitpunkt des letzten Satzes, wenn er mehr als 30 min zurückliegt („Beenden vergessen“), sonst null. */
export function forgottenEnd(exercises, start, now = nowMs()) {
  const last = Math.max(-Infinity, ...exercises.flatMap(e => store.setsBetween(e, start, now).map(s => s.time)));
  return Number.isFinite(last) && now - last > FORGOTTEN_END_MS ? last : null;
}

export function confirmEndTraining(w, onFinish) {
  const lastSet = forgottenEnd(w.exercises, nav.trainingStart);
  openDialog(() => {
    const start = nav.trainingStart;
    const now = nowMs();
    const total = w.exercises.reduce((a, e) => a + store.setsBetween(e, start, Infinity).filter(isWork).length, 0);
    const goalTotal = w.exercises.reduce((a, e) => a + store.targetFor(w, e), 0);
    const goalDone = w.exercises.reduce((a, e) => a + Math.min(store.setsBetween(e, start, Infinity).filter(isWork).length, store.targetFor(w, e)), 0);
    const pct = Math.round(goalCompletion(goalCredits(w, start), goalTotal, total) * 100);
    const setsText = plural(total, tr('Satz', 'set'), tr('Sätze', 'sets')) + tr(' in ', ' in ') + fmtDuration((lastSet ?? now) - start);
    const clock = lastSet != null ? fmtTime(lastSet) : '';
    // Verworfen wird nur ganz ohne Satz – auch reine Aufwärmsätze werden gespeichert (store.finishTraining)
    const anySet = lastSet != null || w.exercises.some(e => store.setsBetween(e, start, Infinity).length);
    return dialog(tr('Training beenden?', 'Finish workout?'),
      h('p', null, !anySet
        ? tr('Du hast noch keinen Satz eingetragen – das Training wird verworfen.', "You haven't logged any sets yet – this workout will be discarded.")
        : goalTotal === 0 ? `${setsText}.`
          : `${setsText} – ` + tr(`${goalDone} von ${goalTotal} Ziel-Sätzen (${pct}\u00A0%).`, `${goalDone} of ${goalTotal} target sets (${pct}\u00A0%).`),
        lastSet != null ? h('small', { class: 'muted', style: 'display:block;margin-top:8px' }, tr(
          `Dein letzter Satz war um ${clock} (vor ${fmtDuration(now - lastSet)}). Soll das Training dort enden? Sonst zählen Dauer und kcal bis jetzt.`,
          `Your last set was at ${clock} (${fmtDuration(now - lastSet)} ago). End the workout there? Otherwise duration and kcal count until now.`)) : null),
      lastSet != null ? [
        { label: tr('Abbrechen', 'Cancel'), onClick: closeDialog },
        { label: tr('Jetzt', 'Now'), onClick: () => { closeDialog(); onFinish(null); } },
        { label: tr(`Um ${clock}`, `At ${clock}`), onClick: () => { closeDialog(); onFinish(lastSet); } },
      ] : [
        { label: tr('Weiter trainieren', 'Keep training'), onClick: closeDialog },
        { label: tr('Beenden', 'Finish'), onClick: () => { closeDialog(); onFinish(null); } },
      ], closeDialog);
  });
}

// Fortschrittsbalken (Roadmap 79, wie LinearProgressIndicator in TrainingScreen.kt): erledigte / alle Ziel-Sätze,
// pro Übung höchstens das Ziel; ohne Ziele bzw. im freien Training keiner. Startet bei der letzten Breite → Übergang beim Neuzeichnen.
let lastGoalPct = null;
/** Angerechnete Ziel-Sätze des laufenden Trainings – mit Wdh.-Schema anteilig (Roadmap 91, wie der Ring in der Übersicht) */
const goalCredits = (w, start) => w.exercises.reduce((a, e) =>
  a + goalCredit(store.setsBetween(e, start, Infinity).filter(isWork), store.targetFor(w, e), repSchemeFor(store, w, e)), 0);

function goalBar(w, start) {
  const total = w.id === FREE_WORKOUT_ID ? 0 : w.exercises.reduce((a, e) => a + store.targetFor(w, e), 0);
  if (total <= 0) { lastGoalPct = null; return null; }
  const done = goalCredits(w, start);
  const pct = Math.min(100, done / total * 100);
  const fill = h('span', { style: `width:${lastGoalPct ?? pct}%;background:${done >= total - 1e-9 ? completionColor(1) : 'var(--primary)'}` });
  if (lastGoalPct != null && lastGoalPct !== pct) requestAnimationFrame(() => requestAnimationFrame(() => { fill.style.width = pct + '%'; }));
  lastGoalPct = pct;
  const label = tr('Ziel-Sätze', 'Target sets');
  return h('div', { class: 'training-progress' }, label,
    h('div', { class: 'training-goal', role: 'progressbar', 'aria-label': label,
      'aria-valuenow': Math.round(pct), 'aria-valuemin': 0, 'aria-valuemax': 100 }, fill),
    h('b', { class: 'accent' }, Math.round(pct) + ' %'));
}

export function trainingScreen(w, onFinish) {
  keepScreenOn(true);
  const start = nav.trainingStart;
  const n = w.exercises.length;
  // Freies Training (free.js): eine Seite mehr am Ende („＋ Übung“, Index n)
  const free = w.id === FREE_WORKOUT_ID;
  const pages = free ? n + 1 : n;
  const index = Math.min(Math.max(0, nav.trainingIndex), Math.max(0, pages - 1));
  const setIndex = i => { if (i >= 0 && i < pages) update({ trainingIndex: i }); };
  const countOf = e => store.setsBetween(e, start, Infinity).filter(isWork).length; // ohne Aufwärmsätze
  const endDialog = () => confirmEndTraining(w, onFinish);

  const name = w.exercises[index];
  const clock = h('span');
  const updateClock = () => { clock.textContent = '⏱ ' + fmtDuration(nowMs() - start); };
  updateClock();
  onTick(updateClock);
  // Anderer Index als beim Start des Countdowns (gewischt, Chip, Knopf) → abbrechen
  if (autoNext && autoNext.from !== index) cancelAutoNext();
  const page = h('div', { class: 'stack pad training-page' }, index >= n ? freeAddPage(w, start) : exercisePage(w, start, name, index, onFinish));
  // Ins Eingabefeld getippt → hier bleiben (pointerdown statt focusin: das Neuzeichnen stellt den Fokus selbst wieder her)
  page.addEventListener('pointerdown', e => { if (e.target.closest('input, textarea')) cancelAutoNext(); });
  onSwipe(page, () => setIndex(index + 1), () => setIndex(index - 1));

  return screen({
    title: index >= n ? w.name : `${index + 1}/${n} · ${w.name}`, subtitle: clock, key: 'training-' + index,
    // Pfeil = Training minimieren (läuft weiter) – wie die Zurück-Geste
    back: true,
    actions: [
      // Workout während des Trainings anpassen – Training läuft weiter
      // freies Training: ＋ springt zur Seite „Übung hinzufügen“
      free ? iconBtn('add', () => setIndex(n), { label: tr('Übung hinzufügen', 'Add exercise') })
        : iconBtn('edit', () => go({ editInTraining: name ?? '', pickGroup: null, pickDetail: null }), { label: tr('Workout bearbeiten', 'Edit workout') }),
      h('button', { class: 'btn text', onclick: endDialog }, tr('Beenden', 'Finish')),
    ],
    top: h('div', { class: 'training-head' },
      goalBar(w, start),
      h('div', { class: 'hscroll' }, w.exercises.map((e, i) => {
        const count = countOf(e), goal = store.targetFor(w, e);
        const done = goal === 0 ? count > 0 : count >= goal;
        // Stand auf einen Blick: ✓ = Ziel erreicht, sonst „2/4“ bzw. „2“ (wie trainingChipLabel in TrainingScreen.kt)
        const el = chip(chipLabel(exName(e), count, goal, done), i === index, () => setIndex(i));
        if (i === index) el.dataset.autoscroll = '1';
        return el;
      }), free ? (el => { if (index >= n) el.dataset.autoscroll = '1'; return el; })(chip(tr('＋ Übung', '＋ Exercise'), index >= n, () => setIndex(n))) : null)),
    content: page,
    bottom: h('div', { class: 'bottom-area' },
      autoNext ? autoNextBar() : null,
      h('div', { class: 'bottom-buttons' },
        h('button', { class: 'btn outline', disabled: index === 0, onclick: () => setIndex(index - 1) }, tr('‹ Vorherige', '‹ Previous')),
        index < pages - 1
          ? h('button', { class: 'btn', onclick: () => setIndex(index + 1) }, free && index === n - 1 ? tr('＋ Übung', '＋ Exercise') : tr('Nächste ›', 'Next ›'))
          : h('button', { class: 'btn', onclick: endDialog }, tr('Training beenden', 'Finish workout')))),
  });
}

function trainingPhoto(name) {
  const src = exerciseImageUrl(name);
  if (!src) return null;
  return h('button', {
    class: 'training-photo', type: 'button', 'aria-expanded': 'false',
    onclick: ({ currentTarget: button }) => {
      button.setAttribute('aria-expanded', String(button.getAttribute('aria-expanded') !== 'true'));
    },
  }, h('img', { src, alt: exName(name) }), icon('chevron', 20));
}

function exercisePage(w, start, name, index, onFinish) {
  const group = store.groupOf(name);
  const cardio = isCardio(group);
  const today = store.setsBetween(name, start, Infinity);
  const target = store.targetFor(w, name);
  const timed = isTimed(name);
  // Frühere Trainings dieser Übung (vor diesem Training), nach Tag gruppiert, neuester zuerst
  const previousDays = new Map();
  for (const s of store.setsFor(name)) if (s.time < start) {
    const d = fmtDate(s.time);
    if (!previousDays.has(d)) previousDays.set(d, []);
    previousDays.get(d).push(s);
  }
  const done = today.filter(isWork).length; // Aufwärmsätze zählen nicht fürs Ziel
  const reached = target > 0 && done >= target;
  const goal = repsGoal(name, start, repSchemeFor(store, w, name), done);
  const reps = circleStat(false, null);
  reps.set(1, goal?.[0] ?? '–', goal?.[1] ?? tr('Wdh.-Ziel', 'Rep goal'), 'var(--primary)');
  const sets = circleStat(false, null);
  sets.set(target > 0 ? done / target : done ? 1 : 0, target > 0 ? `${done}/${target}` : String(done),
    reached ? tr('Ziel erreicht ✓', 'Goal reached ✓') : tr('Sätze erledigt', 'Sets done'), reached ? completionColor(1) : 'var(--primary)');

  return [
    // Übungsname, rechts ⓘ fürs Wiki
    // ⓘ fürs Wiki, ⇄ = für heute eine ähnliche Übung (Workout bleibt unverändert)
    h('div', { class: 'training-title' }, trainingPhoto(name), h('div', { class: 'grow training-name' },
      h('small', { class: 'accent' }, groupLabel(group)), h('h2', null, exName(name))), wikiButton(name),
      iconBtn('swap', () => swapSheet(w, start, name), { label: tr('Übung austauschen', 'Swap exercise'), cls: 'accent' })),
    originalOf(name) ? h('div', { class: 'accent swap-note' }, tr(`Heute statt „${exName(originalOf(name))}“`, `Today instead of "${exName(originalOf(name))}"`)) : null,
    // Sicherheitshinweis bei riskanten Übungen, nur in den ersten Sätzen (Roadmap 44)
    store.setsOf(name).filter(s => s.type !== 'WARMUP').length < HINT_UNTIL_SETS ? safetyLine(name) : null,
    h('div', { class: 'circle-row' }, reps, restCircle(w, name), sets,
      nav.restEnd == null ? null : h('div', { class: 'rest-actions' },
        h('button', { class: 'btn tonal', onclick: () => adjustRest(-15000) }, '−15 s'),
        h('button', { class: 'btn outline', onclick: () => update({ restEnd: null }) }, tr('Überspringen', 'Skip')),
        h('button', { class: 'btn tonal', onclick: () => adjustRest(15000) }, '+15 s'))),
    // Übung in diesem Training noch nicht gemacht → erster Satz „Aufwärmen“
    // % vom 1RM (Roadmap 76): Zielgewicht des nächsten Satzes, antippen = ins kg-Feld
    (lt => (lt ? loadTargetLine(name, lt) : null))(loadTarget(store, w, name, done, start)),
    (ss => (ss ? supersetHint(ss, name) : null))(supersetOf(w, name)), // Supersatz-Hinweis
    setInput(name, () => {
      // Supersatz (supersets.js): direkt zur nächsten Übung der Gruppe, Pause erst nach der letzten
      const warmup = store.setsFor(name)[0]?.type === 'WARMUP';
      const { next, rest } = supersetNext(w, name, start, warmup);
      if (rest) startRest(w, name);
      // Wechsel mit Countdown: Supersatz immer, Satzziel erreicht nur mit Schalter
      const target = next ?? (!warmup && store.autoNextOn ? goalNext(w, name, start) : null);
      if (target) startAutoNext(w, index, target, next != null);
      // Letztes Ziel erreicht → einmal fragen, ob Schluss ist (am selben Schalter wie der Auto-Wechsel)
      if (!warmup && store.autoNextOn && allGoalsJustDone(w, name, start)) { cancelAutoNext(); allGoalsDialog(onFinish); }
    }, today.length ? null : start, start, w.defaultWeights?.[name] ?? null),
    noteButton(name),
    recordLine(store.setsFor(name), cardio, timed),
    today.length ? [h('h2', { class: 'section' }, tr('Heute', 'Today')),
      setRows(today, cardio)] : null,
    // Verlauf: frühere Trainings dieser Übung
    previousDays.size
      ? [h('h2', { class: 'section' }, tr('Verlauf', 'History')),
        [...previousDays.entries()].map(([day, list]) => historyDayCard(day, list, cardio, timed, true))]
      : muted(tr('Erstes Mal – viel Erfolg!', 'First time – good luck!')),
  ];
}

/**
 * Leiste „Training läuft · 12:34“, solange das Training minimiert ist (wie TrainingBar in TrainingScreen.kt).
 * Antippen = zurück ins Training; zeigt auch den Pausen-Countdown.
 */
export function trainingBar(w) {
  const clock = h('b'), rest = h('span', { class: 'tb-rest' });
  const refresh = () => {
    const now = nowMs();
    clock.textContent = tr('Training läuft', 'Workout in progress') + ' · ' + fmtDuration(now - nav.trainingStart);
    const left = nav.restEnd != null ? nav.restEnd - now : 0;
    rest.textContent = left > 0 ? tr('Pause ', 'Rest ') + fmtDuration(left + 999) : '';
  };
  refresh();
  onTick(refresh);
  return h('button', { class: 'training-bar', onclick: () => go({ trainingOpen: true }) },
    icon('play'), h('span', { class: 'tb-text' }, clock, h('small', null, w.name)), rest, icon('chevron'));
}

// ---------- Übersicht nach dem Training ----------

/** Karte „Puls pro Satz“ (wie SetHeartCard in SummaryScreen.kt) */
function setHeartCard(items) {
  const groups = new Map();
  for (const it of items) (groups.get(it.set.exercise) ?? groups.set(it.set.exercise, []).get(it.set.exercise)).push(it);
  const drops = items.filter(i => i.after60 != null).map(i => i.peak - i.after60);
  return chartCard(tr('❤ Puls pro Satz', '❤ Heart rate per set'), tr('Spitze → 1 min später · vor dem nächsten Satz', 'Peak → 1 min later · before the next set'),
    [...groups].map(([ex, list]) => [
      h('b', { class: 'set-heart-ex' }, exName(ex)),
      list.map(i => h('div', { class: 'set-heart-row' },
        h('small', { class: 'muted set-heart-label' }, i.label),
        h('span', { class: 'grow' }, `${i.peak}` + (i.after60 != null ? ` → ${i.after60} (−${i.peak - i.after60})` : '') + ' bpm'),
        i.beforeNext != null ? h('small', { class: i.recovered === false ? 'error' : 'muted' },
          (i.recovered === false ? '⚠ ' : '') + tr(`vor nächstem: ${i.beforeNext}`, `before next: ${i.beforeNext}`)) : null)),
    ]),
    drops.length ? h('small', null, tr(`Ø Erholung 1 min nach dem Satz: −${Math.round(drops.reduce((a, b) => a + b, 0) / drops.length)}\u00A0bpm (über 12 normal, ab 20 gut trainiert)`,
      `Avg recovery 1 min after the set: −${Math.round(drops.reduce((a, b) => a + b, 0) / drops.length)}\u00A0bpm (above 12 normal, 20+ well trained)`)) : null,
    items.some(i => i.recovered === false) ? muted(tr('⚠ = Puls vor dem nächsten Satz noch nicht einmal halb gesunken – die Pause war evtl. zu kurz.',
      "⚠ = heart rate hadn't even dropped halfway before the next set – the rest may have been too short."), 'small') : null);
}

/** Karte „Puls“ (wie HeartRateCard in SummaryScreen.kt): Ø/max/min, Verlauf je Minute, Pulszonen mit Geburtsjahr */
function heartRateCard(t, kcalFromHr) {
  const hr = t.hr, curve = hr.curve.filter(v => v > 0), p = store.profile;
  let zones = null;
  const maxHr = maxHeartRate(store, t.start);
  if (maxHr && curve.length) {
    const minutes = heartZoneMinutes(hr, maxHr), names = heartZoneNames();
    zones = [h('b', null, tr('Pulszonen', 'Heart rate zones')),
      muted(tr(`< 60 · 60–70 · 70–80 · 80–90 · > 90 % der max. Herzfrequenz (~${maxHr}\u00A0bpm = 220 − Alter)`,
        `< 60 · 60–70 · 70–80 · 80–90 · > 90 % of max heart rate (~${maxHr}\u00A0bpm = 220 − age)`), 'small'),
      horizontalBars(names.map((n, i) => [n, minutes[i]]), v => `${v}\u00A0min`)];
  }
  return chartCard(tr('❤ Puls', '❤ Heart rate'),
    tr(`Ø ${hr.avg} · max ${hr.max} · min ${hr.min}\u00A0bpm`, `avg ${hr.avg} · max ${hr.max} · min ${hr.min}\u00A0bpm`),
    curve.length >= 2 ? lineChart(curve, 'bpm', null, { headline: `Ø ${hr.avg}\u00A0bpm`, dots: false }) : null,
    zones,
    !kcalFromHr && (!p.sex || !p.birthYear) ? muted(tr('Tipp: Mit Geschlecht und Geburtsjahr im Profil (Einstellungen) berechnet die App die kcal aus dem Puls.',
      'Tip: with sex and birth year in your profile (settings) the app calculates calories from heart rate.'), 'small') : null);
}

export function summaryScreen(t, onDone, onOpenWorkout = () => {}) {
  const stats = sessionStats(store, t);
  // Erfolge (achievements.js); direkt nach dem Training feiern: Konfetti bei großen Erfolgen + Ziele (wie SummaryScreen.kt)
  const celebrate = nav.celebrateId === t.id;
  const wins = achievements(t, stats);
  if (celebrate && wins.some(a => a.big)) setTimeout(() => celebrateOnce(t.id), 50);
  const sessionSets = stats.results.flatMap(r => r.sets);
  const tiles = [];
  // [Beschriftung, Wert, Erklärung beim Antippen – Roadmap 84]
  if (t.id >= 0) tiles.push([tr('Dauer', 'Duration'), fmtDuration(t.end - t.start), explain.duration()]);
  tiles.push([tr('Sätze', 'Sets'), String(stats.sets), explain.sets('session')]);
  if (stats.kcal != null) tiles.push([stats.kcalFromHr ? tr('❤ Verbrauch', '❤ Burned') : tr('🔥 Verbrauch', '🔥 Burned'), `~${fmtKcal(stats.kcal)}\u00A0kcal`,
    explain.kcal(stats.kcalFromHr, t.start, 'session')]);
  if (stats.volume > 0) tiles.push([tr('Volumen', 'Volume'), `${fmtVol(stats.volume)}`, explain.volume('session')]);
  if (stats.cardioMinutes > 0) tiles.push([tr('Cardio', 'Cardio'), `${stats.cardioMinutes}\u00A0min`, explain.cardio()]);
  // tatsächliche Ø-Pause zwischen Sätzen derselben Übung (Roadmap 34)
  if (stats.avgRest != null) tiles.push([tr('Ø Pause', 'Avg rest'), fmtDuration(stats.avgRest), explain.avgRest()]);

  const volumeItems = stats.results
    .filter(r => !isCardio(r.group) && !isTimed(r.name) && r.sets.length)
    .map(r => [exName(r.name), r.sets.filter(isWork).reduce((a, s) => a + s.weight * s.reps, 0)])
    .filter(i => i[1] > 0) // Körpergewichtsübungen (0 kg) hätten nur einen leeren Balken
    .sort((a, b) => b[1] - a[1]);

  return screen({
    title: tr('Trainingsübersicht', 'Workout summary'), back: true, onBack: onDone, key: 'summary-' + t.id,
    actions: [h('button', { class: 'btn text', onclick: onDone }, tr('Fertig', 'Done'))],
    content: h('div', { class: 'stack pad' },
      achievementsCard(wins, celebrate, t.id),
      h('div', { class: 'summary-head' }, percentRing(stats.completion, 76),
        h('div', { class: 'grow' }, muted(fmtDateTime(t.start), 'small'),
          h('h2', { class: 'headline' }, t.workoutName),
          h('b', null, t.id < 0 || t.workoutId === FREE_WORKOUT_ID ? tr('Freies Training – zählt als 100 %', 'Free workout – counts as 100 %')
            : stats.total === 0 ? tr('Ohne Ziel-Sätze – zählt als 100 %', 'No target sets – counts as 100 %')
              : tr(`${stats.done} von ${stats.total} Ziel-Sätzen erledigt`, `${stats.done} of ${stats.total} target sets done`)))),
      // freies Training → als Workout speichern (free.js)
      t.workoutId === FREE_WORKOUT_ID ? saveAsWorkoutButton(t, onOpenWorkout) : null,
      h('div', { class: ['stat-grid', 'summary-stats', tiles.length % 3 && 'pairs'] }, tiles.map(([l, v, e]) => explainable(statBox(l, v), e))),
      showHint('stats') ? muted(tr('Tippe auf eine Zahl für eine Erklärung.', 'Tap a number for an explanation.'), 'small') : null,
      stats.kcal == null ? muted(tr('Tipp: Trag unter „Körper“ dein Gewicht ein, dann schätzt die App den Kalorienverbrauch.',
        'Tip: enter your weight under "Body" and the app will estimate calories burned.'), 'small') : null,
      store.quotesOn ? quoteBubble(quoteFor(t, wins, stats)) : null, // Meerschweinchen-Spruch (quotes.js), abschaltbar (Roadmap 64)
      t.hr ? heartRateCard(t, stats.kcalFromHr) : null,
      (sh => (sh.length ? setHeartCard(sh) : null))(setHeartRates(store, t, stats.results)),
      sessionSets.length ? heatCard({
        title: tr('Trainierte Muskeln', 'Trained muscles'), score: regionScore(sessionSets), showSets: true,
        empty: tr('Für diese Übungen sind keine Muskeln hinterlegt.', 'No muscles known for these exercises.'),
      }) : null,
      volumeItems.length >= 2 ? chartCard(tr('Volumen pro Übung', 'Volume per exercise'), tr('Gewicht × Wiederholungen', 'Weight × reps'),
        horizontalBars(volumeItems, v => `${fmtVol(v)}`, true)) : null,
      h('button', { class: 'btn wide', onclick: onDone }, tr('Fertig', 'Done'))),
  });
}

export { keepScreenOn };

// ---------- Übung für heute austauschen (wie SwapSheet in TrainingScreen.kt) ----------

/** Original-Übung, falls `name` im laufenden Training eine Alternative ist */
const originalOf = name => Object.entries(nav.swaps ?? {}).find(([, v]) => v === name)?.[0] ?? null;

/** Tausch eintragen: zurück zum Original entfernt den Eintrag */
function swapTo(from, to) {
  const original = originalOf(from) ?? from;
  const swaps = { ...(nav.swaps ?? {}) };
  if (to === original) delete swaps[original]; else swaps[original] = to;
  update({ swaps });
}

/**
 * Blatt „Übung austauschen“ (wie SwapSheet in TrainingScreen.kt): Suche über alle Übungen, ohne Suche die 3 ähnlichsten
 * und alle Kategorien. Ausführungen klappen in der Liste auf. Übungen, die schon im Training sind, tragen ✓ (nicht wählbar).
 */
function swapSheet(w, start, name) {
  const original = originalOf(name);
  const base = original ?? name;
  const similar = () => similarExercises(store, base, [...w.exercises, ...(original ? [original] : [])], 30).filter(([n]) => n !== name && studioAllows(n)).slice(0, 3);
  const hasSets = store.setsBetween(name, start, Infinity).length > 0;
  const all = allExerciseNames();
  const inTraining = n => w.exercises.includes(n);
  const pick = to => { closeDialog(); swapTo(name, to); };
  const st = { query: '', group: null, base: null }; // Suche, aufgeklappte Kategorie, aufgeklappte Grundübung

  const line = (n, label = null, note = null) => {
    const g = store.groupOf(n), last = store.setsFor(n)[0], used = inTraining(n);
    const sub = [used ? tr('schon im Training', 'already in this workout') : note, last ? tr('zuletzt ', 'last ') + fmtSet(last, isCardio(g)) : null].filter(Boolean);
    return h('div', { class: ['cat-row', label && 'variant-row'], role: 'button', 'aria-disabled': used ? 'true' : null, onclick: () => { if (!used) pick(n); } },
      label ? null : h('span', { html: exerciseIconHtml(n, g, 72) }),
      h('div', { class: 'grow' }, h('span', null, nameWithStar(n, label ?? exName(n))), machineHint(n, st.query), sub.length ? h('small', { class: 'muted' }, sub.join(' · ')) : null),
      wikiButton(n),
      used ? h('span', { class: 'accent' }, icon('check')) : null);
  };
  const lines = (names, q = '') => groupVariants(favoritesFirst(sortByName(names, exName), isFav), q).map(item => {
    if (!item.base) return line(item.names[0]);
    const n = item.names.filter(inTraining).length;
    return [
      variantGroupRow(item, n ? tr(`✓ ${n} im Training`, `✓ ${n} in this workout`) : null, () => { st.base = st.base === item.base ? null : item.base; rerender(); }),
      st.base === item.base ? h('div', { class: 'swap-variants' }, favoritesFirst(sortByName(item.names, variantLabel), isFav).map(v => line(v, variantLabel(v)))) : null,
    ];
  });
  const results = () => {
    if (st.query.trim()) {
      const f = { ...emptyFilter(), query: st.query };
      const hits = all.filter(n => matches(f, n, store.groupOf(n)) && studioAllows(n));
      return hits.length ? lines(hits, st.query) : statusNotice(tr('Keine Übung gefunden.', 'No exercise found.'), 'search');
    }
    const sim = similar();
    return [
      sim.length ? [h('h3', null, tr('Ähnliche Übungen', 'Similar exercises')),
        sim.map(([n, pct]) => line(n, null, tr(`${pct}\u00A0% ähnlich`, `${pct}\u00A0% similar`)))] : null,
      h('h3', null, tr('Alle Übungen', 'All exercises')),
      h('div', { class: 'category-list' }, GROUP_KEYS.map(g => {
        const names = all.filter(n => store.groupOf(n) === g && studioAllows(n));
        if (!names.length) return null;
        return [
          categoryRow(g, groupLabel(g), muscleIconHtml(g, 44), groupColor(g), names.length, 0, () => { st.group = st.group === g ? null : g; rerender(); }),
          st.group === g ? lines(names) : null,
        ];
      })),
    ];
  };

  openDialog(() => h('div', { class: 'dialog-backdrop sheet-backdrop', onclick: e => { if (e.target === e.currentTarget) closeDialog(); } },
    h('div', { class: 'sheet tall', role: 'dialog' },
      h('div', { class: 'sheet-handle', onclick: closeDialog }),
      h('div', { class: 'sheet-body' },
        h('h2', null, tr('Übung austauschen', 'Swap exercise')),
        muted(tr('Gilt nur für dieses Training – dein Workout bleibt gleich.', 'Only for this session – your workout stays the same.'), 'small'),
        hasSets ? muted(tr(`Deine Sätze von heute bei „${exName(name)}“ bleiben gespeichert.`, `Today's sets for "${exName(name)}" stay saved.`), 'small') : null,
        original ? h('button', { class: 'btn outline', onclick: () => pick(original) }, tr(`Zurück zu „${exName(original)}“`, `Back to "${exName(original)}"`)) : null,
        textField({ id: 'swap-search', label: tr('Übung suchen …', 'Search exercises …'), value: st.query, oninput: v => { st.query = v; st.base = null; rerender(); } }),
        studioChip(),
        results()))));
}

/** Chip-Text im Training: „✓ Name“, „Name 2/4“, „Name 2“ (optional) bzw. nur „Name“ (wie trainingChipLabel). */
function chipLabel(name, count, goal, done) {
  if (done) return `✓ ${name}`;
  if (goal > 0) return `${name} ${count}/${goal}`;
  return count > 0 ? `${name} ${count}` : name;
}
