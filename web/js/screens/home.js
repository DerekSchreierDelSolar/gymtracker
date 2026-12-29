// Startseite mit 4 Tabs – entspricht HomeScreen.kt, DashboardTab.kt, CalendarTab.kt, BodyTab.kt („Fragen“ = Knopf in der Navigation,
// eigener Bildschirm; die frühere Übungsliste ist der Bildschirm „Freies Training“ = freeTrainingScreen).

import { nowMs } from '../core.js';
import { store } from '../store.js';
import { fmtKg, fmtVol, fmtWU, wUnit, toUnit, parseW, isLb, weightUnit, fmtSeconds, isTimed,
  tr, exName, sortByName, fmtSet, fmtW, fmtVolume, fmtKcal, fmtDate, fmtShortDate, fmtWeek, plural, isCardio, isEnglish, groupLabel,
  GROUP_KEYS, startOfWeek, addDays, dayKey, monthIndex, monthName, weekdayDate, parseNum, appLanguage, equipmentOf, isWork,
  validYear, validHeight, profileComplete,
} from '../core.js';
import { allSessions, goalSessions, sessionStats, recordEvents, weekStreakInfo, weeklyVolumes, weeklyKcal, planPick, dueToday, weekdayShort, workoutDuration, fmtWorkoutDuration, continueWith, skippedText, skippedDays } from '../stats.js';
import { pauseWeeks, pauseSince, pauseSwitch } from '../pause.js';
import { exerciseIconHtml } from '../pictograms.js';
import { statusNotice,
  h, icon, iconBtn, chip, dialog, textField, dateField, isoDay, timeOfIsoDay, statBox, chartCard, horizontalBars, historyBars, lineChart,
  percentRing, ring, muted, toast, groupHeader, undoToast, showHint, hintUsed,
} from '../ui.js';
import { nav, go, update, rerender, openDialog, closeDialog, onSwipe } from '../nav.js';
import { screen, fab, bottomNav } from '../layout.js';
import { exerciseTile, openExerciseTab } from './exercise.js';
import { explain, explainable } from '../explain.js';
import { muscleHeatCard, periodFilter, periodLabel } from '../bodymap.js';
import { reviewCard } from '../review.js';
import { isFav } from '../favorites.js';
import { debugEnabled } from './debug.js';
import { goalsCard } from '../goals.js';
import { anticipation } from '../morning.js';
import { levelCard } from '../levels.js';
import { cycleSettings, cycleLine } from '../cycle.js';
import { measuresCard, bodyIndexLine, previousDeltaText } from '../measures.js';
import { nutritionCard, homeNutritionCard } from '../nutrition.js';
import { balanceCard } from '../balance.js';
import { workoutList, newWorkoutDialog, sessionHistoryCard } from './workout.js';
import { orderedHomeCards } from '../homecards.js';
import { filterActions, filterBar, matches, noFilterResults } from '../filter.js';


const TABS = () => [
  ['home', tr('Start', 'Home'), tr('Übersicht', 'Overview')],
  ['list', tr('Workouts', 'Workouts'), tr('Workouts', 'Workouts')],
  ['calendar', tr('Kalender', 'Calendar'), tr('Kalender', 'Calendar')],
  ['body', tr('Körper', 'Body'), tr('Körper', 'Body')],
];

export function homeScreen(onStartWorkout) {
  const tab = Math.min(nav.tab, 3); // früher gab es mehr Tabs – alte gespeicherte Zustände abfangen
  const setTab = i => { if (i >= 0 && i < 4) update({ tab: i, menuOpen: false }); };
  const content = [dashboardTab, workoutList, calendarTab, bodyTab][tab](onStartWorkout);
  const wrap = h('div', { class: 'tab-page' }, content);
  onSwipe(wrap, () => setTab(tab + 1), () => setTab(tab - 1));

  return screen({
    title: TABS()[tab][2], large: true, key: 'tab-' + tab, // nur der Bereichsname (ohne App-Namen darunter)
    actions: [
      // Wiki immer direkt erreichbar, „Fragen“ unten in der Navigation (wie HomeScreen.kt)
      iconBtn('book', () => go({ wiki: true }), { label: tr('Wiki', 'Wiki') }),
      h('div', { class: 'menu-anchor' },
        iconBtn('more', () => update({ menuOpen: !nav.menuOpen }), { label: tr('Menü', 'Menu') }),
        nav.menuOpen ? menu() : null),
    ],
    content: wrap,
    fab: tab === 1 ? fab(tr('Workout', 'Workout'), 'add', newWorkoutDialog) : null,

    // „Fragen“ ist kein Tab, sondern öffnet den eigenen Bildschirm
    bottom: bottomNav(tab, setTab, () => go({ bot: true })),
  });
}

/**
 * „Freies Training“: fest oben in der Workout-Liste, nicht löschbar (kein echtes Workout); zeigt „Meine Übungen“ als Kacheln
 * (früher Tab „Übungen“). Sätze ohne Workout zählen als freies Training des Tages. Wie FreeTrainingScreen in HomeScreen.kt.
 */
export function freeTrainingScreen(onStart, addToTraining) {
  return screen({
    title: tr('Freies Training', 'Free workout'), back: true, key: 'free',
    actions: [
      // ＋ = Übungskatalog (eigene Liste erweitern)
      iconBtn('add', () => go({ catalog: true }), { label: tr('Übungskatalog', 'Exercise catalog') }),
      store.exercises.length ? filterActions('list') : null,
    ],
    top: store.exercises.length ? filterBar('list', exerciseGroups(), exerciseEquipment()) : null,
    content: exerciseGrid(addToTraining),
    // ▶ startet das freie Training (Dauer, Pausen-Timer, Übersicht) – Sätze ohne Start gehen weiterhin
    fab: fab(addToTraining ? tr('Fortsetzen', 'Resume') : tr('Training starten', 'Start workout'), 'play', onStart),
  });
}

// ---------- ⋮-Menü: Einstellungen (screens/settings.js), Export, Import ----------

