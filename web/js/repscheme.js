// ---------- Satzschema / Wdh.-Ziel pro Übung (Roadmap 29, wie RepScheme.kt) ----------
// Je Übung im Workout optional: fest („5“), Bereich („8-12“) oder Pyramide („12,10,8“, Wdh. je Satz).
// Gespeichert als Text in w.reps (JSON "reps" nur wenn nicht leer). Pyramide legt die Zahl der Ziel-Sätze fest.
// Reine Logik ohne store-Import (store.js nutzt parseRepScheme beim Laden → kein Kreis-Import).
import { tr, isCardio, isTimed, isTop, dayKey } from './core.js';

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
