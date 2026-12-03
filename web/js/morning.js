// Der Morgen danach (Roadmap Schritt 5) – entspricht Morning.kt.
// Vorfreude-Satz für die Schnellstart-Karte (die Karte „Der Morgen danach“ wurde entfernt).

import { store } from './store.js';
import { fmtKg, fmtWU, tr, exName, fmtSeconds, isTimed, isCardio, isTop, dayKey, startOfToday } from './core.js';
import { progressionSuggestion } from './stats.js';
import { repSchemeFor, loadFor } from './repscheme.js';
import { goalProgress } from './goals.js';

/** Vorfreude-Satz für ein Workout (Ziel-Übungen zuerst, Vorschlag aus progressionSuggestion); null = keine Übung mit Verlauf. */
export function anticipation(w, today = true) {
  const when = today ? tr('heute', 'today') : tr('nächstes\u00A0Mal', 'next\u00A0time');
  const goalEx = new Set(store.goals.filter(g => g.exercise && goalProgress(g).reachedAt == null).map(g => g.exercise));
  const dayStart = startOfToday();
  const order = w.exercises.map((e, i) => [e, i]).sort((a, b) => (goalEx.has(b[0]) - goalEx.has(a[0])) || a[1] - b[1]).map(x => x[0]);
  for (const ex of order) {
    if (isCardio(store.groupOf(ex))) continue;
    const s = progressionSuggestion(store, ex, dayStart, repSchemeFor(store, w, ex), loadFor(store, w, ex));
    if (!s) continue;
    const last = store.setsFor(ex).filter(x => x.time < dayStart && isTop(x));
    const day = dayKey(last[0].time);
    const lastDay = last.filter(x => dayKey(x.time) === day);
    const name = exName(ex);
    if (isTimed(ex)) {
      const best = Math.max(...lastDay.map(x => x.reps));
      return tr(`Letztes Mal ${fmtSeconds(best)} ${name} – schaffst du ${when} ${fmtSeconds(best + 10)}?`,
        `Last time ${fmtSeconds(best)} ${name} – can you do ${fmtSeconds(best + 10)} ${when}?`);
    }
    const top = Math.max(...lastDay.map(x => x.weight));
    const reps = Math.max(...lastDay.filter(x => x.weight === top).map(x => x.reps));
    if (s.weight != null && s.weight > top) {
      return tr(`Letztes Mal ${fmtKg(top)} ${name} – schaffst du ${when} ${fmtWU(s.weight)}?`, `Last time ${fmtKg(top)} ${name} – can you do ${fmtWU(s.weight)} ${when}?`);
    }
    if (top <= 0) return tr(`Letztes Mal ${reps} × ${name} – ${when} ${reps + 1}?`, `Last time ${reps} × ${name} – ${reps + 1} ${when}?`);
    return tr(`Letztes Mal ${fmtKg(top)} × ${reps} ${name} – ${when} ${reps + 1} Wdh.?`, `Last time ${fmtKg(top)} × ${reps} ${name} – ${reps + 1} reps ${when}?`);
  }
  return null;
}
