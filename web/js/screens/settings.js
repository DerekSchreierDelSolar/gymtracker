// Einstellungen als eigener Bildschirm (früher ein Dialog) – entspricht SettingsScreen.kt.
// Übersicht ohne langes Scrollen: Darstellung je in einer Zeile, Größeres als Zeile mit Zusammenfassung → Unterseite
// (nav.settingsPage: 'profile' | 'rest' | 'cycle' | 'home' | 'studio'). Erinnerung, Health Connect und automatisches Backup gibt es nur in Android.

import { store } from '../store.js';
import { tr, plural, fmtDate, fmtDuration, appLanguage, LANGUAGES, weightUnit, validYear, validHeight, profileComplete } from '../core.js';
import { h, icon, chip, dialog, muted, undoToast, restSoundOn, setRestSound } from '../ui.js';
import { nav, go, openDialog, closeDialog, rerender } from '../nav.js';
import { screen } from '../layout.js';
import { cycleSettings, cycleWeek } from '../cycle.js';
import { pauseSummary, switchMark, togglePause } from '../pause.js';
import { exportData, importData } from './home.js';
import { orderedHomeCards, homeCardTitle, homeCardEmoji, HOME_CARDS } from '../homecards.js';
import { recordEvents } from '../stats.js';
import { BRANDS, studioBrands } from '../machines.js';

const PAGES = {
  profile: () => tr('Profil für Kalorien', 'Profile for calories'),
  rest: () => tr('Pausen-Timer', 'Rest timer'),
  cycle: () => tr('Trainingsblock mit Deload', 'Training block with deload'),
  home: () => tr('Startseite anpassen', 'Customize home screen'),
  studio: () => tr('Mein Studio', 'My gym'),
};

export function settingsScreen() {
  const page = PAGES[nav.settingsPage] ? nav.settingsPage : null;
  return screen({
    title: page ? PAGES[page]() : tr('Einstellungen', 'Settings'),
    back: true, key: 'settings-' + (page ?? 'main'),
    content: h('div', { class: 'stack pad settings' },
      page === 'profile' ? profileSettings() : page === 'rest' ? restSettings() : page === 'cycle' ? cycleSettings() : page === 'home' ? homeSettings() : page === 'studio' ? studioSettings() : overview()),
  });
}

function openPage(p) {
  if (p === 'profile') {
    // Eingabetext des Profils frisch aus dem Store
    profileDraft.year = store.profile.birthYear ? String(store.profile.birthYear) : '';
    profileDraft.height = store.profile.height ? String(store.profile.height) : '';
  }
  go({ settingsPage: p }); // mit History-Eintrag → Zurück-Geste führt zur Übersicht
}

