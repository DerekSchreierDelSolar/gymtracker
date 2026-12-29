// Gesamter Zustand + Laden/Speichern + alle Änderungen. Entspricht GymStore.kt.
// Gespeichert wird im selben JSON-Format wie die Android-App (Export/Import funktioniert in beide Richtungen),
// und zwar im localStorage des Browsers.

import { accentOf, themeOf } from './theme.js';
import { nowMs } from './core.js';
import { RENAMED_EXERCISES, TEMPLATES } from './data.js';
import { orderedHomeCards, HOME_CARDS } from './homecards.js';
import { parseRepScheme, encodeScheme, pyramidOf, MAX_PYRAMID_SETS, parseLoad, encodeLoad, repSchemeFor } from './repscheme.js';
import { isLb, setWeightUnit,
  CustomMeta, catalogGroup, isCardio, setAppLanguage, appLanguage, tr, dayKey, SET_TYPES, setTypeOf, isWork,
  GROUP_KEYS, EQUIPMENT_KEYS, migrateArmGroup, validYear, validHeight,
} from './core.js';

const KEY = 'gym_data';
/** Körpermaße: Typ → [Einheit, min, max, de, en] (wie MeasureType in Measures.kt) */
/** Pausenlänge: höchstens 10 min, Schritte 15 s (wie MAX_REST_SECONDS/REST_STEP in Model.kt) */
export const MAX_REST_SECONDS = 600;
/** Größtes erlaubtes Standardgewicht in kg (wie DefaultWeight.kt) */
export const MAX_DEFAULT_WEIGHT = 2000;
export const REST_STEP = 15;
// [Einheit, min, max, de, en, Gruppe (0 Rumpf / 1 Arme / 2 Beine), immer sichtbar] – wie MeasureType in Measures.kt (Roadmap 15 + 42)
export const MEASURE_TYPES = {
  WAIST: ['cm', 40, 250, 'Taille', 'Waist', 0, true],
  CHEST: ['cm', 40, 250, 'Brust', 'Chest', 0, true],
  ARM: ['cm', 10, 80, 'Arm', 'Arm', 1, true],
  HIP: ['cm', 40, 250, 'Hüfte', 'Hips', 0, true],
  THIGH: ['cm', 20, 120, 'Oberschenkel', 'Thigh', 2, true],
  BODYFAT: ['%', 2, 70, 'Körperfett', 'Body fat', 0, true],
  NECK: ['cm', 20, 70, 'Nacken', 'Neck', 0, false],
  SHOULDERS: ['cm', 60, 200, 'Schultern', 'Shoulders', 0, false],
  ARM_L: ['cm', 10, 80, 'Arm links', 'Arm (left)', 1, false],
  ARM_R: ['cm', 10, 80, 'Arm rechts', 'Arm (right)', 1, false],
  FOREARM: ['cm', 10, 60, 'Unterarm', 'Forearm', 1, false],
  FOREARM_L: ['cm', 10, 60, 'Unterarm links', 'Forearm (left)', 1, false],
  FOREARM_R: ['cm', 10, 60, 'Unterarm rechts', 'Forearm (right)', 1, false],
  WRIST: ['cm', 10, 30, 'Handgelenk', 'Wrist', 1, false],
  THIGH_L: ['cm', 20, 120, 'Oberschenkel links', 'Thigh (left)', 2, false],
  THIGH_R: ['cm', 20, 120, 'Oberschenkel rechts', 'Thigh (right)', 2, false],
  CALF: ['cm', 15, 80, 'Wade', 'Calf', 2, false],
  CALF_L: ['cm', 15, 80, 'Wade links', 'Calf (left)', 2, false],
  CALF_R: ['cm', 15, 80, 'Wade rechts', 'Calf (right)', 2, false],
};
/** Zieltypen wie GoalType in Goals.kt; STRENGTH/ENDURANCE gehören zu einer Übung. */
export const GOAL_TYPES = ['STRENGTH', 'ENDURANCE', 'BODYWEIGHT', 'CARDIO_WEEK', 'REGULAR'];
export const GOAL_NEEDS_EXERCISE = ['STRENGTH', 'ENDURANCE'];
const migrateName = n => RENAMED_EXERCISES[n] ?? n;
/** Wdh.-Schema eines Trainings (Roadmap 91) als `{ reps }` zum Einsetzen – leer, wenn nichts Gültiges da ist (JSON nur wenn vorhanden) */
function sessionReps(o) {
  if (!o || typeof o !== 'object' || Array.isArray(o)) return {};
  const reps = Object.fromEntries(Object.entries(o)
    .filter(([k, v]) => k !== '__proto__' && k !== 'constructor' && k !== 'prototype' && parseRepScheme(v))
    .map(([k, v]) => [migrateName(k), v]));
  return Object.keys(reps).length ? { reps } : {};
}

// ----- Ernährung einlesen (wie Food/Meal/FoodEntry.fromJson in Nutrition.kt) -----
export const MEAL_SLOTS = ['BREAKFAST', 'LUNCH', 'DINNER', 'SNACK'];
/** Kategorien der Lebensmittel: Schlüssel → [Emoji, de, en] (wie FoodCategory in Nutrition.kt, Reihenfolge = Anzeige) */
export const FOOD_CATEGORIES = {
  DAIRY: ['🥛', 'Milch & Eier', 'Dairy & eggs'],
  MEAT: ['🍗', 'Fleisch & Fisch', 'Meat & fish'],
  GRAIN: ['🍞', 'Brot & Getreide', 'Bread & grains'],
  FRUIT_VEG: ['🥦', 'Obst & Gemüse', 'Fruit & vegetables'],
  FAT: ['🥜', 'Nüsse & Fette', 'Nuts & fats'],
  SWEETS: ['🍫', 'Süßes & Snacks', 'Sweets & snacks'],
  DRINKS: ['🥤', 'Getränke', 'Drinks'],
  SUPPLEMENT: ['💪', 'Protein & Supplements', 'Protein & supplements'],
  READY: ['🍕', 'Fertiggerichte', 'Ready meals'],
  OTHER: ['🧂', 'Sonstiges', 'Other'],
};
export const NUTRITION_LIMITS = { kcal100: 900, protein100: 100, grams: 5000, factor: 10, entryKcal: 5000, entryProtein: 500 };
const fin = x => (typeof x === 'number' && Number.isFinite(x) ? x : null);
const between = (x, lo, hi) => fin(x) != null && x >= lo && x <= hi;
/** IDs nur als ganze Zahlen (Android liest sie als Long – Kommazahlen würden dort gekürzt und könnten kollidieren) */
const isId = x => Number.isSafeInteger(x);
/** Uhrzeit → Mahlzeit (wie MealSlot.at): bis 11 Frühstück, bis 15 Mittag, bis 17 Snack, danach Abendessen */
export function slotAt(time) {
  const hour = new Date(time).getHours();
  return hour < 11 ? 'BREAKFAST' : hour < 15 ? 'LUNCH' : hour < 17 ? 'SNACK' : 'DINNER';
}
function readFood(o) {
  const name = typeof o.name === 'string' ? o.name.trim() : '';
  if (!isId(o.id) || !name || !between(o.kcal, 0, NUTRITION_LIMITS.kcal100) || !between(o.protein, 0, NUTRITION_LIMITS.protein100)) return null;
  const barcode = typeof o.barcode === 'string' ? o.barcode.replace(/\D/g, '') : '';
  return {
    id: o.id, name, kcal: o.kcal, protein: o.protein,
    ...(fin(o.portion) > 0 && o.portion <= NUTRITION_LIMITS.grams ? { portion: o.portion } : {}),
    ...(barcode ? { barcode } : {}),
    ...(Object.hasOwn(FOOD_CATEGORIES, o.category) ? { category: o.category } : {}),
  };
}
function readMeal(o) {
  const name = typeof o.name === 'string' ? o.name.trim() : '';
  if (!isId(o.id) || !name) return null;
  const items = (Array.isArray(o.items) ? o.items : []).filter(it => it && typeof it === 'object' && isId(it.food)
    && fin(it.grams) > 0 && it.grams <= NUTRITION_LIMITS.grams).map(it => ({ food: it.food, grams: it.grams }));
  // Mahlzeit, unter der die Vorlage erscheint (fehlt = überall, ältere Vorlagen)
  // category = Kategorie in der Vorlagen-Auswahl (fehlt = automatisch nach den Zutaten)
  return { id: o.id, name, items, ...(MEAL_SLOTS.includes(o.slot) ? { slot: o.slot } : {}),
    ...(Object.hasOwn(FOOD_CATEGORIES, o.category) ? { category: o.category } : {}) };
}
function readFoodEntry(o) {
  const L = NUTRITION_LIMITS;
  if (!isId(o.id) || fin(o.time) == null || !between(o.kcal, 0, L.entryKcal * L.factor) || !between(o.protein, 0, L.entryProtein * L.factor)) return null;
  const grams = fin(o.grams) > 0 && o.grams <= L.grams ? o.grams : null;
  const factor = fin(o.factor) > 0 && o.factor <= L.factor ? o.factor : null;
  const name = typeof o.name === 'string' && o.name.trim() ? o.name.trim() : tr('Schnelleintrag', 'Quick entry');
  return {
    id: o.id, time: o.time, slot: MEAL_SLOTS.includes(o.slot) ? o.slot : slotAt(o.time), name, kcal: o.kcal, protein: o.protein,
    ...(isId(o.food) && grams != null ? { food: o.food, grams } : {}),
    ...(isId(o.meal) && factor != null ? { meal: o.meal, factor } : {}),
  };
}
/** Neue ID: Zeitstempel, aber größer als alle vorhandenen (wie nextId in Nutrition.kt) */
const nextId = list => Math.max(nowMs(), ...list.map(x => x.id + 1));

