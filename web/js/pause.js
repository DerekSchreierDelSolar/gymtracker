// Pause-Modus (Roadmap 88) – wie Pause.kt: „Ich pausiere gerade“ für Urlaub/Krankheit.
// Wochen, in denen an mindestens einem Tag eine Pause lief, sind Pausen-Wochen: Die Serie bricht dort nicht,
// wächst aber auch nicht (streakFrom in stats.js), kein „verpasst“ im Kalender, die Wochenziel-Quote in „Über dich“
// lässt sie weg. Ein Training (Satz oder Beenden) beendet die Pause automatisch (store.js).
// Gespeichert als JSON `pauses` = [{ from, to? }] (to fehlt = läuft noch).

import { nowMs, tr, fmtDate, startOfWeek, addDays } from './core.js';
import { h } from './ui.js';

/** Montage aller Wochen, in denen an mindestens einem Tag eine Pause lief (laufende Pause bis `now`). */
export function pauseWeeks(store, now = nowMs()) {
  const out = new Set();
  for (const p of store.pauses) {
    const end = p.to ?? now;
    for (let w = startOfWeek(p.from); w <= end; w = startOfWeek(addDays(w, 7))) out.add(w);
  }
  return out;
}

/** „seit 22.12.2026“ */
export const pauseSince = p => tr(`seit ${fmtDate(p.from)}`, `since ${fmtDate(p.from)}`);

const toggle = store => (store.isPaused ? store.endPause() : store.startPause());

/** Schalter-Optik (CSS .switch), z. B. rechts in einer Einstellungszeile */
export const switchMark = on => h('span', { class: ['switch', on ? 'on' : ''], role: 'switch', 'aria-checked': String(on) });

/** Schalter im Wochenziel-Dialog (home.js) */
export function pauseSwitch(store) {
  return h('button', { class: 'switch-row', onclick: () => toggle(store) },
    h('span', { class: 'grow' }, tr('Ich pausiere gerade (Urlaub, krank)', "I'm taking a break (holiday, sick)")),
    switchMark(store.isPaused));
}

/** Kurz-Zusammenfassung für die Zeile in den Einstellungen */
export function pauseSummary(store) {
  const p = store.activePause;
  return p == null ? tr('Aus – für Urlaub oder Krankheit', 'Off – for holidays or illness')
    : tr('An ', 'On ') + pauseSince(p) + tr(' · Serie bleibt', ' · streak kept');
}

export const togglePause = toggle;
