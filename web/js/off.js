// Open Food Facts (offene Lebensmittel-Datenbank) – entspricht OpenFoodFacts.kt.
// Einzige Netzwerk-Funktion: gesendet wird nur der Suchbegriff bzw. die EAN. Abfrage nur auf Knopfdruck.
// CORS ist bei Open Food Facts erlaubt; den User-Agent dürfen Browser nicht setzen. Der Service Worker
// lässt fremde Adressen durch (nichts davon landet im Offline-Cache).

import { appLanguage, appLocale, tr } from './core.js';
import { NUTRITION_LIMITS as L } from './store.js';

/** Reihenfolge = Vorrang (wie FoodCategory.fromTags in Nutrition.kt) */
const RULES = [
  ['SUPPLEMENT', ['protein-powders', 'dietary-supplements', 'bodybuilding', 'protein-bars']],
  ['READY', ['meals', 'pizzas', 'sandwiches', 'prepared-salads', 'soups']], // nicht „prepared“ allein: auch „prepared-meats“
  ['MEAT', ['meats', 'fishes', 'poultr', 'seafood', 'sausages', 'hams', 'salmons', 'tunas']],
  ['DAIRY', ['dairies', 'cheeses', 'yogurts', 'milks', 'eggs', 'quark', 'skyrs', 'dairy-substitutes']],
  // nicht „sweet“ allein: auch sweet-potatoes, sweet-corn, sweeteners
  ['SWEETS', ['sweets', 'sugary', 'chocolate', 'biscuits', 'confection', 'candies', 'snacks', 'chips', 'crisps', 'ice-creams', 'desserts', 'pastries']],
  ['FAT', ['nuts', 'fats', 'oils', 'butters', 'seeds']],
  ['GRAIN', ['breads', 'cereals', 'pastas', 'rices', 'flakes', 'oats', 'flours', 'potatoes', 'noodles']],
  ['FRUIT_VEG', ['fruits', 'vegetables', 'legumes', 'salads', 'mushrooms']],
];
const DRINK_TAGS = new Set(['beverages', 'waters', 'sodas', 'juices', 'coffees', 'teas', 'carbonated-drinks', 'fruit-juices']);

/** Kategorie aus Open-Food-Facts-Tags („en:dairies“ …); null = keine passende */
export function categoryFromTags(tags) {
  if (!Array.isArray(tags)) return null;
  const t = tags.filter(x => typeof x === 'string').map(x => x.replace(/^[a-z]{2}:/, '').toLowerCase());
  for (const [cat, words] of RULES) {
    if (cat === 'SWEETS' && t.some(x => DRINK_TAGS.has(x))) return 'DRINKS'; // gesüßte Getränke sind Getränke
    if (t.some(tag => words.some(w => tag.includes(w)))) return cat;
  }
  return t.some(x => DRINK_TAGS.has(x)) ? 'DRINKS' : null;
}

const BASE = 'https://world.openfoodfacts.org';
const SEARCH = 'https://search.openfoodfacts.org/search'; // neue Such-API (cgi/search.pl antwortet oft mit 503)

const fin = x => (typeof x === 'number' && Number.isFinite(x) ? x : typeof x === 'string' && x.trim() && Number.isFinite(+x) ? +x : null);
const r1 = x => Math.round(x * 10) / 10;
const okKcal = v => v != null && v >= 0 && v <= L.kcal100;
const okProtein = v => v != null && v >= 0 && v <= L.protein100;
const okPortion = v => v != null && v > 0 && v <= L.grams;

/** Name fürs Lebensmittel: „Speisequark Magerstufe (Milsani)“ (wie OffProduct.displayName) */
export const offDisplayName = p => (!p.brand || p.name.toLowerCase().includes(p.brand.toLowerCase()) ? p.name : `${p.name} (${p.brand})`).slice(0, 80);

const TIMEOUT_MS = 15000;

/** Fehlertext für die Oberfläche: überlastet (429/5xx) bzw. keine Verbindung (wie offErrorText in OpenFoodFacts.kt) */
export const offErrorText = e => (e?.busy
  ? tr('Open Food Facts ist gerade überlastet. Versuch es gleich nochmal.', 'Open Food Facts is busy right now. Please try again in a moment.')
  : tr('Keine Verbindung zu Open Food Facts. Bist du online?', 'No connection to Open Food Facts. Are you online?'));

async function getJson(url) {
  // ohne Timeout bliebe „Suche läuft …“ bei hängender Verbindung minutenlang stehen
  const ctrl = new AbortController();
  const timer = setTimeout(() => ctrl.abort(), TIMEOUT_MS);
  try {
    const res = await fetch(url, { headers: { Accept: 'application/json' }, signal: ctrl.signal });
    if (res.status === 429 || res.status >= 500) throw Object.assign(new Error('HTTP ' + res.status), { busy: true });
    // 404 = Produkt unbekannt, Antwort ist trotzdem JSON
    try { return await res.json(); } catch { throw new Error('HTTP ' + res.status); }
  } finally {
    clearTimeout(timer);
  }
}