// Sicherungskopien im localStorage (vor Import/Zurücksetzen, beschädigte Stände). Sie belegen jeweils so viel
// Platz wie die Daten selbst – ist das Limit (~5 MB) erreicht, werden sie zuerst geopfert.
const COPY_KEYS = () => Object.keys(localStorage).filter(k => k === 'gym_data_before_import' || k === 'gym_data_before_reset' || k.startsWith('gym_data_corrupt_'));
/** setItem, das bei vollem Speicher erst die Kopien löscht und es dann noch einmal versucht. */
function storeItem(key, value, { dropCopies = true } = {}) {
  try { localStorage.setItem(key, value); return true; } catch { /* voll */ }
  if (!dropCopies) return false;
  for (const k of COPY_KEYS()) if (k !== key) localStorage.removeItem(k);
  try { localStorage.setItem(key, value); return true; } catch { return false; }
}

/** So lange bleiben übersprungene Trainings gespeichert (Skip.kt) */
export const SKIP_KEEP_DAYS = 14;

class GymStore {
  exercises = [];
  sets = [];            // { id, exercise, weight, reps, time, type? } (type fehlt = NORMAL)
  groups = {};          // Übungsname → Muskelgruppe
  workouts = [];        // { id, name, exercises: [], targets: {} }
  sessions = [];        // { id, workoutId, workoutName, exercises, start, end, targets }
  weights = [];         // { time, kg }, älteste zuerst
  notes = {};           // Notizen: { Übung: { Tag (dayKey): Text } } – wie GymStore.notes
  restSeconds = 90;
  lastExport = 0;
  weeklyGoal = 3;
  /** Meerschweinchen-Sprüche im Summary (Roadmap 64); JSON settings.quotes = false nur wenn aus */
  quotesOn = true;
  /** Automatisch zur nächsten Übung, wenn das Satzziel erreicht ist (Roadmap 33); JSON settings.autoNext = false nur wenn aus */
  autoNextOn = true;
  /** „Mein Studio“ (machines.js): Marken der Geräte / Übungslisten danach filtern; JSON settings.studio, studioOnly nur wenn gesetzt */
  studioBrands = [];
  studioOnly = false;
  /** Reihenfolge der Startseiten-Karten (Roadmap 70, homecards.js): IDs, leer = Standard; JSON settings.homeCards nur wenn abweichend */
  homeCards = [];
  /** Ausgeblendete Startseiten-Karten (Roadmap 41): IDs; JSON settings.homeHidden nur wenn nicht leer */
  homeHidden = [];
  themeMode = 'system';
  accent = accentOf('indigo');
  profile = {};          // optional für genauere kcal: { sex: 'm'|'f', birthYear, height } – wie GymStore.profile
  measures = [];         // Körpermaße [{ time, type, value }] (measures.js) – wie GymStore.measures
  cycle = null;          // Trainingsblock mit Deload { start, weeks } (cycle.js) – wie GymStore.cycle
  goals = [];            // langfristige Ziele { id, type, exercise?, target, start, created } – wie GymStore.goals (goals.js)
  foods = [];            // Ernährung (nutrition.js): Lebensmittel { id, name, kcal, protein (pro 100 g), portion?, barcode? }
  meals = [];            // Mahlzeit-Vorlagen { id, name, items: [{ food, grams }] }
  foodLog = [];          // Tagebuch { id, time, slot, name, kcal, protein, food?, grams?, meal?, factor? }, älteste zuerst
  nutritionGoal = { kcal: 0, protein: 0 }; // Tagesziele (0 = keins), JSON settings.kcalGoal/proteinGoal
  skips = [];            // Übersprungene Trainings [{ workoutId, day }] (Roadmap 63, wie GymStore.skips)
  pauses = [];           // Pause-Modus (pause.js) [{ from, to? }], älteste zuerst, to fehlt = läuft noch – wie GymStore.pauses
  favorites = [];        // Lieblingsübungen (★, in Listen zuerst) – wie GymStore.favorites (JSON `favorites` nur wenn nicht leer)
  #listeners = new Set();

  constructor() {
    const text = localStorage.getItem(KEY);
    if (!text) return;
    try {
      this.#readFrom(JSON.parse(text));
      // Alte Übungsnamen wurden beim Lesen umbenannt → gleich in neuer Form speichern
      if (Object.keys(RENAMED_EXERCISES).some(k => text.includes(JSON.stringify(k)))) this.#save();
    } catch (e) {
      console.error(e);
      // Beschädigt: Kopie aufheben, bevor der nächste Speichervorgang sie überschreibt
      storeItem(`gym_data_corrupt_${Date.now()}`, text, { dropCopies: false });
      // Nur die 3 neuesten beschädigten Stände behalten
      Object.keys(localStorage).filter(k => k.startsWith('gym_data_corrupt_')).sort().reverse().slice(3).forEach(k => localStorage.removeItem(k));
    }
  }

