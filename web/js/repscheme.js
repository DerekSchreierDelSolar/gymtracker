// ---------- Satzschema / Wdh.-Ziel pro Übung (Roadmap 29, wie RepScheme.kt) ----------
// Je Übung im Workout optional: fest („5“), Bereich („8-12“) oder Pyramide („12,10,8“, Wdh. je Satz).
// Gespeichert als Text in w.reps (JSON "reps" nur wenn nicht leer). Pyramide legt die Zahl der Ziel-Sätze fest.
// Reine Logik ohne store-Import (store.js nutzt parseRepScheme beim Laden → kein Kreis-Import).
import { tr, isCardio, isTimed, isTop, dayKey, equipmentOf, oneRepMax } from './core.js';

export const MIN_SCHEME_REPS = 1, MAX_SCHEME_REPS = 50, MAX_PYRAMID_SETS = 10;

/** Liest „5“ / „8-12“ / „12,10,8“ → { kind: 'FIXED' | 'RANGE' | 'PYRAMID', values } oder null */
export function parseRepScheme(s) {
  const t = typeof s === 'string' ? s.trim() : '';
  if (!t) return null;
  const ok = n => Number.isInteger(n) && n >= MIN_SCHEME_REPS && n <= MAX_SCHEME_REPS;
  const nums = sep => t.split(sep).map(x => (/^\s*\d+\s*$/.test(x) ? Number(x) : NaN));
  if (t.includes(',')) {
    const l = nums(',');
    return l.length >= 2 && l.length <= MAX_PYRAMID_SETS && l.every(ok) ? { kind: 'PYRAMID', values: l } : null;
  }
  if (t.includes('-')) {
    const l = nums('-');
    return l.length === 2 && l.every(ok) && l[0] < l[1] ? { kind: 'RANGE', values: l } : null;
  }
  const n = /^\d+$/.test(t) ? Number(t) : NaN;
  return ok(n) ? { kind: 'FIXED', values: [n] } : null;
}

/** Text fürs JSON: „5“, „8-12“, „12,10,8“ */
export const encodeScheme = s => (s.kind === 'RANGE' ? s.values.join('-') : s.values.join(','));
/** Anzeige: „5“, „8–12“, „12/10/8“ */
export const schemeShort = s => s.values.join(s.kind === 'RANGE' ? '–' : '/');
/** Ab hier gibt es mehr Gewicht: fest = die Zahl, Bereich = Obergrenze */
export const schemeTop = s => (s.kind === 'RANGE' ? s.values[1] : s.values[0]);
/** Wdh.-Ziel des Satzes `i` (0 = erster Arbeitssatz); beim Bereich die Untergrenze */
export const schemeRepsFor = (s, i) => (s.kind === 'PYRAMID' ? s.values[Math.min(Math.max(i, 0), s.values.length - 1)] : s.values[0]);

/** Schema einer Übung im Workout (null = keins bzw. Cardio/Zeitübung) */
export function repSchemeFor(store, w, exercise) {
  if (isCardio(store.groupOf(exercise)) || isTimed(exercise)) return null;
  return parseRepScheme(w?.reps?.[exercise]);
}

/** Schema einer Übung in einem gespeicherten Training (Kopie beim Beenden, Roadmap 91; null = keins bzw. ältere Trainings) */
export function repSchemeIn(store, t, exercise) {
  if (isCardio(store.groupOf(exercise)) || isTimed(exercise)) return null;
  return parseRepScheme(t?.reps?.[exercise]);
}

/**
 * Erfüllung über Wiederholungen (Roadmap 91): angerechnete Ziel-Sätze einer Übung. Gezählt werden die ersten `target`
 * Arbeitssätze (nach Zeit); ohne Schema zählt jeder voll, mit Schema anteilig Wdh. ÷ Satz-Ziel (höchstens 1). Wie goalCredit in RepScheme.kt.
 */
export function goalCredit(work, target, scheme) {
  const counted = [...work].sort((a, b) => a.time - b.time).slice(0, Math.max(0, target));
  if (!scheme) return counted.length;
  return counted.reduce((a, s, i) => a + Math.min(1, Math.max(0, s.reps / schemeRepsFor(scheme, i))), 0);
}

/**
 * Geschätztes Wdh.-Ziel ohne Schema (wie der Kreis im Training): letzter Trainingstag vor `before`, am Top-Gewicht
 * mind. 2 Sätze mit 8+ Wdh. → 8, sonst beste Wdh. + 1. Null ohne Verlauf bzw. bei Cardio/Zeitübung (wie estimatedRepGoal).
 */