function overview() {
  const off = tr('Aus', 'Off');
  const p = store.profile, c = store.cycle;
  const profileSummary = [
    p.sex ? (p.sex === 'm' ? tr('Männlich', 'Male') : tr('Weiblich', 'Female')) : null,
    p.birthYear ? String(p.birthYear) : null,
    p.height ? `${p.height} cm` : null,
  ].filter(Boolean).join(' · ') || tr('Nicht ausgefüllt – für genauere kcal', 'Not set – for more accurate calories');
  const total = c ? c.weeks + 1 : 0;
  const cycleSummary = !c ? off : (w => (w ? tr(`An · Woche ${w} von ${total}`, `On · week ${w} of ${total}`) : tr('An', 'On')))(cycleWeek(c));

  return [
    group(tr('Darstellung', 'Appearance'),
      choiceRow(tr('Design', 'Theme'), [['system', tr('System', 'System')], ['light', tr('Hell', 'Light')], ['dark', tr('Dunkel', 'Dark')]],
        store.themeMode, m => store.setTheme(m)),
      languageRow(),
      // nur Anzeige/Eingabe – gespeichert wird immer kg
      choiceRow(tr('Einheit', 'Unit'), [['kg', 'kg'], ['lb', 'lbs']], weightUnit, u => store.setUnit(u)),
      // Sprechblase im Summary (quotes.js, Roadmap 64)
      (r => (r.append(switchMark(store.quotesOn)), r))(navRow('🐹', tr('Meerschweinchen-Sprüche', 'Guinea pig quotes'),
        store.quotesOn ? tr('An – Spruch nach dem Training', 'On – a quote after each workout') : off, () => store.setQuotes(!store.quotesOn), false)),
      // Karten der Startseite anordnen/ausblenden (Roadmap 41)
      navRow('🏠', PAGES.home(), homeCardsSummary(), () => openPage('home'))),
    group(tr('Training', 'Training'),
      navRow('👤', PAGES.profile(), profileSummary, () => openPage('profile')),
      navRow('🏢', PAGES.studio(), studioBrands().join(' · ') || tr('Marken der Geräte wählen', 'Choose machine brands'), () => openPage('studio')),
      navRow('⏱️', PAGES.rest(), (store.restSeconds > 0 ? tr('Standard: ', 'Default: ') + fmtRest(store.restSeconds) : off) + (restSoundOn() ? ' · 🔔' : ' · 🔕'), () => openPage('rest')),
      navRow('📆', PAGES.cycle(), cycleSummary, () => openPage('cycle')),
      // Nach erreichtem Satzziel automatisch weiter (Roadmap 33, training.js)
      (r => (r.append(switchMark(store.autoNextOn)), r))(navRow('⏭', tr('Automatisch zur nächsten Übung', 'Auto-advance to next exercise'),
        store.autoNextOn ? tr('An – wenn das Satzziel erreicht ist', 'On – when the set target is reached') : off, () => store.setAutoNext(!store.autoNextOn), false)),
      // Pause-Modus (pause.js): Zeile mit Schalter statt Unterseite
      (r => (r.append(switchMark(store.isPaused)), r))(navRow('⏸', tr('Pause-Modus', 'Break mode'), pauseSummary(store), () => togglePause(store), false))),
    group(tr('Daten', 'Data'),
      navRow('📤', tr('Daten exportieren', 'Export data'),
        store.lastExport === 0 ? tr('Noch nie exportiert', 'Never exported') : tr('Letzter Export: ', 'Last export: ') + fmtDate(store.lastExport),
        exportData, false),
      navRow('📥', tr('Daten importieren', 'Import data'), tr('Ersetzt die aktuellen Daten', 'Replaces the current data'), importData, false)),
    // Fortschritt zurücksetzen: Nachfrage, danach „Rückgängig“
    group(null, navRow('🗑', tr('Fortschritt zurücksetzen', 'Reset progress'), tr('Übungen und Workouts bleiben erhalten', 'Exercises and workouts are kept'),
      resetDialog, false, 'danger')),
  ];
}

/** Karte mit kleiner Überschrift darüber (wie SettingsGroup). */
const group = (title, ...rows) => h('section', { class: 'settings-group' },
  title ? h('h3', { class: 'settings-title' }, title) : null,
  h('div', { class: 'card settings-card' }, rows));

/** Beschriftung links, gleich breite Auswahl-Knöpfe rechts (wie ChoiceRow). */
const choiceRow = (label, options, selected, onSelect) => h('div', { class: 'choice-row' },
  h('span', null, label),
  h('div', { class: 'segments' }, options.map(([k, l]) => chip(l, selected === k, () => onSelect(k)))));

/** Sprache: Auswahlfeld (6 Sprachen passen nicht als Chips in eine Zeile; wie LanguageRow in SettingsScreen.kt) */
const languageRow = () => h('div', { class: 'choice-row' },
  h('span', null, tr('Sprache', 'Language')),
  h('select', { id: 'language-select', class: 'chip selected language-select', onchange: e => store.setLanguage(e.target.value) },
    LANGUAGES.map(([k, l]) => h('option', { value: k, selected: k === appLanguage }, l))));

