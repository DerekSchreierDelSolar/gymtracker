// Navigation über einfachen Zustand – wie GymApp() in MainActivity.kt.
// Reihenfolge in app.js → render(): Übersicht > Training > Übung > Workout-Auswahl > Workout > Katalog > Startseite.
//
// Zusätzlich hängt jede „Vorwärts“-Navigation einen Eintrag an die Browser-History,
// damit die Zurück-Geste / der Zurück-Button des Browsers wie BackHandler funktioniert.

import { nowMs } from './core.js';
import { monthIndex, dayKey } from './core.js';

export const emptyFilter = () => ({ groups: new Set(), equipment: new Set(), query: '' });

export const nav = {
  tab: 0,
  exercise: null,        // geöffnete Übung
  catalog: false,
  free: false,           // Bildschirm „Freies Training“ (eigene Übungen, früher Tab „Übungen“)
  wiki: false,           // Übungs-Wiki geöffnet
  bot: false,            // Bildschirm „Fragen“ geöffnet
  settings: false,       // Einstellungen geöffnet (screens/settings.js)
  debug: false,          // Debug-Menü (screens/debug.js, nur mit ?debug)
  settingsPage: null,    // Unterseite der Einstellungen: profile | rest | cycle | home
  settingsDirect: false, // Unterseite direkt geöffnet (z. B. „Startseite anpassen“ von der Startseite) → Zurück führt dorthin zurück
  wikiQueries: ['', '', '', ''],
  wikiEvidence: null,
  wikiTab: 0,            // Wiki-Reiter: 0 Übungen, 1 Muskeln, 2 Supplements, 3 Wissen
  statPeriod: 'WEEK',     // Zeitraum Heatmap/Muskelgruppen auf der Startseite
  reviewExpanded: false, goalsExpanded: false,
  reviewPeriod: 'WEEK',   // Rückblick auf der Startseite: WEEK oder MONTH
  reviewMonth: 1,         // Rückblick-Monat: 1 = letzter Monat, 2 = vorletzter …
  workoutId: null,
  pick: false,           // Übungsauswahl fürs Workout
  pickDetail: null,      // beim Bearbeiten geöffnete Übung (Info + Ziel-Sätze + Hinzufügen)
  editInTraining: null,  // Workout wird während des Trainings bearbeitet (Wert = vorher angezeigte Übung)
  pickGroup: null,       // beim Bearbeiten per Kategorie geöffnet (Zurück wählt den Filter-Chip wieder ab; Kategorie selbst = pickFilter.groups)
  catalogGroup: null,    // im Katalog per Kategorie geöffnet (Zurück wählt den Filter-Chip wieder ab; Kategorie selbst = catalogFilter.groups)
  trainingStart: null,   // laufendes Training (Startzeit)
  trainingWorkoutId: null, // Workout des laufenden Trainings (unabhängig von workoutId = angezeigtes Workout)
  trainingOpen: true,    // false = minimiert (Leiste „Training läuft“ statt Trainingsbildschirm)
  swaps: {},
  freeExercises: [],     // freies Training (free.js): bisher hinzugefügte Übungen             // nur für das laufende Training getauscht: Original → Alternative
  trainingIndex: 0,
  restEnd: null,         // Pausen-Timer: Endzeitpunkt (ms)
  restTotal: 0,
  summaryId: null,
  celebrateId: null,     // Übersicht direkt nach dem Training → feiern (celebration.js), wie GymApp.celebrateId
  calMonth: monthIndex(nowMs()),
  calDay: dayKey(nowMs()),
  listFilter: emptyFilter(),
  catalogFilter: emptyFilter(),
  pickFilter: emptyFilter(),
  // Aufgeklappte Suche/Filter je Bildschirm
  filterUi: { list: { search: false, filters: false }, catalog: { search: false, filters: false }, pick: { search: false, filters: false } },
  dialog: null,          // Funktion, die den offenen Dialog zeichnet (null = keiner)
  menuOpen: false,
  nutritionDay: null,    // Ernährung (nutrition.js): angezeigter Tag (dayKey, null = heute)
  foodSlot: null,        // Bildschirm „Hinzufügen“ offen: Mahlzeit (BREAKFAST …), null = zu
  mealEdit: null,        // Vorlage bearbeiten: id (0 = neu), null = zu
  ingredientPick: false, // im Vorlagen-Editor: Seite „Zutat wählen“ offen
};

