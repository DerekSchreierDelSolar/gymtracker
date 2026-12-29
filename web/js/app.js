// Einstieg: welcher Bildschirm oben liegt (wie GymApp in MainActivity.kt), Neuzeichnen, Design, Takt.

import { nowMs } from './core.js';
import { applyPalette } from './theme.js';
import { store } from './store.js';
import { tr, translationsReady, appLanguage } from './core.js';
import { tickers, dialog, h, toast } from './ui.js';
import { nav, update, setRenderer, setBackHandler, go, goBack, openDialog, closeDialog } from './nav.js';
import { homeScreen, freeTrainingScreen } from './screens/home.js';
import { exerciseDetailScreen } from './screens/exercise.js';
import { workoutScreen, workoutPickerScreen, workoutExercisePage, catalogScreen } from './screens/workout.js';
import { wikiScreen } from './wiki.js';
import { botScreen } from './bot.js';
import { settingsScreen } from './screens/settings.js';
import { debugScreen, debugClockBadge } from './screens/debug.js';
import { trainingScreen, summaryScreen, trainingBar, restWatch, keepScreenOn, unlockAudio } from './screens/training.js';
import { isDeload, deloadTarget } from './cycle.js';
import { FREE_WORKOUT_ID, freeWorkout, addFree, resetFreePage } from './free.js';
import { foodPickerScreen, mealEditorScreen, ingredientScreen, ingredientsClosed, resetFoodPicker, mealDraftCanLeave, ingredientGroupBack, foodGroupBack } from './nutrition.js';

const root = document.getElementById('app');

// ---------- Aktionen, die mehrere Bildschirme betreffen ----------

/** Workout des laufenden Trainings; freies Training (free.js) nur im Speicher */
const trainingWorkout = () => nav.trainingWorkoutId === FREE_WORKOUT_ID
  ? freeWorkout(Array.isArray(nav.freeExercises) ? nav.freeExercises : [])
  : store.workout(nav.trainingWorkoutId);

function startTraining(workoutId) {
  unlockAudio(); // im Tipp-Ereignis: erlaubt später den Pausen-Ton
  if (nav.trainingStart != null) {
    // Dasselbe Workout läuft schon (minimiert) → fortsetzen; ein anderes → erst beenden
    if (nav.trainingWorkoutId === workoutId) go({ trainingOpen: true });
    else openDialog(() => dialog(tr('Training läuft bereits', 'Workout in progress'),
      h('p', null, tr(`„${trainingWorkout()?.name ?? ''}“ läuft noch. Beende es, bevor du ein neues Training startest.`,
        `“${trainingWorkout()?.name ?? ''}” is still running. Finish it before starting a new workout.`)),
      [
        { label: tr('Abbrechen', 'Cancel'), onClick: closeDialog },
        { label: tr('Zum Training', 'Go to workout'), onClick: () => { closeDialog(); go({ trainingOpen: true }); } },
      ], closeDialog));
    return;
  }
  resetFreePage();
  go({ trainingWorkoutId: workoutId, trainingOpen: true, trainingStart: nowMs(), trainingIndex: 0, restEnd: null, swaps: {}, freeExercises: [] });
}

function finishTraining(endAt = null) {
  const w = trainingWorkout();
  // Getauschte Übungen speichern; Originale, die vor dem Tausch schon Sätze hatten, gehören trotzdem dazu
  const s = w ? sessionWorkout(w, nav.swaps) : null;
  if (s) s.exercises.push(...Object.keys(nav.swaps ?? {}).filter(o => !s.exercises.includes(o) && store.setsBetween(o, nav.trainingStart, Infinity).length));
  // freies Training: nur Übungen, die wirklich trainiert wurden
  if (s && w.id === FREE_WORKOUT_ID) s.exercises = s.exercises.filter(e => store.setsBetween(e, nav.trainingStart, Infinity).length);
  const t = s ? store.finishTraining(s, nav.trainingStart, endAt) : null;
  keepScreenOn(false);
  update({ trainingStart: null, trainingWorkoutId: null, trainingOpen: true, trainingIndex: 0, restEnd: null, swaps: {}, freeExercises: [], summaryId: t?.id ?? null, celebrateId: t?.id ?? null });
}

// ---------- Welcher Bildschirm? ----------