  /** Wird nach jeder Änderung aufgerufen (die App zeichnet dann neu). */
  subscribe(fn) { this.#listeners.add(fn); }
  #changed() { this.#rev++; this.#listeners.forEach(fn => fn()); }
  /** Zwischenspeicher verwerfen (Debug-Menü) */
  invalidate() { this.#changed(); }

  // Zwischenspeicher für teure Auswertungen (allSessions, sessionStats, recordEvents, Abzeichen, XP …):
  // gilt bis zur nächsten Änderung (#rev) bzw. bis Mitternacht. Wie memo in GymStore.kt.
  #rev = 0;
  #memo = new Map();
  #memoRev = -1;
  #memoDay = -1;
  /** Ergebnis von fn für key (String oder Objekt, z. B. ein Training), einmal pro Datenstand berechnet. */
  memo(key, fn) {
    const day = dayKey(nowMs());
    if (this.#memoRev !== this.#rev || this.#memoDay !== day) { this.#memo.clear(); this.#memoRev = this.#rev; this.#memoDay = day; }
    if (this.#memo.has(key)) return this.#memo.get(key);
    const v = fn();
    this.#memo.set(key, v);
    return v;
  }
  /** Sätze einer Übung, älteste zuerst (Index pro Übung). */
  setsOf(exercise) {
    return this.memo('setsByExercise', () => {
      const m = new Map();
      for (const s of this.sets) { if (!m.has(s.exercise)) m.set(s.exercise, []); m.get(s.exercise).push(s); }
      for (const l of m.values()) l.sort((a, b) => a.time - b.time);
      return m;
    }).get(exercise) ?? [];
  }

  #save() {
    // Schlägt das Speichern fehl (Speicher voll), meldet app.js das – die Änderung wäre sonst beim Schließen weg
    if (!storeItem(KEY, JSON.stringify(this.#toJson()))) window.dispatchEvent(new Event('gym-save-failed'));
    this.#changed();
  }
  saveNow() { this.#save(); }

  /**
   * Fortschritt zurücksetzen (wie resetProgress in GymStore.kt): Sätze, Trainings, Notizen, Gewichte löschen;
   * Übungen, Workouts und Einstellungen bleiben. Vorheriger Stand zusätzlich unter „gym_data_before_reset“.
   */
  resetProgress() {
    const snap = { sets: this.sets, sessions: this.sessions, weights: this.weights, notes: this.notes, measures: this.measures, foodLog: this.foodLog };
    const old = localStorage.getItem(KEY);
    if (old) storeItem('gym_data_before_reset', old, { dropCopies: false });
    this.sets = []; this.sessions = []; this.weights = []; this.notes = {}; this.measures = []; this.foodLog = [];
    this.#save();
    return snap;
  }

  /** „Rückgängig“ nach resetProgress() */
  restoreProgress(s) {
    Object.assign(this, { sets: s.sets, sessions: s.sessions, weights: s.weights, notes: s.notes, measures: s.measures ?? [], foodLog: s.foodLog ?? [] });
    this.#save();
  }

  // ----- Laden / Speichern -----

  #readFrom(root) {
    // Daten können aus einer fremden/kaputten Sicherung stammen → alles prüfen, Ungültiges überspringen
    // (wie Android: unbekannte Kategorie/Gerät ignorieren). Schlüssel wie „__proto__“ nie übernehmen,
    // sonst ließe sich über eine präparierte Datei Object.prototype verändern.
    const arr = x => (Array.isArray(x) ? x : []);
    const obj = x => (x && typeof x === 'object' && !Array.isArray(x) ? x : {});
    const objs = x => arr(x).filter(o => o && typeof o === 'object' && !Array.isArray(o));
    const entries = o => Object.entries(obj(o)).filter(([k]) => k !== '__proto__' && k !== 'constructor' && k !== 'prototype');
    const num = x => (typeof x === 'number' && Number.isFinite(x) ? x : null);
    // Puls eines Trainings (aus Health Connect, nur Android) – wie HeartRate.fromJson in Model.kt
    const heartRate = o => {
      if (!o || typeof o !== 'object') return null;
      const avg = Math.round(num(o.avg) ?? 0), max = Math.round(num(o.max) ?? 0);
      if (avg < 20 || avg > 250 || max < avg || max > 250) return null;
      const min = Math.min(avg, Math.max(0, Math.round(num(o.min) ?? avg)));
      const ints = a => arr(a).map(v => Math.min(250, Math.max(0, Math.round(num(v) ?? 0))));
      const curve = ints(o.curve), fine = ints(o.fine);   // fine = Ø je 10 s (Puls pro Satz), fehlt bei älteren Daten
      return fine.length ? { avg, max, min, curve, fine } : { avg, max, min, curve };
    };
    const intMap = o => Object.fromEntries(entries(o).map(([k, v]) => [migrateName(k), Number(v) || 0]));
    const names = x => arr(x).filter(n => typeof n === 'string').map(migrateName);

    for (const n of names(root.exercises)) if (!this.exercises.includes(n)) this.exercises.push(n);
    // Katalog-Übungen ignorieren (Kategorie kommt aus dem Katalog); frühere Kategorie „ARME“ unten nach Muskeln aufteilen
    const oldArms = [];
    for (const [k, g] of entries(root.groups)) {
      const n = migrateName(k);
      if (catalogGroup(n)) continue;
      if (g === 'ARME') oldArms.push(n); else if (GROUP_KEYS.includes(g)) this.groups[n] = g;
    }
    for (const [k, e] of entries(root.customEquipment)) if (EQUIPMENT_KEYS.includes(e)) CustomMeta.equipment[migrateName(k)] = e;
    for (const t of names(root.customTimed)) CustomMeta.timed.add(t);
    for (const [k, m] of entries(root.customMuscles)) {
      CustomMeta.muscles[migrateName(k)] = { primary: arr(m?.primary).map(String), secondary: arr(m?.secondary).map(String) };
    }
    for (const n of oldArms) this.groups[n] = migrateArmGroup(CustomMeta.muscles[n]);

    this.workouts = objs(root.workouts).map(o => ({
      id: o.id, name: String(o.name ?? ''),
      exercises: names(o.exercises),
      targets: intMap(o.targets),
      // Trainingstage laut Plan: 1 = Montag … 7 = Sonntag (wie Workout.days)
      days: arr(o.days).map(Number).filter(d => d >= 1 && d <= 7),
      // Supersätze: mit der nächsten Übung verbunden (wie Workout.links)
      links: names(o.links),
      // Pause pro Übung in Sekunden (wie Workout.rests, Roadmap 28): 0 = keine Pause
      rests: Object.fromEntries(entries(o.rests).filter(([, v]) => typeof v === 'number' && v >= 0 && v <= MAX_REST_SECONDS)
        .map(([k, v]) => [migrateName(k), Math.trunc(v)])), // nur echte Zahlen (wie GymStore.kt)
      // Wdh.-Schema pro Übung (wie Workout.reps, Roadmap 29): Ungültiges fällt weg
      reps: Object.fromEntries(entries(o.reps).map(([k, v]) => [migrateName(k), v]).filter(([, v]) => parseRepScheme(v))),
      // % vom 1RM (wie Workout.load, Roadmap 76)
      load: Object.fromEntries(entries(o.load).map(([k, v]) => [migrateName(k), v]).filter(([, v]) => parseLoad(v))),
      // Standardgewicht in kg (wie Workout.defaultWeights): nur echte Zahlen
      defaultWeights: Object.fromEntries(entries(o.defaultWeights).filter(([, v]) => typeof v === 'number' && v >= 0 && v <= MAX_DEFAULT_WEIGHT)
        .map(([k, v]) => [migrateName(k), v])),
    }));
    const s = obj(root.settings);
    this.weeklyGoal = num(s.weeklyGoal) ?? 3;
    const goalInt = (x, max) => (Number.isInteger(x) && x > 0 ? Math.min(x, max) : 0);
    this.nutritionGoal = { kcal: goalInt(s.kcalGoal, 10000), protein: goalInt(s.proteinGoal, 1000) };
    // Ernährung: Ungültiges überspringen, doppelte IDs nur einmal (wie GymStore.kt)
    const uniq = list => { const ids = new Set(); return list.filter(o => !ids.has(o.id) && ids.add(o.id)); };
    this.foods = uniq(objs(root.foods).map(readFood).filter(Boolean));
    this.meals = uniq(objs(root.meals).map(readMeal).filter(Boolean));
    this.foodLog = uniq(objs(root.foodLog).map(readFoodEntry).filter(Boolean)).sort((a, b) => a.time - b.time);
    this.restSeconds = num(s.restSeconds) ?? 90;
    this.quotesOn = s.quotes !== false;
    this.autoNextOn = s.autoNext !== false;
    this.studioBrands = Array.isArray(s.studio) ? [...new Set(s.studio.filter(x => typeof x === 'string' && x))] : [];
    this.studioOnly = s.studioOnly === true && this.studioBrands.length > 0;
    this.homeCards = Array.isArray(s.homeCards) ? s.homeCards.filter(x => typeof x === 'string' && x) : [];
    this.homeHidden = Array.isArray(s.homeHidden) ? [...new Set(s.homeHidden.filter(x => typeof x === 'string' && x))] : [];
    this.lastExport = num(s.lastExport) ?? 0;
    this.themeMode = themeOf(s.theme);
    this.accent = accentOf(s.accent);
    setAppLanguage(s.language ?? 'de');
    setWeightUnit(s.unit);

    // Profil (optional): ungültige Werte überspringen (wie readFrom in GymStore.kt)
    const pr = obj(root.profile);
    this.profile = {};
    if (pr.sex === 'm' || pr.sex === 'f') this.profile.sex = pr.sex;
    if (validYear(num(pr.birthYear))) this.profile.birthYear = num(pr.birthYear);
    if (validHeight(num(pr.height))) this.profile.height = num(pr.height);

    // Körpermaße: unbekannter Typ oder Wert außerhalb des Bereichs → überspringen (wie GymStore.kt)
    this.measures = objs(root.measures).filter(o => typeof o.type === 'string' && Object.hasOwn(MEASURE_TYPES, o.type) && num(o.time) != null && num(o.value) != null
      && o.value >= MEASURE_TYPES[o.type][1] && o.value <= MEASURE_TYPES[o.type][2]).map(o => ({ time: o.time, type: o.type, value: o.value }))
      .sort((a, b) => a.time - b.time);

    // Trainingsblock (wie GymStore.kt): Wochen 2–8
    const cy = obj(root.cycle);
    this.cycle = num(cy.start) != null && Number.isInteger(cy.weeks) && cy.weeks >= 2 && cy.weeks <= 8 ? { start: cy.start, weeks: cy.weeks } : null;

    this.favorites = [...new Set(names(root.favorites))];
    // Ziele: unbekannter Typ, fehlende Übung oder Zielwert ≤ 0 → überspringen (wie GymStore.kt)
    this.goals = objs(root.goals).filter(o => GOAL_TYPES.includes(o.type) && num(o.target) > 0 &&
      (!GOAL_NEEDS_EXERCISE.includes(o.type) || typeof o.exercise === 'string')).map((o, i) => ({
      id: num(o.id) ?? i, type: o.type,
      ...(GOAL_NEEDS_EXERCISE.includes(o.type) ? { exercise: migrateName(o.exercise) } : {}),
      target: o.target, start: num(o.start) ?? 0, created: num(o.created) ?? 0,
    }));

    // Pausen: ohne Beginn oder Ende vor Beginn → überspringen; nur die letzte darf noch laufen (wie GymStore.kt)
    this.pauses = objs(root.pauses).filter(o => num(o.from) > 0 && (o.to == null || num(o.to) >= o.from))
      .map(o => (o.to != null ? { from: o.from, to: o.to } : { from: o.from })).sort((a, b) => a.from - b.from);
    this.pauses.slice(0, -1).forEach((p, i) => { if (p.to == null) p.to = this.pauses[i + 1].from; });

    // Übersprungene Trainings: nur die letzten SKIP_KEEP_DAYS Tage (wie GymStore.kt)
    const oldestSkip = dayKey(nowMs() - SKIP_KEEP_DAYS * 86400000);
    this.skips = [];
    for (const o of objs(root.skips)) {
      if (num(o.workoutId) == null || o.workoutId === 0 || !Number.isInteger(o.day) || o.day < oldestSkip) continue;
      if (!this.skips.some(s => s.workoutId === o.workoutId && s.day === o.day)) this.skips.push({ workoutId: o.workoutId, day: o.day });
    }

    this.weights = objs(root.weights).filter(o => num(o.time) != null && num(o.kg) != null)
      .map(o => ({ time: o.time, kg: o.kg })).sort((a, b) => a.time - b.time);
    for (const [ex, days] of entries(root.notes)) {
      const n = migrateName(ex);
      for (const [d, text] of entries(days)) if (text) (this.notes[n] ??= {})[d] = String(text);
    }
    this.sessions = objs(root.sessions).filter(o => num(o.start) != null && num(o.end) != null).map(o => ({
      id: o.id, workoutId: o.workoutId, workoutName: String(o.workoutName ?? ''),
      exercises: names(o.exercises),
      start: o.start, end: o.end, targets: intMap(o.targets),
      // Kopie des Wdh.-Schemas beim Beenden (Roadmap 91), nur wenn vorhanden
      ...sessionReps(o.reps),
      ...(heartRate(o.hr) ? { hr: heartRate(o.hr) } : {}),
    }));
    this.sets = objs(root.sets)
      .filter(o => typeof o.exercise === 'string' && num(o.weight) != null && num(o.reps) != null && num(o.time) != null)
      .map(o => ({
        id: o.id, exercise: migrateName(o.exercise), weight: o.weight, reps: o.reps, time: o.time,
        // Satz-Typ nur speichern, wenn er nicht „Normal“ ist (wie Android)
        ...(SET_TYPES.includes(o.type) && o.type !== 'NORMAL' ? { type: o.type } : {}),
        // Wdh. in Reserve (Schritt 12, wie GymSet.rir) nur wenn gültig
        ...(Number.isInteger(o.rir) && o.rir >= 0 && o.rir <= 10 ? { rir: o.rir } : {}),
      }));
  }

  #toJson() {
    return {
      app: 'GymTracker',
      version: 1,
      exercises: this.exercises,
      groups: this.groups,
      customEquipment: CustomMeta.equipment,
      customTimed: [...CustomMeta.timed],
      customMuscles: CustomMeta.muscles,
      workouts: this.workouts.map(({ days, links, rests, reps, load, defaultWeights, ...w }) => {
        const l = (links ?? []).filter(e => w.exercises.includes(e));
        const r = Object.fromEntries(Object.entries(rests ?? {}).filter(([e]) => w.exercises.includes(e)));
        const rp = Object.fromEntries(Object.entries(reps ?? {}).filter(([e]) => w.exercises.includes(e)));
        const ld = Object.fromEntries(Object.entries(load ?? {}).filter(([e]) => w.exercises.includes(e)));
        const dw = Object.fromEntries(Object.entries(defaultWeights ?? {}).filter(([e]) => w.exercises.includes(e)));
        return { ...w, ...(days?.length ? { days } : {}), ...(l.length ? { links: l } : {}), ...(Object.keys(r).length ? { rests: r } : {}),
          ...(Object.keys(rp).length ? { reps: rp } : {}), ...(Object.keys(ld).length ? { load: ld } : {}), ...(Object.keys(dw).length ? { defaultWeights: dw } : {}) };
      }),
      sessions: this.sessions,
      weights: this.weights,
      notes: this.notes,
      settings: {
        restSeconds: this.restSeconds,
        lastExport: this.lastExport,
        theme: this.themeMode,
        ...(this.accent.id !== 'indigo' ? { accent: this.accent.id } : {}),
        language: appLanguage,
        ...(isLb() ? { unit: 'lb' } : {}),
        weeklyGoal: this.weeklyGoal,
        ...(this.quotesOn ? {} : { quotes: false }),
        ...(this.autoNextOn ? {} : { autoNext: false }),
        ...(this.studioBrands.length ? { studio: this.studioBrands } : {}),
        ...(this.studioOnly ? { studioOnly: true } : {}),
        ...(this.homeCards.length ? { homeCards: this.homeCards } : {}),
        ...(this.homeHidden.length ? { homeHidden: this.homeHidden } : {}),
        ...(this.nutritionGoal.kcal > 0 ? { kcalGoal: this.nutritionGoal.kcal } : {}),
        ...(this.nutritionGoal.protein > 0 ? { proteinGoal: this.nutritionGoal.protein } : {}),
      },
      sets: this.sets,
      ...(Object.keys(this.profile).length ? { profile: this.profile } : {}),
      ...(this.favorites.length ? { favorites: this.favorites } : {}),
      ...(this.goals.length ? { goals: this.goals } : {}),
      ...(this.cycle ? { cycle: this.cycle } : {}),
      ...(this.pauses.length ? { pauses: this.pauses } : {}),
      ...(this.skips.length ? { skips: this.skips } : {}),
      ...(this.measures.length ? { measures: this.measures } : {}),
      ...(this.foods.length ? { foods: this.foods } : {}),
      ...(this.meals.length ? { meals: this.meals } : {}),
      ...(this.foodLog.length ? { foodLog: this.foodLog } : {}),
    };
  }

  // ----- Export / Import -----

  exportJson() { return JSON.stringify(this.#toJson(), null, 2); }

  /** Was in einer Sicherung steckt – null, wenn es keine gültige GymTracker-Sicherung ist. */
  inspectBackup(text) {
    try {
      const root = JSON.parse(text);
      if (!Array.isArray(root.exercises) || !Array.isArray(root.sets)) return null;
      return {
        exercises: root.exercises.length, sets: root.sets.length,
        workouts: root.workouts?.length ?? 0, sessions: root.sessions?.length ?? 0,
      };
    } catch { return null; }
  }

  /** Ersetzt alle Daten. Die bisherigen werden vorher unter „gym_data_before_import“ abgelegt. */
  importJson(text) {
    const root = JSON.parse(text); // zuerst parsen: bei Fehler bleibt alles unverändert
    const old = localStorage.getItem(KEY);
    if (old) storeItem('gym_data_before_import', old, { dropCopies: false });
    this.#clearAll();
    try {
      this.#readFrom(root);
    } catch (e) {
      // Halb eingelesene Daten verwerfen, alten Stand zurückholen (sonst überschreibt ihn der nächste Speichervorgang)
      this.#clearAll();
      if (old) this.#readFrom(JSON.parse(old));
      throw e;
    }
    this.#save();
  }

  #clearAll() {
    this.#rev++;
    this.exercises = []; this.sets = []; this.groups = {}; this.workouts = []; this.sessions = []; this.weights = []; this.notes = {};
    CustomMeta.equipment = {}; CustomMeta.timed = new Set(); CustomMeta.muscles = {};
    this.profile = {};
    this.goals = [];
    this.favorites = [];
    this.cycle = null;
    this.pauses = [];
    this.skips = [];
    this.measures = [];
    this.foods = []; this.meals = []; this.foodLog = [];
    this.nutritionGoal = { kcal: 0, protein: 0 };
    this.weeklyGoal = 3; // Sicherung ohne „settings“ → Standard statt des alten Werts
    this.quotesOn = true;
    this.autoNextOn = true;
    this.studioBrands = [];
    this.studioOnly = false;
    this.homeCards = [];
    this.homeHidden = [];
  }

  markExported() { this.lastExport = nowMs(); this.#save(); }

  // ----- Einstellungen -----

  setRest(sec) { this.restSeconds = sec; this.#save(); }
  setQuotes(on) { this.quotesOn = on; this.#save(); }
  toggleStudioBrand(brand) {
    this.studioBrands = this.studioBrands.includes(brand) ? this.studioBrands.filter(b => b !== brand) : [...this.studioBrands, brand];
    if (!this.studioBrands.length) this.studioOnly = false;
    this.#save();
  }
  setStudioOnly(on) { this.studioOnly = on; this.#save(); }
  setAutoNext(on) { this.autoNextOn = on; this.#save(); }
  /** Reihenfolge der Startseiten-Karten speichern (wie changeHomeCards); Standard = leer */
  changeHomeCards(ids) {
    const o = orderedHomeCards(ids);
    this.homeCards = o.every((id, i) => id === HOME_CARDS[i][0]) ? [] : o;
    this.#save();
  }
  /** Karte ein-/ausblenden (wie setHomeCardHidden) */
  setHomeCardHidden(id, hidden) {
    this.homeHidden = hidden ? [...new Set([...this.homeHidden, id])] : this.homeHidden.filter(x => x !== id);
    this.#save();
  }
  /** Reihenfolge und Sichtbarkeit auf Standard */
  resetHomeCards() { this.homeCards = []; this.homeHidden = []; this.#save(); }
  setAccent(id) { this.accent = accentOf(id); this.#save(); }
  setTheme(mode) { this.themeMode = themeOf(mode); this.#save(); }
  /** Profil ändern; null/ungültig = Feld entfernen */
  updateProfile(changes) {
    const p = { ...this.profile, ...changes };
    for (const k of Object.keys(p)) if (p[k] == null) delete p[k];
    this.profile = p; this.#save();
  }
  setLanguage(lang) { setAppLanguage(lang); this.#save(); }
  /** Gewichtseinheit "kg" | "lb" (nur Anzeige/Eingabe, gespeichert wird immer kg) – wie setUnit in GymStore.kt. */
  setUnit(u) { setWeightUnit(u); this.#save(); }
  /** Muskeln einer eigenen Übung festlegen (leere Auswahl = entfernen). */
  setCustomMuscles(name, m) {
    if (m.primary.length || m.secondary.length) CustomMeta.muscles[name] = m; else delete CustomMeta.muscles[name];
    this.#save();
  }

  changeWeeklyGoal(n) { this.weeklyGoal = Math.min(14, Math.max(1, n)); this.#save(); }

  // ----- Übungen -----

  // ----- Favoriten (★) – wie GymStore.kt -----
  isFavorite(name) { return this.favorites.includes(name); }
  /** Favorit an/aus, gibt den neuen Zustand zurück */
  toggleFavorite(name) {
    const now = !this.isFavorite(name);
    this.favorites = now ? [...this.favorites, name] : this.favorites.filter(e => e !== name);
    this.#save();
    return now;
  }

  hasExercise(name) {
    const n = name.trim().toLowerCase();
    return this.exercises.some(e => e.toLowerCase() === n);
  }

  addExercise(name, group = null) {
    const n = name.trim();
    if (!n || this.hasExercise(n)) return;
    this.exercises.push(n);
    const g = group ?? catalogGroup(n);
    if (g) this.groups[n] = g;
    this.#save();
  }

  /** Eigene Übung anlegen; false, wenn der Name leer ist oder schon existiert. */
  addCustomExercise(name, group, equipment, timed, muscles = null) {
    const n = name.trim();
    if (!n || this.hasExercise(n) || catalogGroup(n)) return false;
    this.exercises.push(n);
    this.groups[n] = group;
    if (equipment) CustomMeta.equipment[n] = equipment;
    if ((timed || group === 'DEHNEN') && !isCardio(group)) CustomMeta.timed.add(n);
    if (muscles && (muscles.primary.length || muscles.secondary.length)) CustomMeta.muscles[n] = muscles;
    this.#save();
    return true;
  }

  /** Gespeicherte Gruppe, sonst aus dem Katalog, sonst „Sonstige“. */
  /** Katalog-Übungen: Kategorie aus dem Katalog; eigene: gespeicherte (wie groupOf in GymStore.kt) */
  groupOf(name) { return catalogGroup(name) ?? this.groups[name] ?? 'SONSTIGE'; }

  /** Notiz einer Übung an einem Tag (dayKey), null = keine. */
  noteFor(exercise, day) { return this.notes[exercise]?.[day] ?? null; }
  /** Notiz setzen; leerer Text löscht sie. */
  setNote(exercise, day, text) {
    const t = text.trim();
    if (t) (this.notes[exercise] ??= {})[day] = t;
    else if (this.notes[exercise]) { delete this.notes[exercise][day]; if (!Object.keys(this.notes[exercise]).length) delete this.notes[exercise]; }
    this.#save();
  }

  /** Nur aus „Meine Übungen“ entfernen: Verlauf, Notizen, Kategorie und Workouts bleiben (wie removeFromList in GymStore.kt). */
  removeFromList(name) {
    const index = this.exercises.indexOf(name);
    this.exercises = this.exercises.filter(e => e !== name);
    this.#save();
    return index;
  }

  /** Aus der Liste entfernte Übung an ihren alten Platz zurück („Rückgängig“) */
  restoreToList(name, index) {
    if (this.hasExercise(name)) return;
    this.exercises.splice(Math.max(0, Math.min(index, this.exercises.length)), 0, name);
    this.#save();
  }

  /** Eigene Übungen (nicht im Katalog): in der Liste, in einem Workout oder mit Verlauf – auch aus der Liste entfernte. */
  get customNames() {
    return [...new Set([...this.exercises, ...this.workouts.flatMap(w => w.exercises), ...this.sets.map(s => s.exercise)])]
      .filter(n => !catalogGroup(n));
  }

  /** Übung komplett löschen: auch Verlauf, Notizen und aus allen Workouts. */
  deleteExercise(name) {
    delete this.notes[name];
    this.exercises = this.exercises.filter(e => e !== name);
    delete this.groups[name];
    delete CustomMeta.equipment[name];
    delete CustomMeta.muscles[name];
    CustomMeta.timed.delete(name);
    this.sets = this.sets.filter(s => s.exercise !== name);
    // Ziele zu dieser Übung hätten sonst keine Übung mehr (wie deleteExercise in GymStore.kt)
    this.goals = this.goals.filter(g => g.exercise !== name);
    this.favorites = this.favorites.filter(e => e !== name);
    for (const w of this.workouts) {
      w.exercises = w.exercises.filter(e => e !== name);
      delete w.targets[name];
      if (w.links) w.links = w.links.filter(e => e !== name);
      if (w.rests) delete w.rests[name];
      if (w.reps) delete w.reps[name];
      if (w.load) delete w.load[name];
      if (w.defaultWeights) delete w.defaultWeights[name];
    }
    this.#save();
  }

  // ----- Workouts -----

  workout(id) { return this.workouts.find(w => w.id === id) ?? null; }

  addWorkout(name) {
    const n = name.trim();
    if (!n) return null;
    const w = { id: nowMs(), name: n, exercises: [], targets: {} };
    this.workouts.push(w);
    this.#save();
    return w;
  }

  /** Ziel-Sätze einer Übung im Workout (Standard 0 = optional). */
  targetFor(w, exercise) { return w.targets[exercise] ?? 0; }

  /** Trainingstag (1 = Mo … 7 = So) im Plan an-/abwählen */
  toggleDay(workoutId, day) {
    const w = this.workout(workoutId);
    if (!w) return;
    const days = w.days ?? [];
    w.days = days.includes(day) ? days.filter(d => d !== day) : [...days, day].sort();
    this.#save();
  }

  /** Pause einer Übung im Workout in Sekunden: eigene (Roadmap 28) oder Standard restSeconds (wie restFor in GymStore.kt) */
  restFor(w, exercise) { return w.rests?.[exercise] ?? this.restSeconds; }

  /** Eigene Pause setzen; null = Eintrag entfällt (gleich dem Standard bleibt stehen, wie GymStore.kt) */
  setExerciseRest(workoutId, exercise, sec) {
    const w = this.workout(workoutId);
    if (!w) return;
    const r = { ...(w.rests ?? {}) };
    if (sec == null) delete r[exercise];
    else r[exercise] = Math.min(MAX_REST_SECONDS, Math.max(0, sec));
    w.rests = r;
    this.#save();
  }

  setTarget(workoutId, exercise, target) {
    const w = this.workout(workoutId);
    if (!w) return;
    const t = Math.min(20, Math.max(0, target));
    w.targets[exercise] = t;
    // Pyramide wächst/schrumpft mit (unter 2 Sätzen wird sie zum festen Schema mit der ersten Zahl), wie GymStore.kt
    const p = parseRepScheme(w.reps?.[exercise]);
    if (p?.kind === 'PYRAMID') {
      w.reps[exercise] = t >= 2 ? encodeScheme({ kind: 'PYRAMID', values: pyramidOf(p.values, Math.min(t, MAX_PYRAMID_SETS)) }) : String(p.values[0]);
    }
    this.#save();
  }

  /** Gewicht als % vom 1RM setzen (Roadmap 76); null = aus, Pyramide = ein Wert je Satz */
  setLoad(workoutId, exercise, values) {
    const w = this.workout(workoutId);
    if (!w) return;
    const l = { ...(w.load ?? {}) };
    if (!values?.length) delete l[exercise];
    else l[exercise] = encodeLoad(values);
    w.load = l;
    this.#save();
  }

  /** Standardgewicht (kg) einer Übung im Workout setzen; null = keins (wie GymStore.setDefaultWeight) */
  setDefaultWeight(workoutId, exercise, kg) {
    const w = this.workout(workoutId);
    if (!w || (w.defaultWeights?.[exercise] ?? null) === kg) return;
    const d = { ...(w.defaultWeights ?? {}) };
    if (kg == null) delete d[exercise]; else d[exercise] = kg;
    w.defaultWeights = d;
    this.#save();
  }

  /** Wdh.-Schema setzen (null = keins); eine Pyramide legt die Ziel-Sätze fest (Roadmap 29) */
  setRepScheme(workoutId, exercise, scheme) {
    const w = this.workout(workoutId);
    if (!w) return;
    const r = { ...(w.reps ?? {}) };
    if (scheme == null) delete r[exercise];
    else r[exercise] = encodeScheme(scheme);
    w.reps = r;
    if (scheme?.kind === 'PYRAMID') w.targets[exercise] = scheme.values.length;
    this.#save();
  }

  changeCycle(c) { this.cycle = c; this.#save(); }

  /** Supersatz-Verbindungen setzen (Auflösen + Rückgängig, supersets.js) */
  setLinks(workoutId, links) {
    const w = this.workout(workoutId);
    if (!w) return;
    w.links = [...links];
    this.#save();
  }

  /** Supersatz bilden: neue Reihenfolge + Verbindungen aus groupedWorkout (supersets.js; dort berechnet, kein Kreis-Import) */
  linkSuperset(workoutId, { exercises, links }) {
    const w = this.workout(workoutId);
    if (!w) return;
    w.exercises = exercises;
    w.links = links;
    this.#save();
  }

  /** Übung von Position `from` nach `to` verschieben (ohne zu speichern – das macht saveNow beim Loslassen). */
  moveInWorkout(workoutId, from, to) {
    const w = this.workout(workoutId);
    if (!w || from === to || from < 0 || to < 0 || from >= w.exercises.length || to >= w.exercises.length) return;
    const [x] = w.exercises.splice(from, 1);
    w.exercises.splice(to, 0, x);
  }

  duplicateWorkout(id) {
    const w = this.workout(id);
    if (!w) return null;
    const copy = { id: nowMs(), name: w.name + tr(' (Kopie)', ' (copy)'), exercises: [...w.exercises], targets: { ...w.targets }, days: [] }; // Plan-Tage nicht doppelt belegen
    this.workouts.push(copy);
    this.#save();
    return copy;
  }

  /** Workout aus Vorlage: fehlende Übungen werden angelegt; Ziel 3 Sätze bzw. 1 Einheit Cardio. */
  addWorkoutFromTemplate(t) {
    t.exercises.forEach(e => {
      if (!this.hasExercise(e)) { this.exercises.push(e); const g = catalogGroup(e); if (g) this.groups[e] = g; }
    });
    const w = {
      id: nowMs(), name: tr(t.de, t.en), exercises: [...t.exercises],
      targets: Object.fromEntries(t.exercises.map(e => [e, isCardio(this.groupOf(e)) ? 1 : 3])),
    };
    this.workouts.push(w);
    this.#save();
    return w;
  }

  /**
   * Workout aus einem Training anlegen („Als Workout speichern“ nach einem freien Training, free.js):
   * Übungen in der Reihenfolge des Trainings, Ziel-Sätze = dort gemachte Arbeitssätze.
   */
  addWorkoutFrom(name, exercises, targets) {
    const n = String(name).trim();
    if (!n || !exercises.length) return null;
    exercises.forEach(e => this.addExercise(e));
    const w = {
      id: nowMs(), name: n, exercises: [...exercises],
      targets: Object.fromEntries(Object.entries(targets).map(([e, t]) => [e, Math.max(0, Math.min(20, t))])),
    };
    this.workouts.push(w);
    this.#save();
    return w;
  }

  deleteWorkout(id) {
    this.workouts = this.workouts.filter(w => w.id !== id);
    this.#save();
  }

  /** Übung im Workout an-/abhaken (fehlt sie in „Meine Übungen“, wird sie dort angelegt). */
  toggleInWorkout(id, exercise) {
    const w = this.workout(id);
    if (!w) return;
    if (w.exercises.includes(exercise)) {
      w.exercises = w.exercises.filter(e => e !== exercise);
    } else {
      if (!this.hasExercise(exercise)) { this.exercises.push(exercise); const g = catalogGroup(exercise); if (g) this.groups[exercise] = g; }
      w.exercises.push(exercise);
    }
    this.#save();
  }

  // ----- Sätze -----

  addSet(exercise, weight, reps, type = 'NORMAL') {
    let now = nowMs();
    // IDs müssen eindeutig sein (zwei Sätze in derselben Millisekunde)
    while (this.sets.some(s => s.id === now)) now++;
    const s = { id: now, exercise, weight, reps, time: now, ...(type !== 'NORMAL' ? { type } : {}) };
    this.sets.push(s);
    this.#closePause(now); // trainiert → Pause vorbei
    this.#save();
    return s;
  }

  /** Wdh. in Reserve setzen (null = entfernen) – wie GymStore.setRir */
  setRir(id, rir) {
    const s = this.sets.find(x => x.id === id);
    if (!s) return;
    if (rir == null) delete s.rir; else s.rir = rir;
    this.#save();
  }

  updateSet(set, weight, reps, type = setTypeOf(set), rir = set.rir ?? null) {
    const s = this.sets.find(x => x.id === set.id);
    if (!s) return;
    s.weight = weight; s.reps = reps;
    if (type === 'NORMAL') delete s.type; else s.type = type;
    if (rir == null || type === 'WARMUP') delete s.rir; else s.rir = rir;
    this.#save();
  }

  /** Gelöschten Satz zurückholen („Rückgängig“) */
  restoreSet(set) {
    if (!this.sets.some(s => s.id === set.id)) this.sets.push(set);
    this.#save();
  }

  deleteSet(set) {
    this.sets = this.sets.filter(s => s.id !== set.id);
    this.#save();
  }

  /** Sätze einer Übung im Zeitraum, älteste zuerst. */
  setsBetween(exercise, start, end) {
    return this.setsOf(exercise).filter(s => s.time >= start && s.time <= end);
  }

  /** Alle Sätze einer Übung, neueste zuerst. */
  setsFor(exercise) {
    return this.memo('setsFor:' + exercise, () => this.setsOf(exercise).slice().reverse()).slice();
  }

  // ----- Trainings -----

  /** Training abschließen; null, wenn kein Satz eingetragen wurde (dann wird nichts gespeichert).
   *  endAt = Ende (letzter Satz, wenn das Beenden vergessen wurde), null = jetzt. */
  finishTraining(workout, start, endAt = null) {
    const end = Math.max(start, endAt ?? nowMs());
    if (workout.exercises.every(e => this.setsBetween(e, start, end).length === 0)) return null;
    const t = {
      id: start, workoutId: workout.id, workoutName: workout.name, exercises: [...workout.exercises], start, end,
      targets: Object.fromEntries(workout.exercises.map(e => [e, this.targetFor(workout, e)])),
      // Kopie des Wdh.-Schemas (Roadmap 91): spätere Änderungen am Workout ändern alte Ringe nicht
      ...sessionReps(Object.fromEntries(workout.exercises.map(e => [e, repSchemeFor(this, workout, e)]).filter(([, s]) => s).map(([e, s]) => [e, encodeScheme(s)]))),
    };
    this.sessions.push(t);
    this.#closePause(end);
    this.#save();
    return t;
  }

  session(id) { return this.sessions.find(t => t.id === id) ?? null; }

  /** Trainings eines Workouts, neuestes zuerst. */
  sessionsFor(workoutId) {
    return this.sessions.filter(t => t.workoutId === workoutId).sort((a, b) => b.start - a.start);
  }

  // ----- Freies Training (Sätze ohne gestartetes Workout) -----

  #inSession(s) {
    return this.sessions.some(t => s.time >= t.start && s.time <= t.end && t.exercises.includes(s.exercise));
  }

  /** Sätze, die zu keinem gespeicherten Training gehören, gruppiert nach Tag (JJJJMMTT). */
  freeSetsByDay() {
    return this.memo('freeSetsByDay', () => this.#computeFreeSetsByDay());
  }

  #computeFreeSetsByDay() {
    const map = new Map();
    for (const s of this.sets) {
      if (this.#inSession(s)) continue;
      const k = dayKey(s.time);
      if (!map.has(k)) map.set(k, []);
      map.get(k).push(s);
    }
    return map;
  }

  /** „Virtuelles“ Training aus den freien Sätzen eines Tages; negative ID = -JJJJMMTT. */
  freeSession(day, byDay = this.freeSetsByDay()) {
    const list = byDay.get(day)?.slice().sort((a, b) => a.time - b.time);
    if (!list?.length) return null;
    const exs = [...new Set(list.map(s => s.exercise))];
    return {
      id: -day, workoutId: -1, workoutName: tr('Freies Training', 'Free workout'), exercises: exs,
      start: list[0].time, end: list[list.length - 1].time,
      targets: Object.fromEntries(exs.map(e => [e, list.filter(s => s.exercise === e && isWork(s)).length])),
    };
  }

  /** Nur für Sätze eines freien Trainings: gehört der Satz zu keinem gespeicherten Training? */
  isFreeSet(s) { return !this.#inSession(s); }

  // ----- Körpergewicht -----

  /** time = gewählter Tag (Nachtragen); Liste bleibt nach Zeit sortiert */
  addWeight(kg, time = nowMs()) { this.weights.push({ time, kg }); this.weights.sort((a, b) => a.time - b.time); this.#save(); }
  /** Gelöschten Eintrag zurückholen („Rückgängig“) */
  // ----- Training überspringen (Roadmap 63, wie Skip.kt) -----
  /** Workout für heute als ausgelassen markieren */
  skipToday(workoutId) {
    const today = dayKey(nowMs());
    if (this.skips.some(s => s.workoutId === workoutId && s.day === today)) return;
    const oldest = dayKey(nowMs() - SKIP_KEEP_DAYS * 86400000);
    this.skips = this.skips.filter(s => s.day >= oldest);
    this.skips.push({ workoutId, day: today });
    this.#save();
  }
  /** Überspringen für heute zurücknehmen (alle bzw. nur dieses Workout) */
  unskipToday(workoutId = null) {
    const today = dayKey(nowMs());
    const before = this.skips.length;
    this.skips = this.skips.filter(s => !(s.day === today && (workoutId == null || s.workoutId === workoutId)));
    if (this.skips.length !== before) this.#save();
  }

  // ----- Pause-Modus (pause.js) -----
  get activePause() { const i = this.#openPause(); return i < 0 ? null : this.pauses[i]; }
  #openPause() { for (let i = this.pauses.length - 1; i >= 0; i--) if (this.pauses[i].to == null) return i; return -1; }
  get isPaused() { return this.activePause != null; }
  startPause() { if (this.isPaused) return; this.pauses.push({ from: nowMs() }); this.#save(); }
  endPause() { if (this.#closePause(nowMs())) this.#save(); }
  /** Laufende Pause beenden (ohne Speichern); nur kurz eingeschaltet (< 10 min) → ganz verwerfen. */
  #closePause(at) {
    const i = this.#openPause();
    if (i < 0) return false;
    if (at - this.pauses[i].from < 10 * 60 * 1000) this.pauses.splice(i, 1);
    else this.pauses[i] = { from: this.pauses[i].from, to: Math.max(at, this.pauses[i].from) };
    return true;
  }

  // ----- Ziele (goals.js) -----
  addGoal(g) { this.goals.push(g); this.#save(); }
  updateGoal(g) { const i = this.goals.findIndex(x => x.id === g.id); if (i >= 0) { this.goals[i] = g; this.#save(); } }
  /** Löscht das Ziel, gibt die Position zurück (für „Rückgängig“). */
  deleteGoal(g) { const i = this.goals.findIndex(x => x.id === g.id); if (i >= 0) { this.goals.splice(i, 1); this.#save(); } return i; }
  restoreGoal(g, i) { if (this.goals.some(x => x.id === g.id)) return; this.goals.splice(Math.min(Math.max(i, 0), this.goals.length), 0, g); this.#save(); }

  // ----- Körpermaße (measures.js) -----
  addMeasure(type, value, time = nowMs()) { this.measures.push({ time, type, value }); this.measures.sort((a, b) => a.time - b.time); this.#save(); }
  updateMeasure(m, value, time = m.time) {
    const i = this.measures.indexOf(m);
    if (i < 0) return;
    this.measures[i] = { time, type: m.type, value };
    this.measures.sort((a, b) => a.time - b.time);
    this.#save();
  }
  deleteMeasure(m) { this.measures = this.measures.filter(x => x !== m); this.#save(); }
  restoreMeasure(m) { this.measures.push(m); this.measures.sort((a, b) => a.time - b.time); this.#save(); }

  restoreWeight(entry) { this.weights.push(entry); this.weights.sort((a, b) => a.time - b.time); this.#save(); }
  deleteWeight(entry) { this.weights = this.weights.filter(w => w !== entry); this.#save(); }
  /** Gewicht und ggf. Datum eines Eintrags ändern, Liste bleibt sortiert – wie updateWeight in GymStore.kt */
  updateWeight(entry, kg, time = entry.time) {
    const i = this.weights.indexOf(entry);
    if (i < 0) return;
    this.weights[i] = { time, kg };
    this.weights.sort((a, b) => a.time - b.time);
    this.#save();
  }

  // ----- Ernährung (nutrition.js, wie GymStore.kt) -----
  food(id) { return this.foods.find(f => f.id === id) ?? null; }
  meal(id) { return this.meals.find(m => m.id === id) ?? null; }
  /** Lebensmittel anlegen (id 0) oder ändern; gibt das gespeicherte zurück */
  saveFood(f) {
    const i = this.foods.findIndex(x => x.id === f.id);
    const saved = i >= 0 ? f : { ...f, id: nextId(this.foods) };
    if (i >= 0) this.foods[i] = saved; else this.foods.push(saved);
    this.#save();
    return saved;
  }
  /**
   * Löscht das Lebensmittel und entfernt es aus allen Vorlagen (Tagebuch behält seine Kopie); Rückgabe für „Rückgängig“ =
   * Lebensmittel + entfernte Zutaten { meal, pos, item } – nur diese kommen zurück, spätere Vorlagen-Änderungen bleiben (wie GymStore.kt)
   */
  deleteFood(id) {
    const index = this.foods.findIndex(f => f.id === id);
    if (index < 0) return null;
    const removed = this.meals.flatMap(m => m.items.map((item, pos) => ({ meal: m.id, pos, item })).filter(r => r.item.food === id));
    const snap = { food: this.foods[index], index, removed };
    this.foods = this.foods.filter(f => f.id !== id);
    this.meals = this.meals.map(m => (m.items.some(it => it.food === id) ? { ...m, items: m.items.filter(it => it.food !== id) } : m));
    this.#save();
    return snap;
  }
  restoreFood(s) {
    if (!this.food(s.food.id)) this.foods.splice(Math.min(s.index, this.foods.length), 0, s.food);
    for (const r of [...s.removed].sort((a, b) => a.pos - b.pos)) {
      this.meals = this.meals.map(m => {
        if (m.id !== r.meal) return m;
        const items = [...m.items];
        items.splice(Math.min(r.pos, items.length), 0, r.item);
        return { ...m, items };
      });
    }
    this.#save();
  }
  saveMeal(m) {
    const i = this.meals.findIndex(x => x.id === m.id);
    const saved = i >= 0 ? m : { ...m, id: nextId(this.meals) };
    if (i >= 0) this.meals[i] = saved; else this.meals.push(saved);
    this.#save();
    return saved;
  }
  deleteMeal(id) {
    const index = this.meals.findIndex(m => m.id === id);
    if (index < 0) return null;
    const meal = this.meals[index];
    this.meals = this.meals.filter(m => m.id !== id);
    this.#save();
    return { meal, index };
  }
  restoreMeal({ meal, index }) {
    if (!this.meal(meal.id)) this.meals.splice(Math.min(index, this.meals.length), 0, meal);
    this.#save();
  }
  addFoodEntry(e) {
    const saved = { ...e, id: nextId(this.foodLog) };
    this.foodLog.push(saved);
    this.foodLog.sort((a, b) => a.time - b.time);
    this.#save();
    return saved;
  }
  updateFoodEntry(e) {
    const i = this.foodLog.findIndex(x => x.id === e.id);
    if (i < 0) return;
    this.foodLog[i] = e;
    this.foodLog.sort((a, b) => a.time - b.time);
    this.#save();
  }
  deleteFoodEntry(e) { this.foodLog = this.foodLog.filter(x => x.id !== e.id); this.#save(); }
  /** „Wie gestern“ / „Auf heute kopieren“ (Roadmap 27, wie copyFoodEntries): Kopien ab Zeitpunkt `time`, gleiche Mahlzeit, Reihenfolge bleibt */
  copyFoodEntries(entries, time) {
    const added = [...entries].sort((a, b) => a.time - b.time).map((e, i) => {
      const c = { ...e, id: nextId(this.foodLog), time: time + i };
      this.foodLog.push(c);
      return c;
    });
    this.foodLog.sort((a, b) => a.time - b.time);
    this.#save();
    return added;
  }
  deleteFoodEntries(entries) { const ids = new Set(entries.map(e => e.id)); this.foodLog = this.foodLog.filter(x => !ids.has(x.id)); this.#save(); }
  restoreFoodEntry(e) {
    if (!this.foodLog.some(x => x.id === e.id)) { this.foodLog.push(e); this.foodLog.sort((a, b) => a.time - b.time); }
    this.#save();
  }
  changeNutritionGoal(g) { this.nutritionGoal = { kcal: g.kcal || 0, protein: g.protein || 0 }; this.#save(); }

  /** Gewicht zum Zeitpunkt t: letzter Eintrag davor, sonst der erste; null = nie eingetragen. */
  weightAt(t) {
    let kg = null;
    for (const w of this.weights) if (w.time <= t) kg = w.kg;
    return kg ?? this.weights[0]?.kg ?? null;
  }
}

export const store = new GymStore();
export { TEMPLATES };
