// Level-System (Roadmap Schritt 6) – entspricht Levels.kt.
// Punkte (XP) rückwirkend aus den vorhandenen Daten; Level n → n+1 braucht 100 + 50·(n−1) XP.

import { store } from './store.js';
import { tr, fmtKcal, isWork, startOfWeek } from './core.js';
import { allSessions, goalSessions, recordEvents } from './stats.js';
import { goalProgress } from './goals.js';
import { h, dialog, ring, icon } from './ui.js';
import { openDialog, closeDialog } from './nav.js';
import { badgesRow } from './badges.js';

export const XP = { SESSION: 50, SET: 5, RECORD: 25, WEEK_GOAL: 50, GOAL: 200 };

/** Punkte bis einschließlich `until`, aufgeschlüsselt (wie xpBreakdown). */
export function xpBreakdown(until = Infinity) {
  return store.memo('xp:' + until, () => computeXp(until));
}

function computeXp(until) {
  const sessions = allSessions(store).filter(t => t.start <= until);
  const perWeek = new Map();
  for (const t of goalSessions(store).filter(t => t.start <= until)) perWeek.set(startOfWeek(t.start), (perWeek.get(startOfWeek(t.start)) ?? 0) + 1);
  const b = {
    sessions: sessions.length,
    sets: store.sets.filter(s => isWork(s) && s.time <= until).length,
    records: recordEvents(store).filter(r => r.set.time <= until).length,
    weeks: [...perWeek.values()].filter(n => n >= store.weeklyGoal).length,
    goals: store.goals.filter(g => { const r = goalProgress(g).reachedAt; return r != null && r <= until; }).length,
  };
  b.total = b.sessions * XP.SESSION + b.sets * XP.SET + b.records * XP.RECORD + b.weeks * XP.WEEK_GOAL + b.goals * XP.GOAL;
  return b;
}

export const xpForNext = level => 100 + 50 * (level - 1);

/** { level, into, needed, fraction } */
export function levelOf(xp) {
  let level = 1, rest = xp;
  while (rest >= xpForNext(level)) { rest -= xpForNext(level); level++; }
  return { level, into: rest, needed: xpForNext(level), fraction: rest / xpForNext(level) };
}

export function levelTitle(level) {
  return level >= 50 ? tr('Gym-Legende', 'Gym legend') : level >= 40 ? tr('Muskel-Meerschwein', 'Muscle guinea pig')
    : level >= 30 ? tr('Eiserner Nager', 'Iron rodent') : level >= 20 ? tr('Kraftpaket', 'Powerhouse')
      : level >= 10 ? tr('Hantel-Held', 'Dumbbell hero') : level >= 5 ? tr('Trainingsschweinchen', 'Gym piggy') : tr('Frischling', 'Rookie');
}

/** Nächstes Level mit neuem Titel (null = schon der höchste). */
export const nextTitleLevel = level => [5, 10, 20, 30, 40, 50].find(n => n > level) ?? null;

/** Level-Aufstieg durch ein Training: neues Level oder null (wie levelUpIn). */
export function levelUpIn(t) {
  const before = levelOf(xpBreakdown(t.start - 1).total).level;
  const after = levelOf(xpBreakdown(t.end).total).level;
  return after > before ? after : null;
}

function explainDialog(xp) {
  const rows = [
    [tr('Training', 'Workout'), XP.SESSION, xp.sessions], [tr('Satz (ohne Aufwärmen)', 'Set (no warm-ups)'), XP.SET, xp.sets],
    [tr('Rekord', 'Record'), XP.RECORD, xp.records], [tr('Woche mit Wochenziel', 'Week with weekly goal'), XP.WEEK_GOAL, xp.weeks],
    [tr('Erreichtes Ziel', 'Goal reached'), XP.GOAL, xp.goals],
  ];
  const info = levelOf(xp.total);
  const next = nextTitleLevel(info.level);
  openDialog(() => dialog(null, [
    h('div', { class: 'xp-summary' },
      h('div', { class: 'row' }, ring(info.fraction, 66, { text: String(info.level), color: 'var(--primary)' }),
        h('div', { class: 'grow' }, h('b', null, levelTitle(info.level)), h('h2', null, fmtKcal(xp.total) + ' XP'))),
      h('p', null, tr(`Noch ${info.needed - info.into} Punkte bis Level ${info.level + 1}`, `${info.needed - info.into} points to level ${info.level + 1}`)),
      next ? h('small', null, tr('🏁 Als Nächstes', '🏁 Up next') + ' · ' + tr(`Level ${next} · ${levelTitle(next)}`, `Level ${next} · ${levelTitle(next)}`)) : null),
    h('h3', null, tr('Wofür gibt es Punkte?', 'How do I earn points?')),
    rows.map(([label, per, n]) => h('div', { class: 'xp-row' },
      h('div', { class: 'row' }, h('div', { class: 'grow' }, h('b', null, label), h('small', { class: 'muted' }, n + ' × ' + per + ' XP')),
        h('b', { class: 'accent' }, fmtKcal(per * n) + ' XP')),
      h('progress', { class: 'xp-bar', max: xp.total, value: per * n }))),
    h('hr'),
    h('p', { class: 'muted small' }, tr('Jedes Level braucht 50 Punkte mehr als das vorige. Titel gibt es ab Level 5, 10, 20, 30, 40 und 50.',
      'Each level needs 50 points more than the one before. New titles at levels 5, 10, 20, 30, 40 and 50.')),
  ], [{ label: 'OK', onClick: closeDialog }], closeDialog));
}

/** Karte auf der Startseite (wie LevelCard): Level oben, Abzeichen-Zeile darunter. */
export function levelCard() {
  const xp = xpBreakdown();
  if (!xp.total) return null;
  const info = levelOf(xp.total);
  const badges = badgesRow();
  return h('div', { class: 'card level-card' },
    h('button', { class: 'level-main', onclick: () => explainDialog(xp) },
      h('div', { class: 'row' }, h('span', { class: 'level-ring' },
        ring(info.fraction, 48, { color: 'var(--primary)' }), icon('star', 22)),
        h('div', { class: 'grow' }, h('b', null, tr(`Level ${info.level} · ${levelTitle(info.level)}`, `Level ${info.level} · ${levelTitle(info.level)}`)),
          h('div', { class: 'row' },
            h('small', { class: 'muted grow' }, tr(`Noch ${info.needed - info.into} Punkte bis Level ${info.level + 1}`, `${info.needed - info.into} points to level ${info.level + 1}`)),
            h('b', { class: 'goal-short' }, `${fmtKcal(xp.total)} XP`))))),
    badges ? [h('hr', { class: 'card-divider' }), badges] : null);
}