/** Symbol, Titel, Zusammenfassung, › (wie NavRow). */
const navRow = (emoji, title, summary, onClick, chevron = true, cls = '') => h('button', { class: ['nav-row', cls], onclick: onClick },
  h('span', { class: 'nav-row-emoji' }, emoji),
  h('span', { class: 'grow' }, h('span', { class: 'nav-row-title' }, title), h('small', { class: 'muted' }, summary)),
  chevron ? h('span', { class: 'muted' }, icon('chevron')) : null);

// ---------- Unterseite „Mein Studio“ (wie StudioSettings in Machines.kt) ----------

function studioSettings() {
  const row = (label, on, toggle) => h('button', { class: 'nav-row', onclick: toggle }, h('span', { class: 'grow' }, h('span', { class: 'nav-row-title' }, label)), switchMark(on));
  return [
    muted(tr('Welche Marken stehen in deinem Studio? Unter jeder Maschinen-Übung steht dann, wie das Gerät dort heißt.',
      'Which brands does your gym have? Each machine exercise then shows what the machine is called there.')),
    group(null, BRANDS.map(b => row(b, store.studioBrands.includes(b), () => store.toggleStudioBrand(b)))),
    studioBrands().length ? group(null, row('🏢 ' + tr('Nur Geräte aus meinem Studio', 'Only machines from my gym'), store.studioOnly, () => store.setStudioOnly(!store.studioOnly))) : null,
    muted(tr('Der Filter blendet beim Auswählen Maschinen-Übungen aus, für die bei deinen Marken kein Gerät hinterlegt ist. Freihanteln, Kabelzug, Multipresse, Körpergewicht und eigene Übungen bleiben sichtbar. Welche Geräte dein Studio wirklich hat, weiß die App nicht. Du schaltest den Filter auch direkt über der Übungsliste um.',
      "When picking exercises, the filter hides machine exercises with no known machine from your brands. Free weights, cables, Smith machine, bodyweight and custom exercises stay visible. The app doesn't know which machines your gym really has. You can also toggle the filter right above the exercise list."), 'small'),
  ];
}

// ---------- Unterseite Profil (wie ProfileSettings in HomeScreen.kt) ----------

// Eingabetext (auch halb getippt) – gespeichert wird nur Gültiges
const profileDraft = { year: '', height: '' };

function profileSettings() {
  const p = store.profile;
  const numInput = (id, key, max, valid, label, field) => h('label', { class: 'field' + (profileDraft[key] && !valid(Number(profileDraft[key])) ? ' error' : '') },
    h('input', {
      id, type: 'text', inputmode: 'numeric', value: profileDraft[key], autocomplete: 'off', placeholder: ' ',
      oninput: e => {
        profileDraft[key] = e.target.value.replace(/\D/g, '').slice(0, max);
        const n = Number(profileDraft[key]);
        store.updateProfile({ [field]: valid(n) ? n : null });
      },
    }),
    h('span', null, label));
  return [
    muted(tr('Mit Geschlecht, Geburtsjahr und Größe (plus Körpergewicht) wird der Verbrauch über deinen Grundumsatz genauer geschätzt.',
      'With sex, birth year and height (plus body weight) calories are estimated more precisely from your resting metabolic rate.'), 'small'),
    h('div', { class: 'chips' }, [['m', tr('Männlich', 'Male')], ['f', tr('Weiblich', 'Female')]].map(([k, l]) =>
      chip(l, p.sex === k, () => store.updateProfile({ sex: p.sex === k ? null : k })))), // erneut tippen = abwählen
    h('div', { class: 'row' },
      numInput('profile-year', 'year', 4, validYear, tr('Geburtsjahr', 'Birth year'), 'birthYear'),
      numInput('profile-height', 'height', 3, validHeight, tr('Größe (cm)', 'Height (cm)'), 'height')),
    profileComplete(p) && !store.weights.length ? muted(tr('Trag im Tab „Körper“ noch dein Gewicht ein.', 'Also log your weight in the "Body" tab.'), 'small accent') : null,
  ];
}