const nameOf = p => [`product_name_${appLanguage}`, 'product_name', 'product_name_en'].map(k => (typeof p[k] === 'string' ? p[k].trim() : '')).find(Boolean) ?? null;

/** Suche nach Name; Nährwerte (falls vorhanden) aus nutriscore_data, genaue Werte holt offByBarcode beim Antippen. Wirft ohne Verbindung. */
export async function offSearch(query) {
  // Zeichen der Suchsyntax (Lucene) entfernen, sonst lehnt die API die Anfrage ab
  const clean = query.replace(/[":()[\]{}^~*?\\/!+&|<>=-]/g, ' ').trim().replace(/\s+/g, ' ');
  if (!clean) return [];
  // Produkte aus dem Land der App-Sprache zuerst (sonst viele ausländische Treffer); zu wenige → weltweit
  const country = COUNTRY_OF[appLanguage];
  const local = country ? await searchRaw(`${clean} countries:"en:${country}"`) : [];
  if (local.length >= 5) return local;
  const seen = new Set();
  return [...local, ...await searchRaw(clean)].filter(p => !seen.has(p.code) && seen.add(p.code));
}

/** Land je App-Sprache (Englisch = weltweit) – wie COUNTRY_OF in OpenFoodFacts.kt */
const COUNTRY_OF = { de: 'germany', fr: 'france', it: 'italy', es: 'spain', tr: 'turkey' };

/** Eine Suchanfrage, beliebteste Produkte zuerst (Relevanz allein liefert oft Exoten ohne Nährwerte) */
async function searchRaw(q) {
  const f = `code,product_name,product_name_${appLanguage},product_name_en,brands,serving_quantity,nutriscore_data,categories`;
  const j = await getJson(`${SEARCH}?q=${encodeURIComponent(q)}&page_size=25&langs=${appLanguage}&sort_by=-unique_scans_n&fields=${f}`);
  const seen = new Set();
  return (Array.isArray(j.hits) ? j.hits : []).map(parseHit).filter(p => p && !seen.has(p.code) && seen.add(p.code));
}

function parseHit(p) {
  const code = String(p?.code ?? '').replace(/\D/g, '');
  const name = p && nameOf(p);
  if (!code || !name) return null;
  const tag = Array.isArray(p.brands) ? p.brands[0] : typeof p.brands === 'string' ? p.brands.split(',')[0] : null;
  let brand = typeof tag === 'string' ? tag.replace(/^[a-z]{2}:/, '').replace(/[_-]/g, ' ').trim() : '';
  brand = brand ? brand.charAt(0).toLocaleUpperCase(appLocale()) + brand.slice(1) : null;
  let kcal = null, protein = null;
  const comp = p.nutriscore_data?.components ?? {};
  for (const c of [...(comp.positive ?? []), ...(comp.negative ?? [])]) {
    const v = fin(c?.value);
    if (v == null || v < 0) continue;
    if (c.id === 'energy') kcal = c.unit === 'kJ' ? v / 4.184 : v;
    if (c.id === 'proteins') protein = v;
  }
  const serving = fin(p.serving_quantity);
  return { code, name, brand, kcal: okKcal(kcal) ? r1(kcal) : null, protein: okProtein(protein) ? r1(protein) : null, serving: okPortion(serving) ? serving : null,
    category: categoryFromTags(p.categories) };
}

/** Produkt zur EAN; null = nicht gefunden (oder ohne kcal). Wirft ohne Verbindung. */
export async function offByBarcode(ean) {
  const code = String(ean).replace(/\D/g, '');
  if (!code) return null;
  const j = await getJson(`${BASE}/api/v2/product/${code}?fields=code,product_name,product_name_${appLanguage},product_name_en,brands,nutriments,serving_quantity,categories_tags`);
  // UPC-A (12 Ziffern) steht in der Datenbank oft als EAN-13 mit führender 0
  if (j.status !== 1 || !j.product) return code.length === 12 ? offByBarcode('0' + code) : null;
  const p = j.product, n = p.nutriments ?? {};
  const name = nameOf(p);
  // kcal fehlt manchmal, nur kJ angegeben → umrechnen
  const kcal = fin(n['energy-kcal_100g']) ?? (fin(n.energy_100g) != null ? fin(n.energy_100g) / 4.184 : null);
  if (!name || !okKcal(kcal)) return null;
  const protein = fin(n.proteins_100g), serving = fin(p.serving_quantity);
  const brand = typeof p.brands === 'string' ? p.brands.split(',').map(s => s.trim()).find(Boolean) ?? null : null;
  return { code: String(p.code ?? code), name, brand, kcal: r1(kcal), protein: okProtein(protein) ? r1(protein) : null, serving: okPortion(serving) ? serving : null,
    category: categoryFromTags(p.categories_tags) };
}