export function estimatedRepGoal(store, name, before) {
  if (isCardio(store.groupOf(name)) || isTimed(name)) return null;
  const prev = store.setsFor(name).filter(s => s.time < before && isTop(s));
  if (!prev.length) return null;
  const lastDay = dayKey(prev[0].time);
  const last = prev.filter(s => dayKey(s.time) === lastDay);
  const top = Math.max(...last.map(s => s.weight));
  const atTop = last.filter(s => s.weight === top);
  const heavier = top > 0 && atTop.length >= 2 && Math.min(...atTop.map(s => s.reps)) >= 8;
  return heavier ? 8 : Math.max(...atTop.map(s => s.reps)) + 1;
}

// ---------- Gewicht als % vom 1RM (Roadmap 76, wie RepScheme.kt) ----------
export const MIN_LOAD_PCT = 40, MAX_LOAD_PCT = 100, LOAD_STEP = 5, ORM_DAYS = 90;

/** „70“ / „65,70,75“ → Prozentwerte; Ungültiges = null */
export function parseLoad(s) {
  if (typeof s !== 'string' || !s.trim()) return null;
  const l = s.split(',').map(x => (/^\s*\d+\s*$/.test(x) ? Number(x) : NaN));
  return l.length <= MAX_PYRAMID_SETS && l.every(n => n >= MIN_LOAD_PCT && n <= MAX_LOAD_PCT) ? l : null;
}
export const encodeLoad = values => values.join(',');
/** Anzeige: „70 %“ bzw. „65/70/75 %“ */
export const loadShort = values => (new Set(values).size === 1 ? String(values[0]) : values.join('/')) + ' %';
/** Vorgabe beim Einschalten: 70 %, Pyramide ansteigend ab 65 % in 5er-Schritten */
export const defaultLoad = scheme => (scheme?.kind === 'PYRAMID' ? scheme.values.map((_, i) => Math.min(MAX_LOAD_PCT, 65 + LOAD_STEP * i)) : [70]);
/** Prozent-Vorgabe möglich: nicht bei Körpergewicht, Cardio, Zeitübungen */
export const supportsLoad = (store, ex) => !isCardio(store.groupOf(ex)) && !isTimed(ex) && equipmentOf(ex) !== 'KOERPER';
/** %-Vorgabe der Übung im Workout (null = keine) */
export const loadFor = (store, w, ex) => (supportsLoad(store, ex) ? parseLoad(w?.load?.[ex]) : null);
/** Prozent für den Satz `i` (0 = erster Arbeitssatz): Pyramide je Satz, sonst der erste Wert */
export const loadPct = (values, scheme, i) => (scheme?.kind === 'PYRAMID' ? values[Math.min(Math.max(i, 0), values.length - 1)] : values[0]);

/** Bestes geschätztes 1RM der Arbeitssätze der letzten 90 Tage vor `before`, sonst aller Zeiten; null ohne Gewicht */
export function recentOneRm(store, ex, before) {
  const tops = store.setsFor(ex).filter(s => s.time < before && isTop(s) && s.weight > 0 && s.reps > 0);
  const recent = tops.filter(s => s.time >= before - ORM_DAYS * 86400000);
  const list = recent.length ? recent : tops;
  return list.length ? Math.max(...list.map(s => oneRepMax(s.weight, s.reps))) : null;
}

/** Pyramide auf `n` Sätze bringen: kürzen bzw. mit 2 Wdh. weniger je Satz verlängern (mind. 1) */
export function pyramidOf(values, n) {
  if (n <= values.length) return values.slice(0, n);
  const out = [...values];
  for (let i = values.length; i < n; i++) out.push(Math.max(MIN_SCHEME_REPS, values[values.length - 1] - 2 * (i - values.length + 1)));
  return out;
}

/** Vorgabe beim Umschalten der Art */
export function defaultScheme(kind, sets) {
  if (kind === 'FIXED') return { kind, values: [10] };
  if (kind === 'RANGE') return { kind, values: [8, 12] };
  return { kind, values: pyramidOf([12], Math.min(MAX_PYRAMID_SETS, Math.max(2, sets))) };
}

/** Kurztext für die Ziel-Pille: „3 × 8–12“, „12/10/8“ */
export function schemeLabel(s, target) {
  if (s.kind === 'PYRAMID') return schemeShort(s);
  return target > 0 ? `${target} × ${schemeShort(s)}` : schemeShort(s) + ' ' + tr('Wdh.', 'reps');
}