// ----- Laufendes Training überlebt einen Neustart der App (iOS beendet Web-Apps im Hintergrund) -----
const TRAINING_KEY = 'gym_training';
try {
  const t = JSON.parse(localStorage.getItem(TRAINING_KEY) ?? 'null');
  if (t?.trainingStart) {
    t.trainingWorkoutId ??= t.workoutId; // ältere Version: Training hing am angezeigten Workout
    delete t.workoutId;
    Object.assign(nav, t);
  }
} catch { /* ignorieren */ }

function persistTraining() {
  if (nav.trainingStart == null) localStorage.removeItem(TRAINING_KEY);
  else {
    const { trainingWorkoutId, trainingOpen, trainingStart, trainingIndex, restEnd, restTotal, swaps, freeExercises } = nav;
    localStorage.setItem(TRAINING_KEY, JSON.stringify({ trainingWorkoutId, trainingOpen, trainingStart, trainingIndex, restEnd, restTotal, swaps, freeExercises }));
  }
}

let renderer = () => {};
export function setRenderer(fn) { renderer = fn; }
export function rerender() { renderer(); }

/** Zustand ändern und neu zeichnen (ohne History-Eintrag). */
export function update(patch) {
  Object.assign(nav, patch);
  persistTraining();
  renderer();
}

let depth = 0;
/** Zu einem tieferen Bildschirm wechseln (mit History-Eintrag für „Zurück“). */
export function go(patch) {
  history.pushState({ depth: ++depth }, '');
  update({ ...patch, menuOpen: false });
}

let backHandler = () => false;
/** app.js setzt hier die Logik, was „Zurück“ im aktuellen Zustand bedeutet. */
export function setBackHandler(fn) { backHandler = fn; }

/** Zurück-Button in der App. */
export function goBack() {
  if (depth > 0) history.back(); // löst popstate aus → backHandler
  else backHandler();
}

window.addEventListener('popstate', () => {
  depth = Math.max(0, depth - 1);
  // false = Zurück wurde abgefangen (z. B. Training läuft) → History-Eintrag wiederherstellen
  if (backHandler() === false) history.pushState({ depth: ++depth }, '');
});

// ----- Dialoge -----

/** Öffnet einen Dialog. `render` wird bei jedem Neuzeichnen aufgerufen und liefert den Inhalt. */
export function openDialog(render) { update({ dialog: render, menuOpen: false }); }
export function closeDialog() { update({ dialog: null }); }

// ----- Wischgesten -----

/** Waagerechtes Wischen erkennen (für Tabs und Trainings-Seiten). */
export function onSwipe(el, onLeft, onRight) {
  let x0 = null, y0 = 0;
  el.addEventListener('touchstart', e => {
    // Nicht in waagerecht scrollbaren Leisten (Chips) auslösen
    if (e.target.closest('.hscroll, input, textarea, .drag-active')) { x0 = null; return; }
    x0 = e.touches[0].clientX; y0 = e.touches[0].clientY;
  }, { passive: true });
  el.addEventListener('touchend', e => {
    if (x0 == null) return;
    const dx = e.changedTouches[0].clientX - x0, dy = e.changedTouches[0].clientY - y0;
    x0 = null;
    if (Math.abs(dx) > 70 && Math.abs(dx) > Math.abs(dy) * 1.5) (dx < 0 ? onLeft : onRight)?.();
  }, { passive: true });
}