function currentScreen() {
  const workout = nav.workoutId != null ? store.workout(nav.workoutId) : null;
  // Negative ID = freies Training (aus den Sätzen des Tages gebaut)
  const summary = nav.summaryId == null ? null
    : nav.summaryId < 0 ? store.freeSession(-nav.summaryId) : store.session(nav.summaryId);

  // Laufendes Training: eigenes Workout (trainingWorkoutId), unabhängig vom angezeigten – kann minimiert sein
  const tw = nav.trainingWorkoutId != null ? trainingWorkout() : null;
  if (nav.trainingStart != null && !tw) update({ trainingStart: null, trainingWorkoutId: null, trainingOpen: true, restEnd: null }); // Workout wurde gelöscht
  const trainingVisible = nav.trainingStart != null && tw && nav.trainingOpen;

  if (summary) return summaryScreen(summary, goBack, id => update({ summaryId: null, celebrateId: null, free: false, workoutId: id }));
  // Während des Trainings das Workout bearbeiten (wie editInTraining in GymApp): Training läuft weiter
  if (trainingVisible && nav.editInTraining != null) {
    return nav.pickDetail != null ? workoutExercisePage(tw, nav.pickDetail) : workoutPickerScreen(tw);
  }
  if (trainingVisible) return trainingScreen(sessionWorkout(tw, nav.swaps), finishTraining);
  if (nav.exercise != null) return exerciseDetailScreen(nav.exercise);
  if (workout && nav.pick && nav.pickDetail != null) return workoutExercisePage(workout, nav.pickDetail);
  if (workout && nav.pick) return workoutPickerScreen(workout);
  if (workout) return workoutScreen(workout, () => startTraining(workout.id), nav.trainingStart != null && nav.trainingWorkoutId === workout.id);
  // Ernährung: Vorlage bearbeiten liegt über „Hinzufügen“ (wie GymApp)
  if (nav.mealEdit != null && nav.ingredientPick) return ingredientScreen();
  if (nav.mealEdit != null) return mealEditorScreen();
  if (nav.foodSlot != null && nav.ingredientPick) return ingredientScreen();
  if (nav.foodSlot != null) return foodPickerScreen();
  if (nav.catalog) return catalogScreen();
  if (nav.debug) return debugScreen();
  if (nav.settings) return settingsScreen();
  if (nav.bot) return botScreen(store);
  if (nav.wiki) return wikiScreen();
  if (nav.free) return freeTrainingScreen(() => startTraining(FREE_WORKOUT_ID),
    // läuft ein freies Training: Kachel = Übung ins Training + dorthin
    nav.trainingStart != null && nav.trainingWorkoutId === FREE_WORKOUT_ID ? n => addFree([n], { trainingOpen: true }) : null);
  return homeScreen(startTraining);
}

/**
 * Über eine Kategorie geöffnete Liste schließen: zurück zur Kategorie-Übersicht, also alle Filter leeren – auch
 * danach gewähltes Gerät und Suche (wie closeCategory in CatalogScreen.kt).
 * true = war offen (Zurück erledigt); wurde der Chip schon von Hand abgewählt, geht Zurück direkt weiter.
 */
function closeCategory(key) {
  const marker = key + 'Group', f = nav[key + 'Filter'];
  if (nav[marker] == null) return false;
  const open = f.groups.size > 0;
  if (open) { f.groups.clear(); f.equipment.clear(); f.query = ''; }
  update({ [marker]: null });
  return open;
}