function menu() {
  const close = () => update({ menuOpen: false });
  return [
    h('div', { class: 'menu-backdrop', onclick: close }),
    h('div', { class: 'menu' },
      h('button', { onclick: () => go({ settings: true }) }, icon('settings', 20), tr('Einstellungen', 'Settings')),
      debugEnabled() ? h('button', { onclick: () => go({ debug: true }) }, '🛠 Debug') : null, // nur mit ?debug, nicht übersetzt
      h('hr'),
      h('button', { onclick: () => { close(); exportData(); } }, icon('download', 20), tr('Daten exportieren', 'Export data')),
      h('button', { onclick: () => { close(); importData(); } }, icon('upload', 20), tr('Daten importieren', 'Import data')),
      h('small', { class: 'muted' }, store.lastExport === 0 ? tr('Noch nie exportiert', 'Never exported')
        : tr('Letzter Export: ', 'Last export: ') + fmtDate(store.lastExport))),
  ];
}

function backupFailure(message) {
  openDialog(() => dialog(tr('Fehler', 'Error'), statusNotice(message, 'info', true),
    [{ label: 'OK', onClick: closeDialog }], closeDialog));
}

/** Export: auf dem iPhone über „Teilen“ (→ „In Dateien sichern“), sonst als Download. */
export async function exportData() {
  const d = new Date(nowMs());
  const name = `gymtracker-backup-${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}.json`;
  const json = store.exportJson();
  const file = new File([json], name, { type: 'application/json' });
  try {
    if (navigator.canShare?.({ files: [file] })) {
      await navigator.share({ files: [file], title: 'GymTracker Backup' });
    } else {
      const url = URL.createObjectURL(file);
      const a = h('a', { href: url, download: name });
      document.body.append(a); a.click(); a.remove();
      setTimeout(() => URL.revokeObjectURL(url), 5000);
    }
    store.markExported();
    toast(tr('Backup gespeichert', 'Backup saved'));
  } catch (e) {
    if (e.name !== 'AbortError') backupFailure(tr('Export fehlgeschlagen: ', 'Export failed: ') + e.message);
  }
}

export function importData() {
  const input = h('input', { type: 'file', style: 'display:none' });
  input.addEventListener('change', async () => {
    const f = input.files?.[0];
    input.remove();
    if (!f) return;
    // Echte Sicherungen sind weit kleiner – eine riesige Datei würde den Browser nur einfrieren
    if (f.size > 20 * 1024 * 1024) { backupFailure(tr('Die Sicherung ist größer als 20 MB. Wähle eine kleinere Datei.', 'The backup exceeds 20 MB. Choose a smaller file.')); return; }
    let text;
    try { text = await f.text(); }
    catch { backupFailure(tr('Die Datei konnte nicht gelesen werden. Prüfe den Zugriff und versuche es erneut.', 'The file could not be read. Check access and try again.')); return; }
    const info = store.inspectBackup(text);
    if (!info) { backupFailure(tr('Das ist keine gültige GymTracker-Sicherung.', 'This is not a valid GymTracker backup.')); return; }
    openDialog(() => dialog(tr('Sicherung importieren?', 'Import backup?'), [
      h('p', null, tr('Die Sicherung enthält:', 'The backup contains:')),
      h('ul', null,
        h('li', null, plural(info.exercises, tr('Übung', 'exercise'), tr('Übungen', 'exercises'))),
        h('li', null, plural(info.sets, tr('Satz', 'set'), tr('Sätze', 'sets'))),
        h('li', null, plural(info.workouts, tr('Workout', 'workout'), tr('Workouts', 'workouts'))),
        h('li', null, plural(info.sessions, tr('Trainingseinheit', 'session'), tr('Trainingseinheiten', 'sessions')))),
      h('p', null, tr('Deine aktuellen Daten werden dadurch ersetzt. Eine Kopie davon wird vorher in der App abgelegt.',
        'Your current data will be replaced. A copy of it is kept in the app first.')),
    ], [
      { label: tr('Abbrechen', 'Cancel'), onClick: closeDialog },
      {
        label: tr('Importieren', 'Import'), onClick: () => {
          closeDialog();
          try { store.importJson(text); toast(tr('Sicherung importiert', 'Backup imported')); } catch (e) { backupFailure(tr('Import fehlgeschlagen: ', 'Import failed: ') + e.message); }
        },
      },
    ], closeDialog));
  });
  document.body.append(input);
  input.click();
}

// ---------- Tab 0: Übersicht ----------

const isIos = () => /iPhone|iPad|iPod/.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);
const isStandalone = () => window.matchMedia('(display-mode: standalone)').matches || navigator.standalone === true;

// Dieselben Regeln für Wochenleiste und Monatskalender (CalendarPlan in CalendarTab.kt).
function calendarPlan(today) {
  const planned = new Set(store.workouts.filter(w => w.exercises.length).flatMap(w => w.days ?? []));
  const monday = startOfWeek(), since = dayKey(monday);
  const paused = pauseWeeks(store).has(monday), skipped = skippedDays(store);
  return {
    hasDays: planned.size > 0,
    mark(key, weekday) {
      if (!planned.has(weekday) || skipped.has(key)) return null;
      return key >= today ? 'planned' : key >= since && !paused ? 'missed' : null;
    },
  };
}

function weekStrip(monday, sessions) {
  const today = dayKey(nowMs()), plan = calendarPlan(today);
  const trained = new Set(sessions.map(t => dayKey(t.start)));
  return h('div', { class: 'week-strip' }, Array.from({ length: 7 }, (_, i) => {
    const time = addDays(monday, i), key = dayKey(time), mark = plan.mark(key, i + 1);
    const done = trained.has(key);
    const status = done ? tr('Training', 'Workout') : mark === 'planned' ? tr('geplant', 'planned')
      : mark === 'missed' ? tr('verpasst', 'missed') : '';
    return h('button', {
      'aria-current': key === today ? 'date' : null,
      'aria-label': [weekdayDate(key), status].filter(Boolean).join(', '),
      onclick: () => update({ tab: 2, calMonth: monthIndex(time), calDay: key, menuOpen: false }),
    }, h('small', null, weekdayShort(i + 1)), h('b', null, String(key % 100)),
    h('span', null, done ? icon('check', 14) : mark ? h('i', { class: ['plan-dot', mark] }) : null));
  }));
}