function resetDialog() {
  openDialog(() => dialog(tr('Fortschritt zurücksetzen?', 'Reset progress?'),
    h('p', null, ((sets, units, weights) => tr(
      `${sets}, ${units} und ${weights} werden gelöscht. Tipp: vorher „Daten exportieren“.`,
      `${sets}, ${units} and ${weights} will be deleted. Tip: "Export data" first.`))(
      plural(store.sets.length, tr('Satz', 'set'), tr('Sätze', 'sets')),
      plural(store.sessions.length, tr('Trainingseinheit', 'workout'), tr('Trainingseinheiten', 'workouts')),
      plural(store.weights.length, tr('Gewichtseintrag', 'weight entry'), tr('Gewichtseinträge', 'weight entries')))),
    [
      { label: tr('Abbrechen', 'Cancel'), onClick: closeDialog },
      {
        label: tr('Zurücksetzen', 'Reset'), danger: true, onClick: () => {
          const snap = store.resetProgress();
          closeDialog();
          undoToast(tr('Fortschritt zurückgesetzt', 'Progress reset'), () => store.restoreProgress(snap));
        },
      },
    ], closeDialog));
}

// ---------- Unterseite Pausen-Timer (wie RestSettings in SettingsScreen.kt) ----------

/** Vorschläge für die Pausenlänge in Sekunden (0 = aus). */
const REST_PRESETS = [0, 30, 45, 60, 90, 120, 150, 180, 240, 300];
const fmtRest = sec => (sec > 0 ? fmtDuration(sec * 1000) : tr('Aus', 'Off'));

function restSettings() {
  const sec = store.restSeconds;
  return [
    muted(tr('So lange läuft nach jedem Satz der Pausen-Countdown. Im Training lässt er sich über den Pausen-Kreis weiterhin ändern.',
      'The rest countdown runs this long after every set. During training you can still change it via the rest circle.'), 'small'),
    // −/+ in 15-s-Schritten (15 s bis 10 min); unter 15 s = aus
    h('div', { class: 'stepper' },
      h('button', { class: 'step', disabled: sec <= 0, onclick: () => store.setRest(sec <= 15 ? 0 : sec - 15) }, '−'),
      h('span', { class: 'step-value wide' }, fmtRest(sec)),
      h('button', { class: 'step', disabled: sec >= 600, onclick: () => store.setRest(sec + 15) }, '+')),
    h('div', { class: 'chips' }, REST_PRESETS.map(p => chip(fmtRest(p), sec === p, () => store.setRest(p)))),
    // Ton am Ende der Pause (Roadmap 82; Android: Ton/Vibration/Lautlos + Tonauswahl in RestAlert.kt)
    (r => (r.append(switchMark(restSoundOn())), r))(navRow('🔔', tr('Ton am Ende der Pause', 'Sound when the rest ends'),
      restSoundOn() ? tr('An – auch die Töne bei 3-2-1', 'On – also the beeps at 3-2-1') : tr('Aus – nur Vibration, wo möglich', 'Off – vibration only, where possible'),
      () => { setRestSound(!restSoundOn()); rerender(); }, false)),
  ];
}

// ---------- Unterseite „Startseite anpassen“ (Roadmap 41, wie HomeCardSettings in HomeCards.kt) ----------

/** Karten auf dieser Plattform – „Erholung“ (Health Connect) gibt es nur auf Android */
const webCards = ids => ids.filter(id => id !== 'recovery');

/** Warum eine Karte gerade nicht erscheint (wie homeCardHint) */
function homeCardHint(id) {
  if (id === 'nutrition' && !(store.nutritionGoal.kcal > 0 || store.nutritionGoal.protein > 0) && !store.foodLog.length)
    return tr('Erscheint, sobald du ein Ernährungsziel setzt oder etwas einträgst', 'Shows once you set a nutrition goal or log food');
  if (['review', 'muscles', 'trend'].includes(id) && !store.sets.length) return tr('Erscheint nach deinem ersten Satz', 'Shows after your first set');
  if (id === 'records' && !recordEvents(store).length) return tr('Erscheint mit deinem ersten Rekord', 'Shows with your first record');
  return null;
}