/** „Zurück“ – gleiche Reihenfolge wie die BackHandler in GymApp. false = nicht zurückgehen. */
setBackHandler(() => {
  if (nav.dialog) { closeDialog(); return false; }
  if (nav.menuOpen) { update({ menuOpen: false }); return false; }
  if (nav.summaryId != null) { update({ summaryId: null, celebrateId: null }); return true; }
  const trainingVisible = nav.trainingStart != null && nav.trainingOpen;
  if (trainingVisible && nav.editInTraining != null) {
    if (nav.pickDetail != null) { update({ pickDetail: null }); return true; }
    if (closeCategory('pick')) return true;
    backToTraining();
    return true;
  }
  // Zurück im Training = minimieren (läuft weiter, Leiste „Training läuft“); beenden nur über „Beenden“
  if (trainingVisible) { keepScreenOn(false); update({ trainingOpen: false }); return true; }
  if (nav.exercise != null) { update({ exercise: null }); return true; }
  if (nav.pickDetail != null) { update({ pickDetail: null }); return true; }
  if (closeCategory('pick')) return true;
  if (nav.pick) { update({ pick: false, pickDetail: null, pickGroup: null }); return true; }
  if (nav.workoutId != null) { update({ workoutId: null }); return true; }
  // über eine Kategorie-Karte geöffnete Liste: Zurück = Übersicht (Seite bleibt offen, History-Eintrag wird wiederhergestellt)
  if (nav.ingredientPick && ingredientGroupBack()) return false;
  if (nav.ingredientPick) { update({ ingredientPick: false }); ingredientsClosed(); return true; }
  if (nav.mealEdit != null) { if (!mealDraftCanLeave()) return false; update({ mealEdit: null }); return true; }
  if (nav.foodSlot != null && foodGroupBack()) return false;
  if (nav.foodSlot != null) { resetFoodPicker(); update({ foodSlot: null }); return true; }
  if (closeCategory('catalog')) return true;
  if (nav.catalog) { update({ catalog: false }); return true; }
  if (nav.debug) { update({ debug: false }); return true; }
  if (nav.settingsPage) { update(nav.settingsDirect ? { settingsPage: null, settings: false, settingsDirect: false } : { settingsPage: null }); return true; }
  if (nav.settings) { update({ settings: false, settingsDirect: false }); return true; }
  if (nav.bot) { update({ bot: false }); return true; }
  if (nav.wiki) { update({ wiki: false, wikiQueries: ['', '', '', ''], wikiEvidence: null, wikiTab: 0 }); return true; }
  if (nav.free) { update({ free: false }); return true; }
  return true;
});

// ---------- Neuzeichnen ----------

const scrollPositions = new Map();
let rendering = false, again = false;
let shownDialog = null; // zuletzt gezeichneter Dialog (nav.dialog)

function render() {
  if (rendering) { again = true; return; } // Änderung während des Zeichnens → danach nochmal
  rendering = true;
  try {
    do {
      again = false;
      // Scroll-Position und Fokus merken, damit Neuzeichnen beim Tippen nicht stört
      const oldMain = root.querySelector('main.content');
      if (oldMain) {
        const key = oldMain.dataset.scroll;
        if (!nav.wiki && key?.startsWith('wiki-')) {
          nav.wikiQueries.forEach((_, i) => scrollPositions.delete('wiki-' + i));
        } else scrollPositions.set(key, oldMain.scrollTop);
      }
      const active = document.activeElement;
      const focusId = active?.id && root.contains(active) ? active.id : null;
      const sel = focusId && 'selectionStart' in active ? [active.selectionStart, active.selectionEnd] : null;

      tickers.length = 0;
      applyTheme();
      document.documentElement.lang = appLanguage;
      const view = currentScreen();
      addTrainingBar(view);
      // Derselbe Dialog wird nur neu gezeichnet: Einblend-Animation nicht wiederholen (flackert sonst bei jedem
      // Buchstaben) und seine Scroll-Position behalten
      const scroller = '.dialog-body, .sheet-body';
      const sameDialog = nav.dialog != null && nav.dialog === shownDialog;
      const dialogScroll = sameDialog ? root.querySelector(scroller)?.scrollTop ?? 0 : 0;
      const dialogView = nav.dialog ? nav.dialog() : '';
      if (sameDialog) dialogView.classList?.add('still');
      shownDialog = nav.dialog;
      root.replaceChildren(view, dialogView, debugClockBadge());
      if (dialogScroll) { const el = root.querySelector(scroller); if (el) el.scrollTop = dialogScroll; }

      const main = root.querySelector('main.content');
      if (main) main.scrollTop = scrollPositions.get(main.dataset.scroll) ?? 0;
      if (focusId) {
        const el = document.getElementById(focusId);
        if (el) {
          el.focus({ preventScroll: true });
          try { if (sel) el.setSelectionRange(sel[0], sel[1]); } catch { /* Typ ohne Auswahl */ }
        }
      }
      root.querySelectorAll('[data-autoscroll]').forEach(el => el.scrollIntoView({ block: 'nearest', inline: 'center' }));
    } while (again);
  } finally {
    rendering = false;
  }
}

setRenderer(render);
store.subscribe(render);

// ---------- Design ----------

const darkQuery = window.matchMedia('(prefers-color-scheme: dark)');
function applyTheme() {
  const root = document.documentElement;
  applyPalette(root, store.themeMode, store.accent, darkQuery.matches);
  document.querySelector('meta[name="theme-color"]')?.setAttribute('content', getComputedStyle(root).getPropertyValue('--bg').trim());
}
darkQuery.addEventListener('change', render);