function dashboardTab(onStartWorkout) {
  const sessions = allSessions(store);
  const monday = startOfWeek(), end = addDays(monday, 7);
  const inWeek = t => t.start >= monday && t.start < end;
  const weekSessions = sessions.filter(inWeek);
  const weekStats = weekSessions.map(t => sessionStats(store, t));
  // fürs Wochenziel zählen reine Dehn-Einheiten nicht (Roadmap 53)
  const goalWeek = goalSessions(store).filter(inWeek).length;
  const streakInfo = weekStreakInfo(store);
  const streak = streakInfo.weeks;
  // Joker in den letzten 2 Wochen eingesetzt → in der Karte erwähnen (wie DashboardTab.kt)
  const jokerRecent = streakInfo.lastJoker != null && streakInfo.lastJoker >= startOfWeek(addDays(startOfWeek(), -14));
  const goal = store.weeklyGoal;
  const pause = store.activePause; // Pause-Modus (pause.js)
  const lastSession = store.sessions.reduce((a, t) => (!a || t.start > a.start ? t : a), null);
  // Schnellstart: mit Trainingsplan „Heute dran“ bzw. das nächste geplante Workout, sonst „Weiter mit“
  // = das Workout NACH dem zuletzt trainierten (wie DashboardTab.kt)
  const pick = planPick(store);
  const next = pick?.workout ?? continueWith(store, lastSession?.workoutId); // heute übersprungene ausgelassen (Roadmap 63)
  // Überspringen nur für heute: „Heute dran“ oder „Weiter mit“ (nicht „Morgen dran“/„Als Nächstes“)
  const canSkip = next && (!pick || dueToday(store)?.id === next.id);
  const skippedLine = skippedText(store);

  const volumes = weeklyVolumes(store, 8);
  const kcalWeeks = (k => (k && k.some(v => v[1] > 0) ? k : null))(weeklyKcal(store, 8));
  const records = recordEvents(store).slice(0, 10);
  const weekKcal = weekStats.reduce((a, s) => a + (s.kcal ?? 0), 0);
  const backupDue = store.sets.length > 0 && nowMs() - store.lastExport > 14 * 24 * 3600 * 1000;

  // Hinweis zum Installieren (nur iPhone/iPad im Safari-Browser) – immer ganz oben, keine Karte
  const installHint = isIos() && !isStandalone() ? h('div', { class: 'card hint' }, h('span', { class: 'hint-emoji' }, '📲'),
      h('div', { class: 'grow' }, h('b', null, tr('Als App installieren', 'Install as app')),
        h('small', null, tr('In Safari unten auf „Teilen“ tippen, dann „Zum Home-Bildschirm“. Danach startet GymTracker wie eine normale App.',
          'In Safari tap "Share", then "Add to Home Screen". GymTracker then opens like a regular app.')))) : null;

  // Startseite aus Bausteinen (Roadmap 70, homecards.js): jede Karte unter ihrer ID (als Funktion, gebaut wird nur, was angezeigt wird),
  // Reihenfolge aus store.homeCards; Karten mit Bedingung liefern null. Erholung (recovery) gibt es nur auf Android.
  const cards = {
    weekGoal: () => h('div', { class: 'card week-card' },
     h('button', { class: 'week-main', onclick: () => { hintUsed('weekGoal'); weeklyGoalDialog(); } },
      ring(Math.min(1, goalWeek / goal), 66, {
        text: Math.round(Math.min(1, goalWeek / goal) * 100) + '%',
        color: goalWeek >= goal ? undefined : 'var(--primary)',
      }),
      h('div', { class: 'grow' },
        h('small', { class: 'muted' }, tr('Wochenziel', 'Weekly goal')),
        // Pause-Modus: statt „0 von 3“ beruhigen – die Serie ist sicher (wie DashboardTab.kt)
        ...(pause ? [
          h('h2', null, tr('⏸ Pause', '⏸ On a break')),
          h('span', null, streak > 0 ? '🔥 ' + (w => tr(`Deine Serie von ${w} ist sicher`, `Your streak of ${w} is safe`))(plural(streak, tr('Woche', 'week'), tr('Wochen', 'weeks')))
            : tr('Erhol dich gut!', 'Rest well!')),
          h('small', { class: 'muted' }, pauseSince(pause)),
          // kein <button> im <button> der Karte
          h('span', { class: 'btn text pause-end', role: 'button', tabindex: 0, onclick: e => { e.stopPropagation(); store.endPause(); } },
            tr('Weiter trainieren', 'Back to training')),
        ] : [
        // Ziel erreicht/übertroffen → „5 Trainings ✓“ statt „5 von 3“ (wie DashboardTab.kt)
        h('h2', null, goalWeek >= goal ? plural(goalWeek, tr('Training', 'workout'), tr('Trainings', 'workouts')) + ' ✓'
          : tr(`${goalWeek} von ${goal} Trainings`, `${goalWeek} of ${goal} workouts`)),
        h('span', null, streak > 0 ? '🔥 ' + (w => tr(`${w} in Folge`, `${w} in a row`))(plural(streak, tr('Woche', 'week'), tr('Wochen', 'weeks')))
          + (jokerRecent ? tr(' · 🃏 Joker hat sie gerettet', ' · 🃏 saved by a joker') : '')
          : tr('Starte deine Serie!', 'Start your streak!')),
        // Trainingsblock (cycle.js)
        (l => (l ? h('small', { class: 'accent' }, l) : null))(cycleLine()),
        // „tippen zum Ändern“ nur, bis das Ziel einmal geöffnet wurde (Hints)
        showHint('weekGoal') || goalWeek >= goal ? h('small', { class: 'muted' }, goalWeek >= goal
          ? tr(`Ziel ${goal}/Woche`, `Goal ${goal}/week`) + (showHint('weekGoal') ? tr(' · tippen zum Ändern', ' · tap to change') : '')
          : tr('Tippen, um das Ziel zu ändern', 'Tap to change goal')) : null]))),
     weekStrip(monday, weekSessions),
     h('div', { class: 'week-stats' },
       weekStat(tr('Sätze', 'Sets'), String(weekStats.reduce((a, s) => a + s.sets, 0)), explain.sets('week')),
       weekStat(tr('Volumen', 'Volume'), `${fmtVol(weekStats.reduce((a, s) => a + s.volume, 0))}`, explain.volume('week')),
       weekStat('kcal', weekKcal > 0 ? `~${fmtKcal(weekKcal)}` : '–', explain.kcal(null, nowMs(), 'week')))),

    quickStart: () => next ? h('div', { class: 'card primary-card', onclick: () => go({ workoutId: next.id }) },
      h('div', { class: 'grow' },
        h('div', { class: 'quick-header' },
          h('small', { class: 'workout-label' }, pick?.title ?? tr('Weiter mit', 'Continue with')),
          canSkip ? h('button', {
            class: 'btn text skip-btn',
            onclick: e => {
              e.stopPropagation();
              const w = next;
              store.skipToday(w.id);
              undoToast(tr(`„${w.name}“ übersprungen`, `Skipped "${w.name}"`), () => store.unskipToday(w.id));
            },
          }, tr('⏭ Überspringen', '⏭ Skip')) : null),
        h('h2', null, next.name),
        h('small', null, plural(next.exercises.length, tr('Übung', 'exercise'), tr('Übungen', 'exercises')) +
          ((d => (d ? ' · ' + fmtWorkoutDuration(d) : ''))(workoutDuration(store, next))) +
          (store.sessionsFor(next.id)[0] ? tr(' · zuletzt ', ' · last ') + fmtDate(store.sessionsFor(next.id)[0].start) : '')),
        // Vorfreude statt Pflicht: Vorschlag fürs Training (morning.js); „heute“ nur, wenn es heute dran ist
        (a => (a ? h('small', { class: 'anticipation' }, '💡 ' + a) : null))(anticipation(next, !pick || dueToday(store)?.id === next.id)),
        skippedLine ? h('small', {
          class: 'skipped-line', role: 'button', tabindex: 0,
          onclick: e => { e.stopPropagation(); store.unskipToday(); },
        }, skippedLine + tr(' · rückgängig', ' · undo')) : null),
      next.exercises.length ? h('button', {
        class: 'btn start-workout',
        onclick: e => { e.stopPropagation(); onStartWorkout(next.id); },
      }, icon('play', 20), tr('Training starten', 'Start workout')) : null)
      : h('div', { class: 'card pad-m' },
        h('h2', null, tr('Willkommen! 👋', 'Welcome! 👋')),
        h('p', null, tr("So geht's: 1. Workout aus einer Vorlage anlegen · 2. Training starten · 3. Sätze eintragen.", 'How it works: 1. Create a workout from a template · 2. Start training · 3. Log your sets.')),
        h('button', { class: 'btn', onclick: newWorkoutDialog }, tr('Vorlage wählen', 'Choose a template'))),

    // Ernährung heute (nutrition.js) – nur, wenn sie genutzt wird (wie HomeNutritionCard)
    nutrition: () => homeNutritionCard(),

    // Level (levels.js) mit Abzeichen-Zeile (wie DashboardTab.kt)
    level: () => levelCard(),

    // Langfristige Ziele mit den nächsten Meilensteinen (goals.js, wie GoalsCard in Goals.kt)
    goals: () => goalsCard(),

    // Rückblick: letzte Woche bzw. letzter Monat im Vergleich (review.js)
    review: () => (store.sets.length ? reviewCard() : null),

    // Heatmap, darunter aufklappbar „Sätze pro Muskelgruppe“ (bodymap.js)
    muscles: () => (store.sets.length ? muscleHeatCard(store.sets, nav.statPeriod, p => update({ statPeriod: p })) : null),

    // Verlauf: Volumen bzw. kcal pro Woche in einer Karte mit Umschalter (wie TrendCard)
    trend: () => (volumes.some(v => v[1] > 0) || kcalWeeks ? trendCard(volumes, kcalWeeks) : null),

    // Neueste Rekorde kompakt (wie RecordsCard)
    records: () => (records.length ? recordsCard(records) : null),
  };

  // Backup-Hinweis (nur Web, keine Karte): bleibt unter den Zielen, wie bisher
  const backupHint = backupDue ? h('div', { class: 'card hint' }, h('span', { class: 'hint-emoji' }, '💾'),
      h('div', { class: 'grow' }, h('b', null, tr('Backup machen', 'Make a backup')),
        h('small', null, tr('Deine Daten liegen nur auf diesem Gerät. Sichere sie regelmäßig über ⋮ → „Daten exportieren“.',
          'Your data only lives on this device. Back it up regularly via ⋮ → "Export data".'))),
      h('button', { class: 'btn text', onclick: exportData }, tr('Jetzt', 'Now'))) : null;

  // ausgeblendete Karten (Roadmap 41) fehlen; Backup-Hinweis bleibt an seinem Platz unter „goals“, auch wenn die Karte aus ist
  const shown = orderedHomeCards(store.homeCards).flatMap(id => [store.homeHidden.includes(id) ? null : cards[id]?.() ?? null, id === 'goals' ? backupHint : null])
    .filter(Boolean);
  const customize = () => go({ settings: true, settingsPage: 'home', settingsDirect: true });
  const anyCard = shown.some(el => el !== backupHint);
  return h('div', { class: 'stack pad' }, installHint, ...shown,
    // Alles ausgeblendet → Hinweis statt leerer Seite
    anyCard ? null : h('div', { class: 'card pad-m' },
      h('h2', null, tr('Alle Karten sind ausgeblendet', 'All cards are hidden')),
      h('p', null, tr('Unter „Startseite anpassen“ kannst du sie wieder einblenden.', 'You can show them again under "Customize home screen".')),
      h('button', { class: 'btn', onclick: customize }, tr('Startseite anpassen', 'Customize home screen'))),
    // Unten: Startseite anpassen (Roadmap 41)
    anyCard ? h('button', { class: 'btn text home-customize', onclick: customize }, icon('settings', 18), tr('Startseite anpassen', 'Customize home screen')) : null);
}

