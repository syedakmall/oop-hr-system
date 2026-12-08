// Display settings: light or dark theme, and text size.
// Saved in this browser only. index.html applies the saved values before the page draws.

const THEME_KEY = 'hr-theme';
const SIZE_KEY = 'hr-text-size';
export const TEXT_SIZES = [90, 100, 110, 120]; // percent of the normal text size

function read(key) {
  try { return localStorage.getItem(key); } catch { return null; }
}

function write(key, value) {
  try { localStorage.setItem(key, value); } catch { /* storage blocked: the change still applies until reload */ }
}

export function currentTheme() {
  return document.documentElement.dataset.theme === 'dark' ? 'dark' : 'light';
}

export function saveTheme(theme) {
  document.documentElement.dataset.theme = theme;
  write(THEME_KEY, theme);
}

export function currentTextSize() {
  const size = Number(read(SIZE_KEY));
  return TEXT_SIZES.includes(size) ? size : 100;
}

// All text uses rem, so changing the root font size scales every page
export function saveTextSize(size) {
  document.documentElement.style.fontSize = size === 100 ? '' : `${size}%`;
  write(SIZE_KEY, String(size));
}