// ---------- Takt: Uhren und Timer ~4× pro Sekunde ----------

// restWatch: Pause läuft auch weiter, wenn das Training minimiert ist
setInterval(() => { restWatch(); for (const fn of [...tickers]) fn(); }, 250);
// Beim Zurückkehren in die App (iOS pausiert Timer im Hintergrund) sofort aktualisieren
document.addEventListener('visibilitychange', () => { if (document.visibilityState === 'visible') render(); });

// ---------- Offline-Fähigkeit ----------

if ('serviceWorker' in navigator && location.protocol !== 'file:') {
  navigator.serviceWorker.register('./sw.js').catch(e => console.warn('Service Worker:', e));
}
// Browser bitten, die Daten nicht automatisch zu löschen
navigator.storage?.persist?.();

// Übersetzungstabelle der gespeicherten Sprache abwarten (sonst kurz Englisch); bei Sprachwechsel neu zeichnen
await translationsReady();
render();
window.addEventListener('gym-language-loaded', () => render());

/** Workout fürs laufende Training: getauschte Übungen ersetzt, Ziele übernommen (wie sessionWorkout in MainActivity.kt) */
function sessionWorkout(w, swaps = {}, deload = isDeload()) {
  if (!Object.keys(swaps).length && !deload) return w;
  return {
    ...w,
    // Alternative, die danach auch selbst ins Workout kam, nur einmal (sonst doppelt gezählte Sätze)
    exercises: [...new Set(w.exercises.map(e => swaps[e] ?? e))],
    // Deload-Woche (cycle.js): halbe Ziel-Sätze
    targets: Object.fromEntries(Object.entries(w.targets).map(([k, v]) => [swaps[k] ?? k, deload ? deloadTarget(v) : v])),
    links: (w.links ?? []).map(e => swaps[e] ?? e),
    // Pause pro Übung (Roadmap 28): die Alternative bekommt die Pause des Originals
    rests: Object.fromEntries(Object.entries(w.rests ?? {}).map(([k, v]) => [swaps[k] ?? k, v])),
    // Wdh.-Schema (Roadmap 29) ebenso
    reps: Object.fromEntries(Object.entries(w.reps ?? {}).map(([k, v]) => [swaps[k] ?? k, v])),
    load: Object.fromEntries(Object.entries(w.load ?? {}).map(([k, v]) => [swaps[k] ?? k, v])),
    // Standardgewicht gilt nur für die Übung selbst, nicht für die Alternative
    defaultWeights: Object.fromEntries(Object.entries(w.defaultWeights ?? {}).filter(([k]) => !(k in swaps))),
  };
}

/** Leiste „Training läuft“ bei minimiertem Training: Startseite über der Navigation, sonst ganz unten */
function addTrainingBar(view) {
  if (nav.trainingStart == null || nav.trainingOpen) return;
  const tw = trainingWorkout();
  if (!tw || !view.classList?.contains('screen')) return;
  const bar = trainingBar(tw);
  const bottomNav = view.querySelector(':scope > .bottom-nav');
  if (bottomNav) bottomNav.before(bar);
  else { bar.classList.add('safe'); view.append(bar); }
}

/** Bearbeiten beenden: wieder ins Training, auf die vorher angezeigte Übung (Index kann sich verschoben haben) */
function backToTraining() {
  const w = trainingWorkout();
  const i = w ? sessionWorkout(w, nav.swaps).exercises.indexOf(nav.editInTraining) : -1;
  update({ editInTraining: null, pickGroup: null, pickDetail: null, ...(i >= 0 ? { trainingIndex: i } : {}) });
}

// Browser bitten, die Daten nicht bei Speichermangel zu löschen (Safari räumt sonst den localStorage von
// Seiten auf, die 7 Tage nicht benutzt wurden – als Web-App auf dem Home-Bildschirm gilt das nicht)
navigator.storage?.persist?.().catch(() => {});

// Speichern fehlgeschlagen (localStorage voll) – deutlich melden, sonst wären Änderungen beim Schließen weg
let saveWarned = 0;
window.addEventListener('gym-save-failed', () => {
  if (nowMs() - saveWarned < 10000) return; // nicht bei jedem Tastendruck
  saveWarned = nowMs();
  toast(tr('Speichern fehlgeschlagen – Browser-Speicher voll. Bitte exportieren!', 'Saving failed – browser storage full. Please export!'));
});