/** Kleine Kennzahl in der Wochenziel-Karte (wie WeekStat). */
// antippen = Erklärung (Roadmap 84) statt Wochenziel-Dialog
const weekStat = (label, value, e) => explainable(h('button', null, h('b', null, value), h('small', { class: 'muted' }, label)), e);

/** Karte „Verlauf pro Woche“ (wie TrendCard in DashboardTab.kt); Umschalter nur, wenn es kcal gibt. */
let showTrendKcal = false;
function trendCard(volumes, kcalWeeks) {
  const hasVolume = volumes.some(v => v[1] > 0);
  const kcal = (showTrendKcal && kcalWeeks) || !hasVolume;
  return chartCard(tr('Verlauf pro Woche', 'Weekly trend'),
    kcal ? tr('Letzte 8 Wochen · geschätzt', 'Last 8 weeks · estimated')
      : tr('Letzte 8 Wochen · Säule antippen für den Wert', 'Last 8 weeks · tap a bar for its value'),
    kcalWeeks && hasVolume ? h('div', { class: 'segments trend-switch' },
      chip(tr('Volumen', 'Volume'), !kcal, () => { showTrendKcal = false; rerender(); }),
      chip('🔥 kcal', kcal, () => { showTrendKcal = true; rerender(); })) : null,
    kcal ? historyBars(kcalWeeks.map(v => v[1]), kcalWeeks.map(v => fmtWeek(v[0])), tr('Diese Woche', 'This week'), v => `~${fmtKcal(v)}\u00A0kcal`)
      : historyBars(volumes.map(v => v[1]), volumes.map(v => fmtWeek(v[0])), tr('Diese Woche', 'This week'), v => fmtVol(v)));
}

