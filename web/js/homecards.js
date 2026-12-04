// Startseite aus Bausteinen (Roadmap 70, wie HomeCards.kt): jede Karte hat eine feste ID, die Reihenfolge steht in
// store.homeCards (JSON settings.homeCards, nur wenn vom Standard abweichend), ausgeblendete in store.homeHidden (Roadmap 41).
// Nur Daten – die Seite „Startseite anpassen“ steht in screens/settings.js (sonst zirkulärer Import mit store.js).
import { tr } from './core.js';

/** Karten in Standard-Reihenfolge: [ID, de, en, Emoji] – IDs wie HomeCardId.key in HomeCards.kt, nie ändern. „recovery“ gibt es nur auf Android. */
export const HOME_CARDS = [
  ['weekGoal', 'Wochenziel', 'Weekly goal', '🔥'],
  ['recovery', 'Erholung', 'Recovery', '❤'],
  ['quickStart', 'Schnellstart', 'Quick start', '▶'],
  ['nutrition', 'Ernährung', 'Nutrition', '🍽'],
  ['level', 'Level & Abzeichen', 'Level & badges', '⭐'],
  ['goals', 'Ziele & Meilensteine', 'Goals & milestones', '🎯'],
  ['review', 'Rückblick', 'Review', '📊'],
  ['muscles', 'Muskel-Heatmap', 'Muscle heatmap', '💪'],
  ['trend', 'Verlauf pro Woche', 'Weekly trend', '📈'],
  ['records', 'Rekorde', 'Records', '🏆'],
];
const IDS = HOME_CARDS.map(c => c[0]);

/** Titel bzw. Emoji einer Karte */
export const homeCardTitle = id => (c => (c ? tr(c[1], c[2]) : id))(HOME_CARDS.find(x => x[0] === id));
export const homeCardEmoji = id => HOME_CARDS.find(x => x[0] === id)?.[3] ?? '';

/**
 * Anzeige-Reihenfolge aus den gespeicherten IDs: bekannte in gespeicherter Reihenfolge, unbekannte ignoriert,
 * fehlende (neue Karten) hinten in Standard-Reihenfolge angehängt (wie orderedHomeCards).
 */
export function orderedHomeCards(saved) {
  const known = [...new Set((saved ?? []).filter(id => IDS.includes(id)))];
  return [...known, ...IDS.filter(id => !known.includes(id))];
}