/** Kurz-Zusammenfassung für die Zeile in der Übersicht (wie homeCardsSummary) */
function homeCardsSummary() {
  const ids = webCards(HOME_CARDS.map(c => c[0]));
  const shown = ids.filter(id => !store.homeHidden.includes(id)).length;
  return !store.homeCards.length && shown === ids.length ? tr('Standard – alle Karten', 'Default – all cards')
    : tr(`${shown} von ${ids.length} Karten sichtbar`, `${shown} of ${ids.length} cards visible`);
}

function homeSettings() {
  const all = orderedHomeCards(store.homeCards);
  const list = h('div', { class: 'card settings-card home-cards' }, webCards(all).map(id => {
    const visible = !store.homeHidden.includes(id);
    const hint = homeCardHint(id);
    return h('div', { class: ['home-card-row', visible ? '' : 'off'], 'data-id': id },
      h('span', { class: 'nav-row-emoji' }, homeCardEmoji(id)),
      h('span', { class: 'grow' }, h('span', { class: 'nav-row-title' }, homeCardTitle(id)), hint ? h('small', { class: 'muted' }, hint) : null),
      h('button', { class: 'switch-btn', role: 'switch', 'aria-checked': String(visible), 'aria-label': homeCardTitle(id),
        onclick: () => store.setHomeCardHidden(id, visible) }, switchMark(visible)),
      h('span', { class: 'drag-handle', 'aria-label': tr('Verschieben', 'Move') }, icon('drag')));
  }));
  // „Erholung“ fehlt im Web – beim Speichern an ihrem bisherigen Platz wieder einsetzen, damit Android sie nicht nach hinten schiebt
  enableHandleDrag(list, order => {
    const i = all.indexOf('recovery');
    store.changeHomeCards([...order.slice(0, i), 'recovery', ...order.slice(i)]);
  });
  return [
    muted(tr('Reihenfolge am Griff ziehen, Karten mit dem Schalter ein- oder ausblenden.', 'Drag the handle to reorder, use the switch to show or hide a card.')),
    list,
    h('button', { class: 'btn text', disabled: !store.homeCards.length && !store.homeHidden.length, onclick: () => store.resetHomeCards() },
      tr('↺ Standard wiederherstellen', '↺ Restore default')),
  ];
}

/** Zeilen nur am Griff ziehen (sofort, ohne langes Drücken); Nachbarn rutschen weich nach (wie enableDrag in workout.js) */
function enableHandleDrag(list, onDrop) {
  const slide = (el, move) => {
    const before = el.offsetTop;
    move();
    el.style.transition = 'none';
    el.style.transform = `translateY(${before - el.offsetTop}px)`;
    void el.offsetHeight;
    el.style.transition = 'transform .18s ease-out';
    el.style.transform = '';
  };
  for (const row of list.children) {
    const handle = row.querySelector('.drag-handle');
    let active = false, startY = 0, base = 0;
    handle.addEventListener('pointerdown', e => {
      active = true; startY = e.clientY; base = row.offsetTop;
      handle.setPointerCapture(e.pointerId);
      row.classList.add('dragging');
      e.preventDefault();
    });
    handle.addEventListener('pointermove', e => {
      if (!active) return;
      const top = base + e.clientY - startY;
      for (let i = 0; i < 20; i++) {
        const next = row.nextElementSibling, prev = row.previousElementSibling;
        if (next && top + row.offsetHeight > next.offsetTop + next.offsetHeight / 2) slide(next, () => row.before(next));
        else if (prev && top < prev.offsetTop + prev.offsetHeight / 2) slide(prev, () => row.after(prev));
        else break;
      }
      row.style.transition = 'none';
      row.style.transform = `translateY(${top - row.offsetTop}px)`;
    });
    const end = () => {
      if (!active) return;
      active = false;
      row.classList.remove('dragging');
      row.style.transform = '';
      onDrop([...list.children].map(r => r.dataset.id)); // speichert → Neuzeichnen
    };
    handle.addEventListener('pointerup', end);
    handle.addEventListener('pointercancel', end);
  }
}