/** Karte „Neueste Rekorde“: 3 Zeilen, „Mehr anzeigen“ klappt bis 10 auf (wie RecordsCard). */
let showAllRecords = false;
function recordsCard(records) {
  return h('div', { class: 'card records-card' },
    h('h3', null, tr('🏆 Neueste Rekorde', '🏆 Latest records')),
    (showAllRecords ? records : records.slice(0, 3)).map(r => {
      const g = store.groupOf(r.exercise);
      const gain = isCardio(g) ? r.gain + ' min' : isTimed(r.exercise) ? fmtSeconds(r.gain) : fmtKg(r.gain);
      return h('button', { class: 'record-row', onclick: () => openExerciseTab(r.exercise, 1) },
        h('span', { html: exerciseIconHtml(r.exercise, g, 48) }),
        h('div', { class: 'grow' }, h('b', null, exName(r.exercise)), h('small', { class: 'muted' }, fmtDate(r.set.time))),
        h('span', { class: 'record-value' }, h('b', null, fmtSet(r.set, isCardio(g))),
          h('small', null, '+' + gain)), icon('chevron', 18));
    }),
    records.length > 3 ? h('button', { class: 'btn text show-all', onclick: () => { showAllRecords = !showAllRecords; rerender(); } },
      showAllRecords ? tr('Weniger anzeigen', 'Show less') : tr(`Mehr anzeigen (${records.length})`, `Show more (${records.length})`)) : null);
}

function weeklyGoalDialog() {
  openDialog(() => {
    const goal = store.weeklyGoal;
    return dialog(tr('Wochenziel', 'Weekly goal'), [
      h('div', { class: 'stepper big goal-stepper' },
        h('button', { class: 'step', disabled: goal <= 1, onclick: () => store.changeWeeklyGoal(goal - 1) }, '−'),
        h('b', { class: 'step-value' }, tr(`${goal} × pro Woche`, `${goal} × per week`)),
        h('button', { class: 'step', disabled: goal >= 14, onclick: () => store.changeWeeklyGoal(goal + 1) }, '+')),
      muted(tr('🔥 Serie = Wochen in Folge mit mindestens einem Training. 🃏 Ein Joker pro Monat überbrückt eine Woche Pause (Urlaub, krank) – die Serie bleibt.',
        '🔥 Streak = weeks in a row with at least one workout. 🃏 One joker per month bridges a week off (holiday, sick) – the streak stays.'), 'small'),
      h('hr', { class: 'card-divider' }),
      pauseSwitch(store),
      muted(tr('⏸ Für längere Auszeiten: Die Serie bleibt stehen, Erinnerungen und „verpasst“ ruhen. Endet automatisch mit dem nächsten Training.',
        '⏸ For longer time off: your streak is frozen, reminders and "missed" marks pause. Ends automatically with your next workout.'), 'small')],
      [{ label: tr('Fertig', 'Done'), onClick: closeDialog }], closeDialog);
  });
}

// ---------- Tab 1: Übungen ----------

const exerciseGroups = () => [...new Set(store.exercises.map(e => store.groupOf(e)))].sort((a, b) => GROUP_KEYS.indexOf(a) - GROUP_KEYS.indexOf(b));
function exerciseEquipment() {
  const order = ['LANGHANTEL', 'KURZHANTEL', 'MASCHINE', 'KABEL', 'KETTLEBELL', 'BAND', 'KOERPER', 'CARDIO_GERAET'];
  return order.filter(e => store.exercises.some(n => equipmentOf(n) === e));
}

