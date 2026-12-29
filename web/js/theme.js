// Wie ui/theme/Color.kt. Nur bekannte IDs aus Sicherungen übernehmen.
export const accents = [
  ['Indigo', '#493DCF', '#A3ADFF', '#E0E7FF', '#312E81', '#1E1B4B'],
  ['Emerald', '#006550', '#5CE4B6', '#C9F7E5', '#084D40', '#032F27'],
  ['Ocean', '#005E99', '#78CEFF', '#D9EFFF', '#074567', '#002F4B'],
  ['Energy', '#A33800', '#FFAC79', '#FFE6D5', '#712C08', '#431A03'],
  ['Power', '#B01830', '#FF9CA5', '#FFE2E5', '#74152A', '#490B17'],
  ['Berry', '#9E165F', '#FF9FD1', '#FFE1F1', '#6B1745', '#44072B'],
  ['Graphite', '#394960', '#C1CEE1', '#E1E8F2', '#354259', '#142237'],
  ['Carbon', '#545F00', '#E3FA42', '#F0F7BD', '#414B0B', '#1F2500']
].map(([label, light, dark, pale, deep, ink]) => ({
  id: label.toLowerCase(), label, light, dark, pale, deep, ink,
}));

export const accentOf = id => accents.find(a => a.id === id) ?? accents[0];
export const themeOf = mode => ['system', 'light', 'dark', 'oled'].includes(mode) ? mode : 'system';

export function applyPalette(root, mode, accent, systemDark) {
  const dark = mode === 'oled' || mode === 'dark' || (mode === 'system' && systemDark);
  root.dataset.theme = dark ? 'dark' : 'light';
  root.dataset.mode = mode;
  root.style.setProperty('--primary', dark ? accent.dark : accent.light);
  root.style.setProperty('--on-primary', dark ? accent.ink : '#fff');
  root.style.setProperty('--primary-container', dark ? accent.deep : accent.pale);
  root.style.setProperty('--on-primary-container', dark ? accent.pale : accent.ink);
}