function exerciseGrid(onTile = null) {
  if (!store.exercises.length) {
    return h('div', { class: 'pad stack' },
      statusNotice(tr('Noch keine Übungen. Wähle welche aus dem Katalog aus.', 'No exercises yet. Pick some from the catalog.'), 'dumbbell'),
      h('div', null, h('button', { class: 'btn', onclick: () => go({ catalog: true }) }, tr('Übungskatalog öffnen', 'Open exercise catalog'))));
  }
  const visible = store.exercises.filter(n => matches(nav.listFilter, n, store.groupOf(n)));
  if (!visible.length) return noFilterResults('list');
  return h('div', { class: 'pad list-bottom' },
    // Hinweis auf die sonst unsichtbare Geste – nur bis zum ersten Gedrückthalten (Hints)
    showHint('list') ? muted(tr('Tippen = öffnen · gedrückt halten = weitere Aktionen', 'Tap = open · long-press = more actions'), 'small') : null,
    GROUP_KEYS.map(g => {
    const names = sortByName(visible.filter(n => store.groupOf(n) === g), exName); // alphabetisch
    if (!names.length) return null;
    return [groupHeader(g), h('div', { class: 'tile-grid' },
      names.map(n => exerciseTile(n, g, () => (onTile ? onTile(n) : go({ exercise: n })), { favorite: isFav(n), onLongPress: () => { hintUsed('list'); exerciseMenu(n); } })))];
  }));
}

/**
 * Menü einer Übungskachel (gedrückt halten): Öffnen, zu einem Workout hinzufügen (✓ = schon drin, antippen = an/aus),
 * aus „Meine Übungen“ entfernen (wie ExerciseMenuSheet in HomeScreen.kt).
 */
let menuPickWorkout = false;
function exerciseMenu(name) {
  menuPickWorkout = false;
  const g = store.groupOf(name);
  const action = (ic, label, onClick, cls = '') => h('button', { class: `menu-action ${cls}`, onclick: onClick }, icon(ic), h('span', null, label));
  openDialog(() => h('div', { class: 'dialog-backdrop sheet-backdrop', onclick: e => { if (e.target === e.currentTarget) closeDialog(); } },
    h('div', { class: 'sheet', role: 'dialog' },
      h('div', { class: 'sheet-handle', onclick: closeDialog }),
      h('div', { class: 'sheet-body' },
        h('div', { class: 'menu-head' }, h('span', { html: exerciseIconHtml(name, g, 64) }), h('b', null, exName(name))),
        !menuPickWorkout ? [
          action('chevron', tr('Öffnen', 'Open'), () => { closeDialog(); go({ exercise: name }); }),
          action('add', tr('Zu Workout hinzufügen', 'Add to workout'), () => { menuPickWorkout = true; rerender(); }),
          store.isFavorite(name)
            ? action('starFilled', tr('Aus Favoriten entfernen', 'Remove from favorites'), () => { closeDialog(); store.toggleFavorite(name); })
            : action('star', tr('Als Favorit markieren', 'Mark as favorite'), () => { closeDialog(); store.toggleFavorite(name); }),
          action('delete', tr('Aus der Liste entfernen', 'Remove from list'), () => { closeDialog(); removeExercise(name); }, 'danger'),
          muted(tr('Workouts und Verlauf bleiben erhalten.', 'Workouts and history are kept.'), 'small menu-note'),
        ] : !store.workouts.length
          ? statusNotice(tr('Noch keine Workouts – leg eins im Tab „Workouts“ an.', 'No workouts yet – create one in the "Workouts" tab.'), 'list')
          : [
            h('h3', null, tr('Zu welchem Workout?', 'Which workout?')),
            store.workouts.map(w => {
              const inside = w.exercises.includes(name);
              return h('button', {
                class: 'menu-action', onclick: () => {
                  store.toggleInWorkout(w.id, name);
                  // wie WorkoutExercisePage: Standard-Ziel 3 Sätze (Cardio 1×)
                  if (!inside) store.setTarget(w.id, name, isCardio(g) ? 1 : 3);
                },
              }, h('span', { class: 'grow' }, w.name), inside ? h('b', { class: 'primary-text' }, '✓ ' + tr('drin', 'added')) : icon('add'));
            }),
          ]))));
}

/** Aus „Meine Übungen“ entfernen, mit „Rückgängig“ (wie ExerciseGrid in HomeScreen.kt) */
function removeExercise(name) {
  const index = store.removeFromList(name);
  undoToast(tr(`„${exName(name)}“ entfernt – bleibt in Workouts und Verlauf`, `"${exName(name)}" removed – stays in workouts and history`),
    () => store.restoreToList(name, index));
}

// ---------- Tab 3: Kalender ----------

let calInfo = false; // Erklärung zur Legende aufgeklappt

function calendarTab() {
  const month = nav.calMonth;
  const year = Math.floor(month / 12), m = month % 12;
  const offset = (new Date(year, m, 1).getDay() + 6) % 7; // Montag = 0
  const daysInMonth = new Date(year, m + 1, 0).getDate();
  const todayKey = dayKey(nowMs());
  const sessions = allSessions(store).filter(t => monthIndex(t.start) === month).sort((a, b) => b.start - a.start);
  const wholeMonth = Math.floor(nav.calDay / 100) !== year * 100 + m + 1;
  const stats = new Map(sessions.map(t => [t.id, sessionStats(store, t)]));
  const byDay = new Map();
  for (const t of sessions) {
    const k = dayKey(t.start);
    if (!byDay.has(k)) byDay.set(k, []);
    byDay.get(k).push(t);
  }

  const plan = calendarPlan(todayKey);
  const cells = [];
  const rows = Math.ceil((offset + daysInMonth) / 7);
  for (let i = 0; i < rows * 7; i++) {
    const day = i - offset + 1;
    if (day < 1 || day > daysInMonth) { cells.push(h('span')); continue; }
    const key = year * 10000 + (m + 1) * 100 + day;
    const mark = plan.mark(key, i % 7 + 1);
    const list = byDay.get(key);
    const best = list ? Math.max(...list.map(t => stats.get(t.id).completion)) : null;
    cells.push(h('button', {
      class: ['day', key === nav.calDay && 'selected', key === todayKey && 'today', best != null && 'has'],
      onclick: () => update({ calDay: key === nav.calDay ? 0 : key }), 'aria-pressed': String(key === nav.calDay),
    }, best != null ? ring(best, 40, { stroke: 0.1 }) : null, h('span', null, String(day)),
    best == null && mark ? h('i', { class: ['plan-dot', mark] }) : null));
  }

  const avg = sessions.length ? sessions.reduce((a, t) => a + stats.get(t.id).completion, 0) / sessions.length : 0;
  const kcal = sessions.reduce((a, t) => a + (stats.get(t.id).kcal ?? 0), 0);
  const visible = wholeMonth ? sessions : (byDay.get(nav.calDay) ?? []).slice().reverse();
  return h('div', { class: 'stack pad' },
    h('div', { class: 'card calendar-panel' },
    h('div', { class: 'month-head' },
      h('button', { class: 'icon-btn', onclick: () => update({ calMonth: month - 1, calDay: 0 }) }, icon('chevronLeft')),
      h('h2', null, monthName(year, m)),
      h('button', { class: 'icon-btn', onclick: () => update({ calMonth: month + 1, calDay: 0 }) }, icon('chevron'))),
    h('div', { class: 'cal-grid weekdays' }, [1, 2, 3, 4, 5, 6, 7].map(d => h('small', null, weekdayShort(d)))),
    h('div', { class: 'cal-grid' }, cells)),
    h('button', { class: 'month-summary', onclick: () => update({ calDay: 0 }) },
      sessions.length ? [percentRing(avg, 52),
        h('div', { class: 'grow' },
          h('b', null, plural(sessions.length, tr('Trainingseinheit', 'workout'), tr('Trainingseinheiten', 'workouts')) +
            ' · ' + plural(byDay.size, tr('Tag', 'day'), tr('Tage', 'days'))),
          h('small', null, 'Ø ' + Math.round(avg * 100) + ' % ' + tr('Ziel-Sätze', 'Target sets') +
            (kcal > 0 ? ' · 🔥 ~' + fmtKcal(kcal) + ' kcal' : ''))), icon('list')]
        : tr('Keine Trainingseinheiten in diesem Monat', 'No workouts this month')),
    h('div', { class: 'legend' }, [[1, '100 %'], [0.5, '≥ 50 %'], [0.25, '< 50 %']].map(([p, l]) => [ring(p, 16), h('small', null, l)]),
      plan.hasDays ? [h('i', { class: 'plan-dot planned' }), h('small', null, tr('geplant', 'planned')), h('i', { class: 'plan-dot missed' }), h('small', null, tr('verpasst', 'missed'))] : null,
      iconBtn('info', () => { calInfo = !calInfo; rerender(); }, { label: tr('Erklärung', 'Explanation'), cls: 'info-btn' })),
    calInfo ? muted(tr('Prozent = erledigte Ziel-Sätze. Sätze ohne gestartetes Workout zählen als freies Training mit 100 %. Punkte = Trainingstage laut Plan (verpasst nur in der laufenden Woche).',
      'Percent = target sets done. Sets logged without starting a workout count as a free workout with 100 %. Dots = planned training days (missed only in the current week).'), 'small') : null,
    h('div', { class: 'row history-heading' },
      h('h3', { class: 'grow' }, wholeMonth ? tr('Letzte Trainingseinheiten', 'Recent sessions') : weekdayDate(nav.calDay)),
      wholeMonth ? null : h('button', { class: 'btn text small', onclick: () => update({ calDay: 0 }) }, tr('Monat', 'Month')),
      nav.calDay === todayKey ? null : h('button', { class: 'btn text small', onclick: () => update({ calDay: todayKey, calMonth: monthIndex(nowMs()) }) }, tr('Heute', 'Today'))),
    !wholeMonth && !visible.length ? statusNotice(tr('Kein Training an diesem Tag.', 'No workout on this day.'), 'calendar') : null,
    visible.map(t => sessionHistoryCard(t, stats.get(t.id))));
}

// ---------- Tab 4: Körper ----------

// Eingabe leer lassen (letzter Wert nur in der Beschriftung → kein versehentlicher Doppel-Eintrag); date = Nachtragen
const bodyInput = { value: '', date: '' };

function bodyTab() {
  const weights = store.weights;
  const last = weights[weights.length - 1];
  const first = weights[0];
  const shown = weights.slice(-30);

  const add = () => {
    const kg = parseW(bodyInput.value);
    // Plausibilitätsprüfung gegen Tippfehler (z. B. 824 statt 82,4)
    if (kg != null && kg >= 20 && kg <= 400) {
      // gewählter Tag 12:00 Ortszeit (Tag stimmt in jeder Zeitzone), sonst jetzt
      const t = bodyInput.date && bodyInput.date !== isoDay(nowMs()) ? timeOfIsoDay(bodyInput.date) : nowMs();
      store.addWeight(kg, t);
      bodyInput.value = ''; bodyInput.date = '';
      document.activeElement?.blur();
    }
    else toast(isLb() ? tr('Bitte ein Gewicht zwischen 45 und 880 lbs eingeben.', 'Please enter a weight between 45 and 880 lbs.') : tr('Bitte ein Gewicht zwischen 20 und 400 kg eingeben.', 'Please enter a weight between 20 and 400 kg.'));
  };

  const latest = store.measures.at(-1);
  const shortcut = (label, value, id) => h('button', { class: 'card body-shortcut',
    onclick: () => document.getElementById(id)?.scrollIntoView({ block: 'start' }) },
    h('div', { class: 'grow' }, h('small', { class: 'muted' }, label), h('b', null, value)), icon('chevron', 18));
  return h('div', { class: 'stack pad' },
    h('div', { class: 'body-shortcuts' },
      shortcut(tr('Aktuelles Gewicht', 'Current weight'), last ? fmtKg(last.kg) : '–', 'body-weight'),
      shortcut(tr('📏 Körpermaße', '📏 Body measurements'), latest ? fmtDate(latest.time) : '–', 'body-measures')),
    // Ernährung (nutrition.js) ganz oben – wird täglich mehrmals benutzt (wie BodyTab.kt)
    nutritionCard(),
    // Bilanz (gegessen vs. Verbrauch) + Gewichtstrend mit Prognose (balance.js, wie BalanceCard)
    balanceCard(),
    h('div', { class: 'card pad-m weight-panel', id: 'body-weight' },
      last ? h('small', { class: 'muted' }, fmtDate(last.time)) : null,
      h('small', { class: 'muted' }, tr('Aktuelles Gewicht', 'Current weight')),
      h('div', { class: 'display' }, last ? `${fmtKg(last.kg)}` : '–'),
      first && last && weights.length >= 2
        ? muted(`${last.kg - first.kg >= 0 ? '+' : '−'}${fmtKg(Math.abs(last.kg - first.kg))} ` + tr('seit ', 'since ') + fmtDate(first.time)) : null,
      // Δ zur vorherigen Messung (Roadmap 93) + BMI/FFMI (Roadmap 94)
      (p => (p ? h('div', null, muted(p)) : null))(previousDeltaText(weights.map(w => [w.time, w.kg]), v => fmtKg(v))),
      bodyIndexLine(),
    h('div', { class: 'row weight-entry' },
      textField({ id: 'body-kg', label: tr(`Gewicht in ${wUnit()}`, `Weight in ${wUnit()}`) + (last ? tr(' · zuletzt ', ' · last ') + fmtWU(last.kg) : ''), value: bodyInput.value, inputmode: 'decimal', oninput: v => { bodyInput.value = v; }, onenter: add }),
      h('button', { class: 'btn', onclick: add }, tr('Eintragen', 'Log'))),
    // Datum (leer = heute), im App-Format; Zukunft gesperrt
    h('label', { class: 'date-row' }, icon('calendar', 18), h('span', null, tr('Datum', 'Date')),
      dateField({ id: 'body-date', value: bodyInput.date || isoDay(nowMs()), max: isoDay(nowMs()), onchange: v => { bodyInput.date = v; } }))),
    // Wozu das Gewicht dient (kcal-Schätzung). Der Wochen-Verbrauch steht auf der Startseite, die MET-Erklärung hinter ⓘ (wie BodyTab.kt)
    h('div', { class: 'kcal-note' }, h('span', null, '🔥'),
      muted(last == null
        ? tr('Trag dein Gewicht ein, dann schätzt die App deinen Kalorienverbrauch.', 'Log your weight and the app will estimate calories burned.')
        : tr('Dein Gewicht fließt in die kcal-Schätzung ein.', 'Your weight is used for the calorie estimate.'), 'grow'),
      iconBtn('info', metDialog, { label: tr('Erklärung', 'Explanation'), cls: 'info-btn accent' })),
    // Gewichtsverlauf; Punkt antippen = Eintrag anpassen oder löschen (statt einer Liste) – wie BodyTab.kt
    weights.length ? chartCard(tr('Gewichtsverlauf', 'Weight trend'),
      `${fmtWU(Math.min(...shown.map(w => w.kg)))} – ${fmtKg(Math.max(...shown.map(w => w.kg)))}`,
      lineChart(shown.map(w => toUnit(w.kg)), wUnit(), i => { hintUsed('weight'); weightEditDialog(shown[i]); }),
      h('div', { class: 'axis' }, h('small', null, fmtShortDate(shown[0].time)), shown.length > 1 ? h('small', null, fmtShortDate(shown[shown.length - 1].time)) : null),
      showHint('weight') ? muted(tr('Punkt antippen zum Anpassen oder Löschen', 'Tap a point to edit or delete'), 'small') : null) : null,
    // Körpermaße + Körperfett (measures.js)
    h('div', { id: 'body-measures' }, measuresCard()));
}

/** Wie wird der Verbrauch geschätzt? (ⓘ im Körper-Tab) */
function metDialog() {
  openDialog(() => dialog(tr('Wie wird der Verbrauch geschätzt?', 'How are calories estimated?'),
    h('p', null, tr('Nach der MET-Methode: Körpergewicht × Dauer × Intensität der Übung. Cardio wird über die eingetragenen Minuten gerechnet, Krafttraining über die Trainingsdauer. Mit vollständigem Profil (Einstellungen: Geschlecht, Geburtsjahr, Größe) nimmt die App statt des Körpergewichts deinen Grundumsatz – das ist genauer. Es bleibt eine Schätzung.',
      'With the MET method: body weight × duration × exercise intensity. Cardio uses the logged minutes, strength training the workout duration. With a complete profile (settings: sex, birth year, height) the app uses your basal metabolic rate instead of body weight, which is more accurate. It is still an estimate.')),
    [{ label: 'OK', onClick: closeDialog }], closeDialog));
}


/** Gewichtseintrag aus dem Diagramm: Gewicht und Datum anpassen oder löschen (mit „Rückgängig“) – wie WeightEditDialog in BodyTab.kt */
function weightEditDialog(entry) {
  const st = { text: fmtWU(entry.kg), day: isoDay(entry.time) };
  const save = kg => { store.updateWeight(entry, kg, st.day === isoDay(entry.time) ? entry.time : timeOfIsoDay(st.day)); closeDialog(); };
  const valid = () => { const kg = parseW(st.text); return kg != null && kg >= 20 && kg <= 400 ? kg : null; };
  openDialog(() => dialog(tr('Eintrag bearbeiten', 'Edit entry'), [
    textField({
      id: 'weight-edit', label: tr(`Gewicht in ${wUnit()}`, `Weight in ${wUnit()}`), value: st.text, inputmode: 'decimal',
      error: valid() == null ? ' ' : null,
      oninput: v => { st.text = v; rerender(); },
      onenter: () => { const kg = valid(); if (kg != null) save(kg); },
    }),
    h('label', { class: 'date-row' }, icon('calendar', 18),
      dateField({ id: 'weight-edit-date', value: st.day, max: isoDay(nowMs()), onchange: v => { st.day = v; } })),
  ], [
    { label: tr('Löschen', 'Delete'), danger: true, onClick: () => {
      closeDialog();
      store.deleteWeight(entry);
      undoToast(tr('Eintrag gelöscht', 'Entry deleted'), () => store.restoreWeight(entry));
    } },
    { label: tr('Speichern', 'Save'), disabled: valid() == null, onClick: () => { const kg = valid(); if (kg != null) save(kg); } },
  ], closeDialog));
}


